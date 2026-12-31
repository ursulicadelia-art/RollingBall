package com.example.rollingball

import kotlin.math.max
import kotlin.random.Random

enum class Side { LEFT, RIGHT }

class Junction(val position: Float, val left: Boolean, val right: Boolean) {
    fun has(side: Side) = if (side == Side.LEFT) left else right
}

/** Game rules. Distances are measured in road widths along the road the ball is currently on. */
class Game(private val random: Random = Random.Default) {

    var position = 0f
        private set
    var totalDistance = 0f
        private set
    var turns = 0
        private set
    var pendingTurn: Side? = null
        private set
    var lastTurn: Side? = null
        private set

    /** True when the last junction had both branches, so one of them is now behind the ball. */
    var roadContinuesBehind = false
        private set

    /** 1 right after a turn, falls to 0 while the camera rotates. */
    var turnRemaining = 0f
        private set

    private val road = mutableListOf<Junction>()
    val junctions: List<Junction> get() = road

    init {
        fillRoad()
    }

    fun update(seconds: Float) {
        val previous = position
        val step = SPEED * seconds
        position += step
        totalDistance += step
        turnRemaining = max(0f, turnRemaining - seconds / TURN_SECONDS)

        val reached = road.firstOrNull { it.position > previous && it.position <= position }
        if (reached != null) {
            val wanted = pendingTurn
            pendingTurn = null
            if (wanted != null && reached.has(wanted)) takeBranch(reached, wanted)
        }
        road.removeAll { position - it.position > KEEP_BEHIND }
        fillRoad()
    }

    fun requestTurn(side: Side) {
        val passed = road.lastOrNull { it.position <= position }
        if (passed != null && position - passed.position <= LATE_TOLERANCE && passed.has(side)) {
            takeBranch(passed, side)
            fillRoad()
        } else {
            pendingTurn = side
        }
    }

    private fun takeBranch(junction: Junction, side: Side) {
        // The junction becomes the origin of the new road.
        position -= junction.position
        road.clear()
        pendingTurn = null
        lastTurn = side
        roadContinuesBehind = junction.left && junction.right
        turnRemaining = 1f
        turns++
    }

    private fun fillRoad() {
        while (road.isEmpty() || road.last().position < position + LOOKAHEAD) {
            val from = road.lastOrNull()?.position ?: position
            val gap = MIN_GAP + random.nextFloat() * (MAX_GAP - MIN_GAP)
            val kind = random.nextInt(5)
            road.add(Junction(from + gap, left = kind < 2 || kind == 4, right = kind >= 2))
        }
    }

    companion object {
        const val SPEED = 3f
        const val MIN_GAP = 5f
        const val MAX_GAP = 9f
        const val LATE_TOLERANCE = 0.5f
        const val TURN_SECONDS = 0.35f
        private const val LOOKAHEAD = 20f
        private const val KEEP_BEHIND = 10f
    }
}
