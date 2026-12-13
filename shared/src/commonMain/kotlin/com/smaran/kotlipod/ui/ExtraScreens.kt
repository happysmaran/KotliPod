package com.smaran.kotlipod.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.smaran.kotlipod.core.BrickScreen
import com.smaran.kotlipod.core.BrickGame
import com.smaran.kotlipod.core.BrickState
import com.smaran.kotlipod.core.CalendarScreen
import com.smaran.kotlipod.core.ClockScreen
import com.smaran.kotlipod.core.ContrastScreen
import com.smaran.kotlipod.core.LockScreen
import com.smaran.kotlipod.core.NoteScreen
import com.smaran.kotlipod.core.PhotoGridScreen
import com.smaran.kotlipod.core.PhotoScreen
import com.smaran.kotlipod.core.PixelImage
import com.smaran.kotlipod.core.StopwatchScreen

private const val LEFT = PodLayout.SCREEN_LEFT
private const val TOP = PodLayout.SCREEN_TOP + PodLayout.TITLE_BAR_HEIGHT
private const val WIDTH = PodLayout.SCREEN_WIDTH
private const val CENTER_X = LEFT + WIDTH / 2f

private fun Int.twoDigits() = toString().padStart(2, '0')

private fun DrawScope.style(size: Float, color: Color = Color.Black, bold: Boolean = false) =
    TextStyle(fontSize = size.toSp(), color = color, fontWeight = if (bold) FontWeight.Bold else null)

internal fun DrawScope.drawClock(screen: ClockScreen, text: TextMeasurer) {
    val time = screen.time
    val clock = "${time.hour}:${time.minute.twoDigits()}:${time.second.twoDigits()}"
    val date = "${time.year}-${time.month.twoDigits()}-${time.day.twoDigits()}"
    drawLabel(text, clock, CENTER_X, TOP + 45f, WIDTH, style(30f, bold = true), centered = true)
    drawLabel(text, date, CENTER_X, TOP + 80f, WIDTH, style(12f), centered = true)
}

internal fun DrawScope.drawStopwatch(screen: StopwatchScreen, text: TextMeasurer) {
    val hundredths = screen.elapsedMs / 10
    val seconds = (hundredths / 100).toInt()
    val elapsed = "${seconds / 60}:${(seconds % 60).twoDigits()}.${(hundredths % 100).toInt().twoDigits()}"
    drawLabel(text, elapsed, CENTER_X, TOP + 40f, WIDTH, style(28f, bold = true), centered = true)

    screen.buttons.forEachIndexed { index, label ->
        val left = LEFT + 20f + index * 76f
        val selected = index == screen.selectedButton
        if (selected) drawRect(Palette.Selection, Offset(left, TOP + 74f), Size(60f, 20f))
        drawRect(Palette.TitleBarLine, Offset(left, TOP + 74f), Size(60f, 20f), style = Stroke(width = 1f))
        val ink = if (selected) Color.White else Color.Black
        drawLabel(text, label, left + 30f, TOP + 84f, 56f, style(11f, ink), centered = true)
    }
}

internal fun DrawScope.drawCalendar(screen: CalendarScreen, text: TextMeasurer) {
    val cellWidth = WIDTH / 7f
    val cellHeight = 15f
    "SMTWTFS".forEachIndexed { column, letter ->
        val x = LEFT + (column + 0.5f) * cellWidth
        drawLabel(text, letter.toString(), x, TOP + 9f, cellWidth, style(9f, bold = true), centered = true)
    }
    for (day in 1..screen.dayCount) {
        val cell = screen.firstWeekday + day - 1
        val left = LEFT + (cell % 7) * cellWidth
        val top = TOP + 18f + (cell / 7) * cellHeight
        val selected = day == screen.selectedDay
        if (selected) drawRect(Palette.Selection, Offset(left, top), Size(cellWidth, cellHeight))
        if (day == screen.today) {
            drawRect(Palette.Selection, Offset(left, top), Size(cellWidth, cellHeight), style = Stroke(width = 1f))
        }
        val ink = if (selected) Color.White else Color.Black
        val x = left + cellWidth / 2f
        drawLabel(text, day.toString(), x, top + cellHeight / 2f, cellWidth, style(9f, ink), centered = true)
    }
}

internal fun DrawScope.drawNote(screen: NoteScreen, text: TextMeasurer) {
    if (screen.lines.isEmpty() && !screen.editing) {
        drawLabel(text, "Empty", CENTER_X, TOP + 50f, WIDTH, style(10f), centered = true)
    }
    screen.lines.forEachIndexed { index, line ->
        drawLabel(text, line, LEFT + 5f, TOP + 9f + index * 13.5f, WIDTH - 8f, style(10f))
    }
}

internal fun DrawScope.drawPhotoGrid(screen: PhotoGridScreen, text: TextMeasurer, bitmaps: BitmapCache) {
    if (screen.count == 0) {
        drawLabel(text, "No Photos", CENTER_X, TOP + 50f, WIDTH, style(12f), centered = true)
        return
    }
    screen.thumbnails.forEachIndexed { index, image ->
        val left = LEFT + 4f + (index % 4) * 42.5f
        val top = TOP + 3f + (index / 4) * 33f
        if (image == null) {
            drawRect(Palette.TitleBarBottom, Offset(left, top), Size(40f, 30f))
        } else {
            drawCentered(bitmaps[image], left + 20f, top + 15f)
        }
        if (index == screen.selected) {
            drawRect(Palette.Selection, Offset(left, top), Size(40f, 30f), style = Stroke(width = 2f))
        }
    }
    val counter = "${screen.position} of ${screen.count}"
    drawLabel(text, counter, CENTER_X, TOP + 105f, WIDTH, style(9f), centered = true)
}

internal fun DrawScope.drawPhoto(screen: PhotoScreen, text: TextMeasurer, bitmaps: BitmapCache) {
    val image = screen.image
    if (image == null) {
        drawLabel(text, "Loading…", CENTER_X, TOP + 56f, WIDTH, style(12f), centered = true)
    } else {
        drawCentered(bitmaps[image], CENTER_X, TOP + 56f)
    }
}

private fun DrawScope.drawCentered(bitmap: ImageBitmap, centerX: Float, centerY: Float) {
    translate(centerX - bitmap.width / 2f, centerY - bitmap.height / 2f) {
        drawImage(bitmap)
    }
}

// Compose has no common way to build a bitmap from an array, so each image is painted once and kept.
internal class BitmapCache {
    private val bitmaps = LinkedHashMap<PixelImage, ImageBitmap>()

    operator fun get(image: PixelImage): ImageBitmap = bitmaps.getOrPut(image) {
        if (bitmaps.size >= CAPACITY) bitmaps.remove(bitmaps.keys.first())
        paint(image)
    }

    private fun paint(image: PixelImage): ImageBitmap {
        val bitmap = ImageBitmap(image.width, image.height)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply { isAntiAlias = false }
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                paint.color = Color(image.argb[y * image.width + x])
                canvas.drawRect(Rect(x.toFloat(), y.toFloat(), x + 1f, y + 1f), paint)
            }
        }
        return bitmap
    }

    private companion object {
        const val CAPACITY = 64
    }
}

private val BRICK_COLORS = listOf(Color(0xFFE53935), Color(0xFFFB8C00), Color(0xFFFDD835), Color(0xFF43A047))

internal fun DrawScope.drawBrick(screen: BrickScreen, text: TextMeasurer) {
    val left = LEFT + 8f
    val top = TOP + 2f
    drawRect(Color.Black, Offset(left, top), Size(BrickGame.FIELD_WIDTH, BrickGame.FIELD_HEIGHT))

    screen.bricks.forEachIndexed { row, columns ->
        columns.forEachIndexed { column, alive ->
            if (!alive) return@forEachIndexed
            val x = left + column * BrickGame.BRICK_WIDTH
            val y = top + BrickGame.BRICKS_TOP + row * BrickGame.BRICK_HEIGHT
            drawRect(BRICK_COLORS[row % BRICK_COLORS.size], Offset(x + 0.5f, y + 0.5f), Size(BrickGame.BRICK_WIDTH - 1f, BrickGame.BRICK_HEIGHT - 1f))
        }
    }
    drawRect(Color.White, Offset(left + screen.paddleX, top + BrickGame.PADDLE_TOP), Size(BrickGame.PADDLE_WIDTH, BrickGame.PADDLE_HEIGHT))
    drawCircle(Color.White, BrickGame.BALL_RADIUS, Offset(left + screen.ballX, top + screen.ballY))

    val message = when (screen.state) {
        BrickState.Ready -> "Press to launch"
        BrickState.Paused -> "Paused"
        BrickState.Won -> "You win! Press to restart"
        BrickState.Lost -> "Game over. Press to restart"
        BrickState.Playing -> null
    }
    if (message != null) drawLabel(text, message, CENTER_X, top + 60f, WIDTH, style(10f, Color.White, bold = true), centered = true)
    drawLabel(text, "Score ${screen.score}   Lives ${screen.lives}", CENTER_X, TOP + 105f, WIDTH, style(9f), centered = true)
}

internal fun DrawScope.drawContrast(screen: ContrastScreen, text: TextMeasurer) {
    val barLeft = LEFT + 16f
    val barWidth = WIDTH - 32f
    val barTop = TOP + 48f
    drawRect(Palette.Selection, Offset(barLeft, barTop), Size(barWidth * screen.value, 12f))
    drawRect(Palette.TitleBarLine, Offset(barLeft, barTop), Size(barWidth, 12f), style = Stroke(width = 1f))
    drawLabel(text, "Turn wheel to adjust", CENTER_X, TOP + 80f, WIDTH, style(10f), centered = true)
}

internal fun DrawScope.drawLock(screen: LockScreen, text: TextMeasurer) {
    drawLabel(text, screen.prompt, CENTER_X, TOP + 18f, WIDTH, style(12f, bold = true), centered = true)
    val boxWidth = 24f
    val gap = 8f
    val left = CENTER_X - (screen.codeLength * boxWidth + (screen.codeLength - 1) * gap) / 2f
    repeat(screen.codeLength) { index ->
        val x = left + index * (boxWidth + gap)
        val current = index == screen.enteredCount
        val label = when {
            index < screen.enteredCount -> "•"
            current -> screen.digit.toString()
            else -> ""
        }
        if (current) drawRect(Palette.Selection, Offset(x, TOP + 44f), Size(boxWidth, 30f))
        drawRect(Palette.TitleBarLine, Offset(x, TOP + 44f), Size(boxWidth, 30f), style = Stroke(width = 1f))
        val ink = if (current) Color.White else Color.Black
        drawLabel(text, label, x + boxWidth / 2f, TOP + 59f, boxWidth, style(18f, ink, bold = true), centered = true)
    }
    drawLabel(text, "Turn to choose and press to enter", CENTER_X, TOP + 92f, WIDTH, style(9f), centered = true)
}
