package com.example.rollingball

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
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

    private val game = Game()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chevron = Path()
    private val ballClip = Path()
    private var ballShader: Shader? = null

    private var running = false
    private var lastFrame = 0L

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
        lastFrame = 0L
        invalidate()
    }

    fun pause() {
        running = false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        unit = w * 0.24f
        ballX = w / 2f
        ballY = h * 0.8f
        radius = unit * 0.3f
        reach = hypot(w.toFloat(), h.toFloat())
        ballShader = RadialGradient(
            ballX - radius * 0.35f, ballY - radius * 0.35f, radius * 1.5f,
            Color.rgb(255, 171, 145), Color.rgb(191, 54, 12), Shader.TileMode.CLAMP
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
        canvas.restore()

        drawBall(canvas)
        drawHud(canvas)

        if (running) postInvalidateOnAnimation()
    }

    private fun advance() {
        val now = System.nanoTime()
        if (running && lastFrame != 0L) {
            game.update(min((now - lastFrame) / 1e9f, MAX_FRAME_SECONDS))
        }
        lastFrame = now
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
        canvas.drawRect(ballX - half, ballY - reach, ballX + half, bottom, paint)
        if (game.turns > 0) drawCrossing(canvas, screenY(0f), true, true, half)
        for (junction in game.junctions) {
            drawCrossing(canvas, screenY(junction.position), junction.left, junction.right, half)
        }
    }

    private fun drawCrossing(canvas: Canvas, y: Float, left: Boolean, right: Boolean, half: Float) {
        val from = if (left) ballX - reach else ballX - half
        val to = if (right) ballX + reach else ballX + half
        canvas.drawRect(from, y - half, to, y + half, paint)
    }

    private fun drawDashes(canvas: Canvas) {
        val half = unit * 0.025f
        paint.color = DASH

        val visible = reach / unit
        for (i in floor(game.position - visible).toInt()..ceil(game.position + visible).toInt()) {
            val middle = i + 0.25f
            if (game.turns > 0 && middle < 0.75f && !(game.roadContinuesBehind && middle < -0.75f)) {
                continue
            }
            if (game.junctions.any { abs(it.position - middle) < 0.75f }) continue
            canvas.drawRect(ballX - half, screenY(i + 0.5f), ballX + half, screenY(i.toFloat()), paint)
        }

        if (game.turns > 0) {
            drawBranchDashes(canvas, screenY(0f), -1f, half)
            drawBranchDashes(canvas, screenY(0f), 1f, half)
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

    private fun drawBall(canvas: Canvas) {
        paint.color = SHADOW
        canvas.drawCircle(ballX + radius * 0.2f, ballY + radius * 0.25f, radius, paint)

        paint.color = Color.WHITE
        paint.shader = ballShader
        canvas.drawCircle(ballX, ballY, radius, paint)
        paint.shader = null

        // A stripe travelling over the top of the ball makes it look like it is rolling.
        val angle = ((game.totalDistance * unit / radius) % PI).toFloat()
        val y = ballY + radius * cos(angle)
        val thickness = radius * 0.18f * sin(angle)
        canvas.save()
        canvas.clipPath(ballClip)
        paint.color = STRIPE
        canvas.drawRect(ballX - radius, y - thickness, ballX + radius, y + thickness, paint)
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
        paint.color = Color.WHITE
        paint.textSize = unit * 0.2f
        paint.textAlign = Paint.Align.CENTER
        paint.setShadowLayer(unit * 0.03f, 0f, 0f, Color.BLACK)

        val distance = game.totalDistance.toInt()
        canvas.drawText(context.getString(R.string.hud_distance, distance), ballX, line * 1.5f, paint)
        canvas.drawText(context.getString(R.string.hud_turns, game.turns), ballX, line * 2.5f, paint)
        if (game.turns == 0) {
            canvas.drawText(context.getString(R.string.hint_swipe), ballX, line * 4.5f, paint)
            canvas.drawText(context.getString(R.string.hint_before), ballX, line * 5.5f, paint)
        }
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
                if (!swiped && abs(dx) <= swipeDistance && abs(dy) <= swipeDistance) {
                    game.requestTurn(if (event.x < width / 2f) Side.LEFT else Side.RIGHT)
                    performClick()
                }
        }
        return true
    }

    private companion object {
        const val MAX_FRAME_SECONDS = 0.05f
        val GRASS = Color.rgb(46, 125, 50)
        val ROAD_EDGE = Color.rgb(207, 216, 220)
        val ASPHALT = Color.rgb(69, 90, 100)
        val DASH = Color.rgb(236, 239, 241)
        val HIGHLIGHT = Color.rgb(255, 214, 0)
        val SHADOW = Color.argb(90, 0, 0, 0)
        val STRIPE = Color.argb(130, 255, 255, 255)
    }
}
