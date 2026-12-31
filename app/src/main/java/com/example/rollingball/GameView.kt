package com.example.rollingball

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class GameView(context: Context) : View(context) {

    private var game = Game()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chevron = Path()
    private val catPath = Path()
    private val ballClip = Path()
    private var ballShader: Shader? = null

    private val records = context.getSharedPreferences("records", Context.MODE_PRIVATE)
    private var best = records.getInt(BEST_KEY, 0)
    private var bestBeforeRun = best

    private var running = false
    private var waiting = false
    private var lastFrame = 0L
    private var overAt = 0L
    private var seenBumps = 0
    private var shownGap = game.catGap

    // Screen geometry, in pixels. `unit` is the road width.
    private var unit = 0f
    private var ballX = 0f
    private var ballY = 0f
    private var radius = 0f
    private var reach = 0f

    private val swipeDistance = ViewConfiguration.get(context).scaledTouchSlop * 2
    private var downX = 0f
    private var downY = 0f
    private var swiped = false

    init {
        keepScreenOn = true
        contentDescription = context.getString(R.string.game_description)
    }

    fun resume() {
        running = true
        // Do not let the cat strike before the player is looking again.
        waiting = game.totalDistance > 0 && !game.isOver
        lastFrame = 0L
        invalidate()
    }

    fun pause() {
        running = false
        saveBest()
    }

    private fun saveBest() {
        val score = game.totalDistance.toInt()
        if (score > best) {
            best = score
            records.edit().putInt(BEST_KEY, score).apply()
        }
    }

    private fun restart() {
        game = Game()
        bestBeforeRun = best
        overAt = 0L
        seenBumps = 0
        shownGap = game.catGap
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        unit = w * 0.24f
        ballX = w / 2f
        ballY = h * 0.66f
        radius = unit * 0.3f
        reach = hypot(w.toFloat(), h.toFloat())
        ballShader = RadialGradient(
            ballX - radius * 0.35f, ballY - radius * 0.35f, radius * 1.5f,
            Color.rgb(255, 138, 180), Color.rgb(173, 20, 87), Shader.TileMode.CLAMP
        )
        ballClip.reset()
        ballClip.addCircle(ballX, ballY, radius, Path.Direction.CW)
    }

    override fun onDraw(canvas: Canvas) {
        advance()

        canvas.drawColor(GRASS)
        canvas.save()
        canvas.rotate(cameraAngle(), ballX, ballY)
        drawRoads(canvas, unit * 1.12f, ROAD_EDGE)
        drawRoads(canvas, unit, ASPHALT)
        drawDashes(canvas)
        drawBarriers(canvas)
        drawChase(canvas)
        canvas.restore()

        drawBall(canvas)
        if (!game.isOver && game.bumpRemaining > 0f) {
            canvas.drawColor(Color.argb((game.bumpRemaining * 110).toInt(), 229, 57, 53))
        }
        drawHud(canvas)
        if (game.isOver) {
            drawGameOver(canvas)
        } else if (waiting) {
            canvas.drawColor(DIM)
            drawLabel(canvas, context.getString(R.string.resume), height * 0.4f)
        }

        if (running) postInvalidateOnAnimation()
    }

    private fun advance() {
        val now = System.nanoTime()
        if (running && !waiting && lastFrame != 0L) {
            val seconds = min((now - lastFrame) / 1e9f, MAX_FRAME_SECONDS)
            game.update(seconds)
            shownGap += (game.catGap - shownGap) * min(1f, seconds * 10f)
        }
        lastFrame = now

        if (game.bumps != seenBumps) {
            seenBumps = game.bumps
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
        if (game.isOver && overAt == 0L) {
            overAt = SystemClock.uptimeMillis()
            saveBest()
        }
    }

    /** Starts at +-90 degrees after a turn, so the new road still points where the branch did. */
    private fun cameraAngle(): Float {
        val t = game.turnRemaining
        val eased = t * t * (3 - 2 * t)
        return if (game.lastTurn == Side.LEFT) -90f * eased else 90f * eased
    }

    private fun screenY(position: Float) = ballY - (position - game.position) * unit

    private fun drawRoads(canvas: Canvas, width: Float, color: Int) {
        val half = width / 2
        paint.color = color
        // After a turn the road usually starts at the junction, where the previous road crosses it.
        val startsAtJunction = game.turns > 0 && !game.roadContinuesBehind
        val bottom = if (startsAtJunction) screenY(0f) else ballY + reach
        val deadEnd = game.junctions.lastOrNull()?.takeIf { it.wall }
        val top = if (deadEnd != null) screenY(deadEnd.position) else ballY - reach
        canvas.drawRect(ballX - half, top, ballX + half, bottom, paint)
        if (game.turns > 0) {
            drawCrossing(canvas, screenY(0f), originHas(Side.LEFT), originHas(Side.RIGHT), half)
        }
        for (junction in game.junctions) {
            drawCrossing(canvas, screenY(junction.position), junction.left, junction.right, half)
        }
    }

    /** The previous road crosses the origin: it always leads back, and straight on unless it ended. */
    private fun originHas(side: Side) = game.lastTurn == side || !game.turnedAtWall

    private fun drawCrossing(canvas: Canvas, y: Float, left: Boolean, right: Boolean, half: Float) {
        val from = if (left) ballX - reach else ballX - half
        val to = if (right) ballX + reach else ballX + half
        canvas.drawRect(from, y - half, to, y + half, paint)
    }

    private fun drawDashes(canvas: Canvas) {
        val half = unit * 0.025f
        paint.color = DASH

        val visible = reach / unit
        val deadEnd = game.junctions.lastOrNull()?.takeIf { it.wall }
        for (i in floor(game.position - visible).toInt()..ceil(game.position + visible).toInt()) {
            val middle = i + 0.25f
            if (deadEnd != null && middle > deadEnd.position) continue
            if (game.turns > 0 && middle < 0.75f && !(game.roadContinuesBehind && middle < -0.75f)) {
                continue
            }
            if (game.junctions.any { abs(it.position - middle) < 0.75f }) continue
            canvas.drawRect(ballX - half, screenY(i + 0.5f), ballX + half, screenY(i.toFloat()), paint)
        }

        if (game.turns > 0) {
            if (originHas(Side.LEFT)) drawBranchDashes(canvas, screenY(0f), -1f, half)
            if (originHas(Side.RIGHT)) drawBranchDashes(canvas, screenY(0f), 1f, half)
        }
        for (junction in game.junctions) {
            val y = screenY(junction.position)
            if (junction.left) drawBranchDashes(canvas, y, -1f, half)
            if (junction.right) drawBranchDashes(canvas, y, 1f, half)
        }
    }

    private fun drawBranchDashes(canvas: Canvas, y: Float, direction: Float, half: Float) {
        var offset = unit
        while (offset < reach) {
            val start = ballX + direction * offset
            val end = ballX + direction * (offset + unit * 0.5f)
            canvas.drawRect(min(start, end), y - half, max(start, end), y + half, paint)
            offset += unit
        }
    }

    private fun drawBarriers(canvas: Canvas) {
        val half = unit / 2
        val thickness = unit * 0.14f
        game.junctions.lastOrNull()?.takeIf { it.wall }?.let {
            val edge = screenY(it.position) - half
            drawBarrier(canvas, ballX - half, edge - thickness, ballX + half, edge)
        }
        // The wall the ball has just turned away from.
        if (game.turns > 0 && game.turnedAtWall) {
            val direction = if (game.lastTurn == Side.RIGHT) -1f else 1f
            val edge = ballX + direction * half
            val outer = edge + direction * thickness
            val y = screenY(0f)
            drawBarrier(canvas, min(edge, outer), y - half, max(edge, outer), y + half)
        }
    }

    private fun drawBarrier(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float) {
        paint.color = BARRIER
        canvas.drawRect(left, top, right, bottom, paint)
        paint.color = Color.WHITE
        val width = right - left
        val height = bottom - top
        for (i in 1..3 step 2) {
            if (width > height) {
                canvas.drawRect(left + width * i / 5, top, left + width * (i + 1) / 5, bottom, paint)
            } else {
                canvas.drawRect(left, top + height * i / 5, right, top + height * (i + 1) / 5, paint)
            }
        }
    }

    /** The cat and the thread it follows. It may still be around the last corner. */
    private fun drawChase(canvas: Canvas) {
        val side = if (game.lastTurn == Side.RIGHT) 1f else -1f
        val around = game.turns > 0 && shownGap > game.position
        val x = if (around) ballX + side * (shownGap - game.position) * unit else ballX
        val y = if (around) screenY(0f) else screenY(game.position - shownGap)

        paint.color = YARN
        paint.strokeWidth = unit * 0.03f
        if (around) {
            canvas.drawLine(ballX, ballY, ballX, y, paint)
            canvas.drawLine(ballX, y, x, y, paint)
        } else {
            canvas.drawLine(ballX, ballY, x, y, paint)
        }

        canvas.save()
        canvas.translate(x, y)
        if (around) canvas.rotate(-90f * side)
        drawCat(canvas, unit)
        canvas.restore()
    }

    /** Draws the cat at the origin, seen from above and facing up. */
    private fun drawCat(canvas: Canvas, size: Float) {
        val swing = sin(game.totalDistance * 5f)

        paint.color = CAT
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = size * 0.09f
        catPath.reset()
        catPath.moveTo(0f, size * 0.26f)
        catPath.quadTo(swing * size * 0.3f, size * 0.45f, swing * size * 0.12f, size * 0.6f)
        canvas.drawPath(catPath, paint)
        paint.style = Paint.Style.FILL
        paint.strokeCap = Paint.Cap.BUTT

        for (side in -1..1 step 2) {
            val x = side * size * 0.17f
            canvas.drawCircle(x, size * (-0.1f + side * swing * 0.07f), size * 0.07f, paint)
            canvas.drawCircle(x, size * (0.2f - side * swing * 0.07f), size * 0.07f, paint)
        }
        canvas.drawOval(-size * 0.17f, -size * 0.15f, size * 0.17f, size * 0.3f, paint)
        canvas.drawCircle(0f, -size * 0.22f, size * 0.17f, paint)

        for (side in -1..1 step 2) {
            catPath.reset()
            catPath.moveTo(side * size * 0.17f, -size * 0.24f)
            catPath.lineTo(side * size * 0.15f, -size * 0.46f)
            catPath.lineTo(side * size * 0.03f, -size * 0.36f)
            catPath.close()
            canvas.drawPath(catPath, paint)
        }
        for (side in -1..1 step 2) {
            paint.color = CAT_EYE
            canvas.drawCircle(side * size * 0.07f, -size * 0.25f, size * 0.045f, paint)
            paint.color = Color.BLACK
            canvas.drawCircle(side * size * 0.07f, -size * 0.25f, size * 0.022f, paint)
        }
    }

    private fun drawBall(canvas: Canvas) {
        paint.color = SHADOW
        canvas.drawCircle(ballX + radius * 0.2f, ballY + radius * 0.25f, radius, paint)

        paint.color = Color.WHITE
        paint.shader = ballShader
        canvas.drawCircle(ballX, ballY, radius, paint)
        paint.shader = null

        // Windings travelling over the top of the ball of yarn make it look like it is rolling.
        val roll = game.totalDistance * unit / radius
        canvas.save()
        canvas.clipPath(ballClip)
        paint.color = WINDING
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = radius * 0.1f
        for (i in 0..2) {
            val angle = ((roll + i * PI / 3) % PI).toFloat()
            val y = ballY + radius * cos(angle)
            val bulge = radius * (0.1f + 0.35f * sin(angle))
            canvas.drawOval(ballX - radius * 1.1f, y - bulge, ballX + radius * 1.1f, y + bulge, paint)
        }
        canvas.drawOval(
            ballX - radius * 0.5f, ballY - radius * 1.3f,
            ballX + radius * 0.5f, ballY + radius * 1.3f, paint
        )
        paint.style = Paint.Style.FILL
        canvas.restore()

        game.pendingTurn?.let {
            val direction = if (it == Side.LEFT) -1f else 1f
            drawChevron(canvas, ballX + direction * radius * 2.2f, ballY, direction)
        }
    }

    private fun drawChevron(canvas: Canvas, x: Float, y: Float, direction: Float) {
        val size = radius * 0.6f
        chevron.reset()
        chevron.moveTo(x - direction * size / 2, y - size)
        chevron.lineTo(x + direction * size / 2, y)
        chevron.lineTo(x - direction * size / 2, y + size)
        paint.color = HIGHLIGHT
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = radius * 0.3f
        canvas.drawPath(chevron, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawHud(canvas: Canvas) {
        val line = unit * 0.28f
        val distance = game.totalDistance.toInt()
        drawLabel(canvas, context.getString(R.string.hud_distance, distance), line * 1.5f)
        drawLabel(canvas, context.getString(R.string.hud_record, max(best, distance)), line * 2.5f)
        if (game.turns == 0 && !game.isOver) {
            drawLabel(canvas, context.getString(R.string.hint_swipe), line * 4.5f)
            drawLabel(canvas, context.getString(R.string.hint_before), line * 5.5f)
        }
    }

    private fun drawGameOver(canvas: Canvas) {
        canvas.drawColor(DIM)

        // The cat, tangled in the yarn it was chasing.
        canvas.save()
        canvas.translate(ballX, height * 0.4f)
        drawCat(canvas, unit * 2f)
        paint.color = YARN
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = unit * 0.04f
        for (i in 0..4) {
            canvas.rotate(36f)
            canvas.drawOval(-unit * 0.8f, -unit * 0.25f, unit * 0.8f, unit * 0.25f, paint)
        }
        paint.style = Paint.Style.FILL
        canvas.restore()

        val score = game.totalDistance.toInt()
        drawLabel(canvas, context.getString(R.string.caught_title), height * 0.23f, unit * 0.34f)
        drawLabel(canvas, context.getString(R.string.hud_distance, score), height * 0.62f, unit * 0.26f)
        if (score > bestBeforeRun) {
            drawLabel(canvas, context.getString(R.string.new_record), height * 0.68f, unit * 0.26f)
        }
        drawLabel(canvas, context.getString(R.string.restart), height * 0.78f)
    }

    private fun drawLabel(canvas: Canvas, text: String, y: Float, size: Float = unit * 0.2f) {
        paint.color = Color.WHITE
        paint.textSize = size
        paint.textAlign = Paint.Align.CENTER
        paint.setShadowLayer(unit * 0.03f, 0f, 0f, Color.BLACK)
        canvas.drawText(text, ballX, y, paint)
        paint.clearShadowLayer()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val dx = event.x - downX
        val dy = event.y - downY
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                swiped = false
            }
            MotionEvent.ACTION_MOVE ->
                if (!swiped && abs(dx) > swipeDistance && abs(dx) > abs(dy)) {
                    swiped = true
                    game.requestTurn(if (dx < 0) Side.LEFT else Side.RIGHT)
                }
            MotionEvent.ACTION_UP ->
                if (game.isOver) {
                    // A swipe that started before the cat struck must not skip this screen.
                    if (overAt != 0L && event.downTime > overAt + RESTART_DELAY_MS) restart()
                    performClick()
                } else if (waiting) {
                    waiting = false
                    performClick()
                } else if (!swiped && abs(dx) <= swipeDistance && abs(dy) <= swipeDistance) {
                    game.requestTurn(if (event.x < width / 2f) Side.LEFT else Side.RIGHT)
                    performClick()
                }
        }
        return true
    }

    private companion object {
        const val MAX_FRAME_SECONDS = 0.05f
        const val RESTART_DELAY_MS = 600L
        const val BEST_KEY = "best"
        val GRASS = Color.rgb(46, 125, 50)
        val ROAD_EDGE = Color.rgb(207, 216, 220)
        val ASPHALT = Color.rgb(69, 90, 100)
        val DASH = Color.rgb(236, 239, 241)
        val HIGHLIGHT = Color.rgb(255, 214, 0)
        val SHADOW = Color.argb(90, 0, 0, 0)
        val DIM = Color.argb(170, 0, 0, 0)
        val BARRIER = Color.rgb(229, 57, 53)
        val YARN = Color.rgb(240, 98, 146)
        val WINDING = Color.argb(170, 255, 205, 220)
        val CAT = Color.rgb(255, 143, 0)
        val CAT_EYE = Color.rgb(198, 255, 0)
    }
}
