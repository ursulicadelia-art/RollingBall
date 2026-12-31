package com.example.rollingball

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameTest {

    private fun Game.driveTo(distance: Float) {
        while (!isOver && totalDistance < distance) update(0.02f)
    }

    private fun Junction.openSide() = if (left) Side.LEFT else Side.RIGHT

    private fun Game.nextJunction() = junctions.first { it.position > position }

    /** A game whose third junction is the first dead end. */
    private fun gameWithEarlyDeadEnd() =
        (0..200).map { Game(Random(it)) }.first { it.junctions[2].wall }

    @Test
    fun goesStraightWithoutInput() {
        val game = Game(Random(1))
        game.driveTo(9.9f)
        assertEquals(0, game.turns)
        assertTrue(game.position >= 9.9f)
    }

    @Test
    fun hittingADeadEndTurnsTheBallAndBringsTheCatCloser() {
        val game = gameWithEarlyDeadEnd()
        while (!game.isOver && game.turns == 0) game.update(0.02f)

        assertEquals(1, game.bumps)
        assertEquals(1, game.turns)
        assertTrue(game.turnedAtWall)
        assertTrue(game.catGap <= Game.MAX_CAT_GAP - Game.BUMP_PENALTY)
        assertFalse(game.isOver)
    }

    @Test
    fun turningBeforeADeadEndAvoidsIt() {
        val game = gameWithEarlyDeadEnd()
        val wall = game.junctions[2]
        game.driveTo(wall.position - 2f)
        val gap = game.catGap

        game.requestTurn(wall.openSide())
        while (!game.isOver && game.turns == 0) game.update(0.02f)

        assertEquals(0, game.bumps)
        assertTrue(game.catGap > gap)
    }

    @Test
    fun theRoadStopsAtADeadEnd() {
        assertEquals(3, gameWithEarlyDeadEnd().junctions.size)
    }

    @Test
    fun theCatCatchesAPlayerWhoNeverSwipes() {
        val game = Game(Random(1))
        repeat(10_000) { game.update(0.02f) }

        assertTrue(game.isOver)
        val distance = game.totalDistance
        game.update(1f)
        assertEquals(distance, game.totalDistance, 0f)
    }

    @Test
    fun speedIncreasesUpToALimit() {
        val game = Game(Random(1))
        assertEquals(Game.SPEED, game.speed, 0f)
        while (!game.isOver && game.totalDistance < 1000f) {
            // Always swipe in time so the cat never wins.
            game.requestTurn(game.nextJunction().openSide())
            game.update(0.02f)
        }

        assertFalse(game.isOver)
        assertEquals(Game.MAX_SPEED, game.speed, 0f)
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
