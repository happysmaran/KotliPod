package com.smaran.kotlipod.core

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

enum class BrickState { Ready, Playing, Paused, Won, Lost }

// Coordinates are in field units with the origin at the top left and y pointing down.
class BrickGame {
    var state = BrickState.Ready
        private set
    var lives = STARTING_LIVES
        private set
    var score = 0
        private set
    var paddleX = (FIELD_WIDTH - PADDLE_WIDTH) / 2
        private set
    var ballX = FIELD_WIDTH / 2
        private set
    var ballY = PADDLE_TOP - BALL_RADIUS
        private set

    // bricks[row][column]
    val bricks: List<BooleanArray> = List(ROWS) { BooleanArray(COLUMNS) { true } }

    private var velocityX = 0f
    private var velocityY = 0f
    private var lastMs: Long? = null

    private val broken get() = score / POINTS_PER_BRICK

    fun movePaddle(detents: Int) {
        paddleX = (paddleX + detents * PADDLE_STEP).coerceIn(0f, FIELD_WIDTH - PADDLE_WIDTH)
        if (state == BrickState.Ready) ballX = paddleX + PADDLE_WIDTH / 2
    }

    fun press() {
        when (state) {
            BrickState.Ready -> launch()
            BrickState.Playing -> state = BrickState.Paused
            BrickState.Paused -> state = BrickState.Playing
            BrickState.Won, BrickState.Lost -> restart()
        }
    }

    // Moves the game on to `nowMs`, a monotonic time. Long gaps count as at most MAX_FRAME_MS.
    fun advance(nowMs: Long) {
        val elapsed = (nowMs - (lastMs ?: nowMs)).coerceIn(0L, MAX_FRAME_MS)
        lastMs = nowMs
        if (state != BrickState.Playing) return

        val distance = speed() * elapsed
        // The ball moves at most one unit at a time so that it cannot pass through a brick.
        val steps = ceil(distance).toInt().coerceAtLeast(1)
        repeat(steps) {
            if (state == BrickState.Playing) step(distance / steps)
        }
    }

    private fun speed() = BASE_SPEED + SPEED_PER_BRICK * broken

    private fun launch() {
        val angle = LAUNCH_ANGLE_DEGREES * PI.toFloat() / 180f
        velocityX = sin(angle)
        velocityY = -cos(angle)
        state = BrickState.Playing
    }

    private fun restart() {
        bricks.forEach { it.fill(true) }
        score = 0
        lives = STARTING_LIVES
        resetBall()
    }

    private fun resetBall() {
        paddleX = (FIELD_WIDTH - PADDLE_WIDTH) / 2
        ballX = FIELD_WIDTH / 2
        ballY = PADDLE_TOP - BALL_RADIUS
        state = BrickState.Ready
    }

    private fun step(distance: Float) {
        ballX += velocityX * distance
        if (ballX - BALL_RADIUS < 0f) {
            ballX = BALL_RADIUS
            velocityX = -velocityX
        } else if (ballX + BALL_RADIUS > FIELD_WIDTH) {
            ballX = FIELD_WIDTH - BALL_RADIUS
            velocityX = -velocityX
        } else if (hitBrick()) {
            ballX -= velocityX * distance
            velocityX = -velocityX
        }

        ballY += velocityY * distance
        if (ballY - BALL_RADIUS < 0f) {
            ballY = BALL_RADIUS
            velocityY = -velocityY
        } else if (hitBrick()) {
            ballY -= velocityY * distance
            velocityY = -velocityY
        } else if (velocityY > 0f) {
            bounceOffPaddle()
        }

        if (ballY - BALL_RADIUS > FIELD_HEIGHT) loseLife()
        if (state == BrickState.Playing && bricks.all { row -> row.none { it } }) state = BrickState.Won
    }

    // Removes one brick the ball overlaps, if any.
    private fun hitBrick(): Boolean {
        val firstColumn = ((ballX - BALL_RADIUS) / BRICK_WIDTH).toInt().coerceAtLeast(0)
        val lastColumn = ((ballX + BALL_RADIUS) / BRICK_WIDTH).toInt().coerceAtMost(COLUMNS - 1)
        val firstRow = ((ballY - BALL_RADIUS - BRICKS_TOP) / BRICK_HEIGHT).toInt().coerceAtLeast(0)
        val lastRow = ((ballY + BALL_RADIUS - BRICKS_TOP) / BRICK_HEIGHT).toInt().coerceAtMost(ROWS - 1)
        if (ballY + BALL_RADIUS < BRICKS_TOP) return false
        for (row in firstRow..lastRow) {
            for (column in firstColumn..lastColumn) {
                if (bricks[row][column]) {
                    bricks[row][column] = false
                    score += POINTS_PER_BRICK
                    return true
                }
            }
        }
        return false
    }

    // Where the ball lands on the paddle sets its angle: the edges send it out at up to 60 degrees.
    private fun bounceOffPaddle() {
        val bottom = ballY + BALL_RADIUS
        val touching = bottom >= PADDLE_TOP && bottom <= PADDLE_TOP + PADDLE_HEIGHT + BALL_RADIUS
        if (!touching || ballX < paddleX - BALL_RADIUS || ballX > paddleX + PADDLE_WIDTH + BALL_RADIUS) return
        val offset = ((ballX - (paddleX + PADDLE_WIDTH / 2)) / (PADDLE_WIDTH / 2)).coerceIn(-1f, 1f)
        val angle = offset * MAX_BOUNCE_DEGREES * PI.toFloat() / 180f
        velocityX = sin(angle)
        velocityY = -cos(angle)
        ballY = PADDLE_TOP - BALL_RADIUS
    }

    private fun loseLife() {
        lives--
        if (lives == 0) {
            state = BrickState.Lost
        } else {
            resetBall()
        }
    }

    companion object {
        const val FIELD_WIDTH = 160f
        const val FIELD_HEIGHT = 96f
        const val COLUMNS = 8
        const val ROWS = 4
        const val BRICK_WIDTH = FIELD_WIDTH / COLUMNS
        const val BRICK_HEIGHT = 6f
        const val BRICKS_TOP = 8f
        const val PADDLE_WIDTH = 28f
        const val PADDLE_HEIGHT = 4f
        const val PADDLE_TOP = FIELD_HEIGHT - 8f
        const val BALL_RADIUS = 2.5f
        const val STARTING_LIVES = 3

        private const val PADDLE_STEP = 6f
        private const val BASE_SPEED = 0.08f
        private const val SPEED_PER_BRICK = 0.0012f
        private const val MAX_FRAME_MS = 50L
        private const val LAUNCH_ANGLE_DEGREES = 20f
        private const val MAX_BOUNCE_DEGREES = 60f
        private const val POINTS_PER_BRICK = 10
    }
}
