package com.example.rollingball

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameTest {

    private fun Game.driveTo(distance: Float) {
        while (totalDistance < distance) update(0.02f)
    }

    private fun Junction.openSide() = if (left) Side.LEFT else Side.RIGHT

    @Test
    fun goesStraightWithoutInput() {
        val game = Game(Random(1))
        game.driveTo(50f)
        assertEquals(0, game.turns)
        assertTrue(game.position >= 50f)
    }

    @Test
    fun takesTheRequestedBranchAndContinuesOnIt() {
        val game = Game(Random(1))
        val junction = game.junctions.first()
        val side = junction.openSide()

        game.requestTurn(side)
        game.driveTo(junction.position + 0.1f)

        assertEquals(1, game.turns)
        assertEquals(side, game.lastTurn)
        assertNull(game.pendingTurn)
        assertTrue(game.position < 1f)
        assertTrue(game.junctions.first().position >= Game.MIN_GAP)
    }

    @Test
    fun ignoresARequestForAMissingBranch() {
        val game = (0..100).map { Game(Random(it)) }
            .first { g -> g.junctions.first().let { it.left != it.right } }
        val junction = game.junctions.first()

        game.requestTurn(if (junction.left) Side.RIGHT else Side.LEFT)
        game.driveTo(junction.position + 0.1f)

        assertEquals(0, game.turns)
        assertNull(game.pendingTurn)
    }

    @Test
    fun acceptsASlightlyLateRequest() {
        val game = Game(Random(1))
        val junction = game.junctions.first()

        game.driveTo(junction.position + 0.1f)
        game.requestTurn(junction.openSide())

        assertEquals(1, game.turns)
    }

    @Test
    fun keepsAVeryLateRequestForTheNextJunction() {
        val game = Game(Random(1))
        val junction = game.junctions.first()
        val side = junction.openSide()

        game.driveTo(junction.position + 1f)
        game.requestTurn(side)

        assertEquals(0, game.turns)
        assertEquals(side, game.pendingTurn)
    }
}
