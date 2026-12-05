package com.smaran.kotlipod.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BrickGameTest {
    private fun play(game: BrickGame, seconds: Int) {
        var now = 0L
        game.advance(now)
        repeat(seconds * 60) {
            now += 16
            game.advance(now)
        }
    }

    private fun BrickGame.remaining() = bricks.sumOf { row -> row.count { it } }

    @Test
    fun theBallFollowsThePaddleUntilLaunched() {
        val game = BrickGame()
        game.movePaddle(-5)
        assertEquals(game.paddleX + BrickGame.PADDLE_WIDTH / 2, game.ballX)
        assertEquals(BrickState.Ready, game.state)
    }

    @Test
    fun theBallBouncesOffTheWallsAndStaysInsideTheField() {
        val game = BrickGame()
        game.press()
        var now = 0L
        game.advance(now)
        repeat(600) {
            now += 16
            game.advance(now)
            assertTrue(game.ballX in 0f..BrickGame.FIELD_WIDTH, "x=${game.ballX}")
            assertTrue(game.ballY >= 0f, "y=${game.ballY}")
        }
    }

    @Test
    fun hittingABrickRemovesItAndScores() {
        val game = BrickGame()
        game.press()
        play(game, 5)
        assertTrue(game.remaining() < BrickGame.ROWS * BrickGame.COLUMNS)
        assertEquals((BrickGame.ROWS * BrickGame.COLUMNS - game.remaining()) * 10, game.score)
    }

    @Test
    fun missingTheBallCostsALifeAndEventuallyLosesTheGame() {
        val game = BrickGame()
        repeat(BrickGame.STARTING_LIVES) {
            game.movePaddle(-100)
            game.press()
            // The ball launches towards the right, so a paddle parked at the far left cannot reach it.
            play(game, 30)
        }
        assertEquals(BrickState.Lost, game.state)
        assertEquals(0, game.lives)
    }

    @Test
    fun pressingAfterTheGameEndsStartsANewOne() {
        val game = BrickGame()
        repeat(BrickGame.STARTING_LIVES) {
            game.movePaddle(-100)
            game.press()
            play(game, 30)
        }
        game.press()
        assertEquals(BrickState.Ready, game.state)
        assertEquals(BrickGame.STARTING_LIVES, game.lives)
        assertEquals(0, game.score)
        assertEquals(BrickGame.ROWS * BrickGame.COLUMNS, game.remaining())
    }

    @Test
    fun pausingFreezesTheBall() {
        val game = BrickGame()
        game.press()
        game.advance(0)
        game.advance(16)
        game.press()
        val x = game.ballX
        val y = game.ballY
        game.advance(500)
        assertEquals(x, game.ballX)
        assertEquals(y, game.ballY)
        assertEquals(BrickState.Paused, game.state)
    }

    @Test
    fun aLongPauseInTimeDoesNotTeleportTheBall() {
        val game = BrickGame()
        game.press()
        game.advance(0)
        game.advance(60_000)
        assertTrue(game.ballY > 0f && game.ballY <= BrickGame.PADDLE_TOP)
    }
}
