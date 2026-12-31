package com.example.rollingball

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

enum class Side { LEFT, RIGHT }

/** A junction with a [wall] is a dead end: the road does not continue straight. */
class Junction(val position: Float, val left: Boolean, val right: Boolean, val wall: Boolean) {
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

    /** True when the last turn was taken at a dead end. */
    var turnedAtWall = false
        private set

    /** 1 right after a turn, falls to 0 while the camera rotates. */
    var turnRemaining = 0f
        private set

    /** How far behind the ball the cat is. */
    var catGap = MAX_CAT_GAP
        private set
    var bumps = 0
        private set

    /** 1 right after hitting a wall, falls to 0. */
    var bumpRemaining = 0f
        private set
    var isOver = false
        private set

    val speed: Float get() = min(MAX_SPEED, SPEED + totalDistance * ACCELERATION)

    private val road = mutableListOf<Junction>()
    val junctions: List<Junction> get() = road
    private var created = 0

    init {
        fillRoad()
    }

    fun update(seconds: Float) {
        if (isOver) return
        val previous = position
        val step = speed * seconds
        position += step
        totalDistance += step
        catGap -= CAT_CREEP * seconds
        turnRemaining = max(0f, turnRemaining - seconds / TURN_SECONDS)
        bumpRemaining = max(0f, bumpRemaining - seconds / BUMP_SECONDS)

        val reached = road.firstOrNull { it.position > previous && it.position <= position }
        if (reached != null) {
            val wanted = pendingTurn
            pendingTurn = null
            if (wanted != null && reached.has(wanted)) turnInto(reached, wanted)
        }
        val wall = road.lastOrNull()?.takeIf { it.wall && position >= it.position + WALL_STOP }
        if (wall != null) bumpInto(wall)
        road.removeAll { position - it.position > KEEP_BEHIND }
        fillRoad()

        if (catGap <= CATCH_GAP) {
            catGap = CATCH_GAP
            isOver = true
        }
    }

    fun requestTurn(side: Side) {
        if (isOver) return
        val passed = road.lastOrNull { it.position <= position }
        if (passed != null && position - passed.position <= LATE_TOLERANCE && passed.has(side)) {
            turnInto(passed, side)
            fillRoad()
        } else {
            pendingTurn = side
        }
    }

    private fun turnInto(junction: Junction, side: Side) {
        takeBranch(junction, side)
        catGap = min(MAX_CAT_GAP, catGap + TURN_REWARD)
    }

    /** The ball bounces into an open branch, but loses ground to the cat. */
    private fun bumpInto(wall: Junction) {
        val goLeft = wall.left && (!wall.right || random.nextBoolean())
        takeBranch(wall, if (goLeft) Side.LEFT else Side.RIGHT)
        catGap -= BUMP_PENALTY
        bumpRemaining = 1f
        bumps++
    }

    private fun takeBranch(junction: Junction, side: Side) {
        // The junction becomes the origin of the new road.
        position -= junction.position
        road.clear()
        pendingTurn = null
        lastTurn = side
        roadContinuesBehind = junction.left && junction.right
        turnedAtWall = junction.wall
        turnRemaining = 1f
        turns++
    }

    private fun fillRoad() {
        while (road.isEmpty() || (!road.last().wall && road.last().position < position + LOOKAHEAD)) {
            val from = road.lastOrNull()?.position ?: position
            val gap = MIN_GAP + random.nextFloat() * (MAX_GAP - MIN_GAP)
            val kind = random.nextInt(5)
            val wall = created >= SAFE_JUNCTIONS && random.nextInt(100) < WALL_PERCENT
            created++
            road.add(Junction(from + gap, kind < 2 || kind == 4, kind >= 2, wall))
        }
    }

    companion object {
        const val SPEED = 3f
        const val MAX_SPEED = 6f
        private const val ACCELERATION = 0.012f
        const val MAX_CAT_GAP = 2.4f
        const val CATCH_GAP = 0.6f
        const val BUMP_PENALTY = 1f
        private const val TURN_REWARD = 0.4f
        private const val CAT_CREEP = 0.05f
        private const val WALL_STOP = 0.2f
        private const val WALL_PERCENT = 35
        private const val SAFE_JUNCTIONS = 2
        private const val BUMP_SECONDS = 0.4f
        const val MIN_GAP = 5f
        const val MAX_GAP = 9f
        const val LATE_TOLERANCE = 0.5f
        const val TURN_SECONDS = 0.35f
        private const val LOOKAHEAD = 20f
        private const val KEEP_BEHIND = 10f
    }
}
