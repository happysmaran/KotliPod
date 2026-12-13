package com.smaran.kotlipod.ui

// the number of imports needed is insane
// flutter final boss
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.translate
import com.smaran.kotlipod.core.ContrastScreen
import com.smaran.kotlipod.core.Display
import com.smaran.kotlipod.core.LockScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.smaran.kotlipod.core.MAX_NOTE_CHARS
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import com.smaran.kotlipod.core.Input
import com.smaran.kotlipod.core.ListScreen
import com.smaran.kotlipod.core.StopwatchScreen
import com.smaran.kotlipod.core.PhotoScreen
import com.smaran.kotlipod.core.PhotoGridScreen
import com.smaran.kotlipod.core.NoteScreen
import com.smaran.kotlipod.core.ClockScreen
import com.smaran.kotlipod.core.BrickScreen
import com.smaran.kotlipod.core.CalendarScreen
import com.smaran.kotlipod.core.NowPlayingScreen
import com.smaran.kotlipod.core.RepeatMode
import com.smaran.kotlipod.core.Screen
import com.smaran.kotlipod.core.ShuffleMode
import com.smaran.kotlipod.core.WheelGeometry
import com.smaran.kotlipod.core.WheelGesture
import com.smaran.kotlipod.core.audio.PlaybackState

@Composable
fun PodView(
    screen: Screen,
    depth: Int,
    display: Display,
    onInput: (Input) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val gesture = remember { WheelGesture() }
    val bitmaps = remember { BitmapCache() }
    val currentOnInput by rememberUpdatedState(onInput)
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val slides = remember { SlideTracker() }
    slides.observe(screen, depth)
    val slideProgress = remember { Animatable(1f) }
    LaunchedEffect(slides.version) {
        if (slides.version > 0) {
            slideProgress.snapTo(0f)
            slideProgress.animateTo(1f, tween(SLIDE_MS, easing = FastOutSlowInEasing))
        }
    }

    val overlong = density.hasOverlongText(screen, textMeasurer)
    val marqueeKey = marqueeKey(screen)
    var marqueeMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(marqueeKey, overlong) {
        marqueeMs = 0L
        if (overlong) {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { marqueeMs = (it - start) / 1_000_000 }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Palette.Backdrop)
            .onKeyEvent { event ->
                val input = keyToInput(event)
                if (input != null) currentOnInput(input)
                input != null
            }
            .focusRequester(focusRequester)
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        val pxPerUnit = minOf(
            constraints.maxWidth / PodLayout.BODY_WIDTH,
            constraints.maxHeight / PodLayout.BODY_HEIGHT,
        )
        val width = with(density) { (PodLayout.BODY_WIDTH * pxPerUnit).toDp() }
        val height = with(density) { (PodLayout.BODY_HEIGHT * pxPerUnit).toDp() }

        if (screen is NoteScreen && screen.editing) {
            NoteTextField(
                initial = screen.text,
                onText = { currentOnInput(Input.Replace(it)) },
                restoreFocus = { focusRequester.requestFocus() },
            )
        }

        Canvas(
            modifier = Modifier
                .size(width, height)
                .pointerInput(pxPerUnit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val (downX, downY) = PodLayout.toWheel(
                            down.position.x / pxPerUnit,
                            down.position.y / pxPerUnit,
                        )
                        gesture.down(downX, downY, down.uptimeMillis)
                        do {
                            val change = awaitPointerEvent().changes.first()
                            if (change.pressed) {
                                val (x, y) = PodLayout.toWheel(
                                    change.position.x / pxPerUnit,
                                    change.position.y / pxPerUnit,
                                )
                                val detents = gesture.move(x, y, change.uptimeMillis)
                                if (detents != 0) currentOnInput(Input.Scroll(detents))
                            }
                            change.consume()
                        } while (change.pressed)
                        gesture.up()?.let { currentOnInput(it) }
                    }
                },
        ) {
            val progress = slideProgress.value
            val slide = slides.from?.takeIf { progress < 1f }?.let { Slide(it, slides.direction, progress) }
            scale(pxPerUnit, pivot = Offset.Zero) {
                drawPod(screen, display, textMeasurer, bitmaps, marqueeMs, slide)
            }
        }
    }
}

// Invisible: the note is drawn on the pod's screen, and the field only receives typing. On phones,
// focusing it raises the system keyboard.
@Composable
private fun NoteTextField(initial: String, onText: (String) -> Unit, restoreFocus: () -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    DisposableEffect(Unit) {
        onDispose {
            keyboard?.hide()
            restoreFocus()
        }
    }
    BasicTextField(
        value = value,
        onValueChange = { changed ->
            value = changed.copy(text = changed.text.take(MAX_NOTE_CHARS))
            onText(value.text)
        },
        modifier = Modifier.size(1.dp).alpha(0f).focusRequester(focus),
    )
}

// Keyboard shortcuts let the interface be exercised without a mouse while tuning the wheel.
private fun keyToInput(event: KeyEvent): Input? {
    if (event.type != KeyEventType.KeyDown) return null
    return when (event.key) {
        Key.DirectionDown -> Input.Scroll(1)
        Key.DirectionUp -> Input.Scroll(-1)
        Key.Enter -> Input.Select
        Key.Escape, Key.Backspace -> Input.Back
        Key.Spacebar -> Input.PlayPause
        Key.DirectionRight -> Input.Next
        Key.DirectionLeft -> Input.Previous
        else -> null
    }
}

private fun DrawScope.drawPod(
    screen: Screen,
    display: Display,
    text: TextMeasurer,
    bitmaps: BitmapCache,
    marqueeMs: Long,
    slide: Slide?,
) {
    drawRoundRect(
        color = Palette.Body,
        size = Size(PodLayout.BODY_WIDTH, PodLayout.BODY_HEIGHT),
        cornerRadius = CornerRadius(PodLayout.BODY_CORNER),
    )
    drawRoundRect(
        color = Palette.BodyEdge,
        size = Size(PodLayout.BODY_WIDTH, PodLayout.BODY_HEIGHT),
        cornerRadius = CornerRadius(PodLayout.BODY_CORNER),
        style = Stroke(width = 1.5f),
    )
    drawRoundRect(
        color = Palette.Bezel,
        topLeft = Offset(PodLayout.SCREEN_LEFT - 5f, PodLayout.SCREEN_TOP - 5f),
        size = Size(PodLayout.SCREEN_WIDTH + 10f, PodLayout.SCREEN_HEIGHT + 10f),
        cornerRadius = CornerRadius(5f),
    )
    drawScreen(screen, display, text, bitmaps, marqueeMs, slide)
    drawWheel(text)
}

// Everything on the emulated display passes through one filter, so backlight and contrast
// change every screen without each one knowing about them.
private fun DrawScope.drawScreen(
    screen: Screen,
    display: Display,
    text: TextMeasurer,
    bitmaps: BitmapCache,
    marqueeMs: Long,
    slide: Slide?,
) {
    val left = PodLayout.SCREEN_LEFT
    val top = PodLayout.SCREEN_TOP
    val width = PodLayout.SCREEN_WIDTH
    val bounds = Rect(left, top, left + width, top + PodLayout.SCREEN_HEIGHT)

    clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom) {
        val canvas = drawContext.canvas
        canvas.saveLayer(bounds, Paint().apply { colorFilter = displayFilter(display) })
        if (slide == null) {
            drawFrame(screen, text, bitmaps, marqueeMs)
        } else {
            val sign = slide.direction
            translate(-sign * width * slide.progress, 0f) { drawFrame(slide.from, text, bitmaps, null) }
            translate(sign * width * (1f - slide.progress), 0f) { drawFrame(screen, text, bitmaps, marqueeMs) }
        }
        canvas.restore()
    }
}

// Contrast 0.5 leaves colors unchanged; the backlight off dims everything but keeps it readable.
internal fun displayFilter(display: Display): ColorFilter {
    val gain = CONTRAST_MIN_GAIN + CONTRAST_GAIN_RANGE * display.contrast.coerceIn(0f, 1f)
    val dim = if (display.backlit) 1f else UNLIT_BRIGHTNESS
    val scale = gain * dim
    // Pivots around mid-grey; offsets are in 0..255 units.
    val offset = 127.5f * (1f - gain) * dim
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                scale, 0f, 0f, 0f, offset,
                0f, scale, 0f, 0f, offset,
                0f, 0f, scale, 0f, offset,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}

private const val CONTRAST_MIN_GAIN = 0.4f
private const val CONTRAST_GAIN_RANGE = 1.2f
private const val UNLIT_BRIGHTNESS = 0.3f

private fun DrawScope.drawFrame(screen: Screen, text: TextMeasurer, bitmaps: BitmapCache, marqueeMs: Long?) {
    drawRect(
        color = Palette.ScreenBackground,
        topLeft = Offset(PodLayout.SCREEN_LEFT, PodLayout.SCREEN_TOP),
        size = Size(PodLayout.SCREEN_WIDTH, PodLayout.SCREEN_HEIGHT),
    )

    when (screen) {
        is ListScreen -> drawList(screen, text, marqueeMs)
        is NowPlayingScreen -> drawNowPlaying(screen, text, marqueeMs)
        is ClockScreen -> drawClock(screen, text)
        is StopwatchScreen -> drawStopwatch(screen, text)
        is CalendarScreen -> drawCalendar(screen, text)
        is NoteScreen -> drawNote(screen, text)
        is PhotoGridScreen -> drawPhotoGrid(screen, text, bitmaps)
        is PhotoScreen -> drawPhoto(screen, text, bitmaps)
        is BrickScreen -> drawBrick(screen, text)
        is ContrastScreen -> drawContrast(screen, text)
        is LockScreen -> drawLock(screen, text)
    }

    drawTitleBar(screen.title, screen.playback, text, marqueeMs)
}

private fun DrawScope.drawList(screen: ListScreen, text: TextMeasurer, marqueeMs: Long?) {
    val left = PodLayout.SCREEN_LEFT
    val top = PodLayout.SCREEN_TOP
    val width = PodLayout.SCREEN_WIDTH

    val firstRow = screen.firstVisibleIndex
    val endRow = minOf(screen.rows.size, firstRow + screen.visibleRowCount)
    for (index in firstRow until endRow) {
        val rowTop = top + PodLayout.TITLE_BAR_HEIGHT + (index - firstRow) * PodLayout.ROW_HEIGHT
        val rowCenter = rowTop + PodLayout.ROW_HEIGHT / 2f
        val selected = index == screen.selectedIndex
        val ink = if (selected) Color.White else Color.Black
        if (selected) {
            drawRect(
                color = Palette.Selection,
                topLeft = Offset(left, rowTop),
                size = Size(width, PodLayout.ROW_HEIGHT),
            )
        }
        val row = screen.rows[index]
        drawLabel(
            measurer = text,
            label = row.text,
            x = left + 8f,
            centerY = rowCenter,
            maxWidth = ROW_TEXT_WIDTH,
            style = TextStyle(fontSize = 12f.toSp(), color = ink),
            marqueeMs = marqueeMs.takeIf { selected },
        )
        if (row.hasChildren) drawChevron(left + width - 11f, rowCenter, ink)
    }
}

private fun DrawScope.drawNowPlaying(screen: NowPlayingScreen, text: TextMeasurer, marqueeMs: Long?) {
    val left = PodLayout.SCREEN_LEFT
    val top = PodLayout.SCREEN_TOP + PodLayout.TITLE_BAR_HEIGHT
    val width = PodLayout.SCREEN_WIDTH
    val centerX = left + width / 2f
    val small = TextStyle(fontSize = 9f.toSp(), color = Color.Black)

    drawLabel(text, "${screen.trackNumber} of ${screen.trackCount}", left + 8f, top + 10f, 80f, small)
    val modes = listOfNotNull(
        "Shuffle".takeIf { screen.shuffle != ShuffleMode.Off },
        when (screen.repeat) {
            RepeatMode.Off -> null
            RepeatMode.One -> "Repeat 1"
            RepeatMode.All -> "Repeat"
        },
    ).joinToString("  ")
    if (modes.isNotEmpty()) drawLabel(text, modes, left + width - 45f, top + 10f, 90f, small, centered = true)

    val line = TextStyle(fontSize = 11f.toSp(), color = Color.Black)
    val heading = line.copy(fontWeight = FontWeight.Bold)
    drawLabel(text, screen.songTitle, centerX, top + 30f, PLAYING_TEXT_WIDTH, heading, centered = true, marqueeMs = marqueeMs)
    drawLabel(text, screen.artist, centerX, top + 46f, PLAYING_TEXT_WIDTH, line, centered = true, marqueeMs = marqueeMs)
    drawLabel(text, screen.album, centerX, top + 62f, PLAYING_TEXT_WIDTH, line, centered = true, marqueeMs = marqueeMs)

    val barLeft = left + 12f
    val barTop = top + 79f
    val barWidth = width - 24f
    val fraction = if (screen.durationMs > 0) {
        (screen.positionMs.toFloat() / screen.durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    drawRect(Palette.Selection, Offset(barLeft, barTop), Size(barWidth * fraction, 7f))
    drawRect(Palette.TitleBarLine, Offset(barLeft, barTop), Size(barWidth, 7f), style = Stroke(width = 1f))
    if (screen.scrubbing) drawScrubber(Offset(barLeft + barWidth * fraction, barTop + 3.5f))

    val timesY = barTop + 17f
    val remaining = (screen.durationMs - screen.positionMs).coerceAtLeast(0L)
    drawLabel(text, formatTime(screen.positionMs), barLeft, timesY, 60f, small)
    drawLabel(text, "-" + formatTime(remaining), barLeft + barWidth - 16f, timesY, 60f, small, centered = true)
}

private fun DrawScope.drawScrubber(center: Offset) {
    drawCircle(Color.White, 6f, center)
    drawCircle(Palette.Selection, 6f, center, style = Stroke(width = 1.5f))
}

private fun formatTime(milliseconds: Long): String {
    val seconds = milliseconds / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

private fun DrawScope.drawTitleBar(title: String, playback: PlaybackState, text: TextMeasurer, marqueeMs: Long?) {
    val left = PodLayout.SCREEN_LEFT
    val top = PodLayout.SCREEN_TOP
    val height = PodLayout.TITLE_BAR_HEIGHT
    val width = PodLayout.SCREEN_WIDTH

    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Palette.TitleBarTop, Palette.TitleBarBottom),
            startY = top,
            endY = top + height,
        ),
        topLeft = Offset(left, top),
        size = Size(width, height),
    )
    drawLine(
        color = Palette.TitleBarLine,
        start = Offset(left, top + height),
        end = Offset(left + width, top + height),
        strokeWidth = 1f,
    )
    drawLabel(
        measurer = text,
        label = title,
        x = left + width / 2f,
        centerY = top + height / 2f,
        maxWidth = TITLE_TEXT_WIDTH,
        style = TextStyle(fontSize = 12f.toSp(), fontWeight = FontWeight.Bold, color = Color.Black),
        centered = true,
        marqueeMs = marqueeMs,
    )

    val ink = Palette.Selection
    when (playback) {
        PlaybackState.Playing -> drawTriangle(left + 10f, top + height / 2f, 4f, ink, pointingRight = true)
        PlaybackState.Paused -> {
            drawRect(ink, Offset(left + 6f, top + 6f), Size(2.5f, 8f))
            drawRect(ink, Offset(left + 11f, top + 6f), Size(2.5f, 8f))
        }
        PlaybackState.Stopped -> Unit
    }

    val batteryLeft = left + width - 26f
    val batteryTop = top + 6f
    drawRect(
        color = Color(0xFF444444),
        topLeft = Offset(batteryLeft, batteryTop),
        size = Size(16f, 8f),
        style = Stroke(width = 1f),
    )
    drawRect(Color(0xFF444444), Offset(batteryLeft + 16f, batteryTop + 2.5f), Size(2f, 3f))
    drawRect(Palette.Battery, Offset(batteryLeft + 2f, batteryTop + 2f), Size(12f, 4f))
}

private fun DrawScope.drawWheel(text: TextMeasurer) {
    val center = Offset(PodLayout.WHEEL_CENTER_X, PodLayout.WHEEL_CENTER_Y)
    val radius = PodLayout.WHEEL_RADIUS
    val buttonRadius = radius * WheelGeometry.CENTER_FRACTION.toFloat()

    drawCircle(Palette.WheelRing, radius, center)
    drawCircle(Palette.BodyEdge, radius, center, style = Stroke(width = 1f))
    drawCircle(Palette.WheelButton, buttonRadius, center)
    drawCircle(Palette.BodyEdge, buttonRadius, center, style = Stroke(width = 1f))

    val glyph = Palette.WheelGlyph
    // Legends sit near the wheel's outer edge, leaving a small margin for the glyph's own size.
    val reach = radius - 16f

    drawLabel(
        measurer = text,
        label = "MENU",
        x = center.x,
        centerY = center.y - reach,
        maxWidth = 60f,
        style = TextStyle(fontSize = 10f.toSp(), fontWeight = FontWeight.Bold, color = glyph),
        centered = true,
    )

    val bottom = center.y + reach
    drawTriangle(center.x - 5f, bottom, 6f, glyph, pointingRight = true)
    drawRect(glyph, Offset(center.x + 2f, bottom - 5f), Size(2.5f, 10f))
    drawRect(glyph, Offset(center.x + 6.5f, bottom - 5f), Size(2.5f, 10f))

    val right = center.x + reach
    drawTriangle(right - 6f, center.y, 6f, glyph, pointingRight = true)
    drawTriangle(right + 2f, center.y, 6f, glyph, pointingRight = true)
    drawRect(glyph, Offset(right + 8.5f, center.y - 6f), Size(2.5f, 12f))

    val left = center.x - reach
    drawTriangle(left + 6f, center.y, 6f, glyph, pointingRight = false)
    drawTriangle(left - 2f, center.y, 6f, glyph, pointingRight = false)
    drawRect(glyph, Offset(left - 11f, center.y - 6f), Size(2.5f, 12f))
}

// Drawn as paths because some system fonts lack symbols such as the play triangle.
private fun DrawScope.drawTriangle(
    centerX: Float,
    centerY: Float,
    half: Float,
    color: Color,
    pointingRight: Boolean,
) {
    val direction = if (pointingRight) 1f else -1f
    val path = Path().apply {
        moveTo(centerX - half * direction, centerY - half)
        lineTo(centerX + half * direction, centerY)
        lineTo(centerX - half * direction, centerY + half)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawChevron(x: Float, centerY: Float, color: Color) {
    val path = Path().apply {
        moveTo(x - 2f, centerY - 4f)
        lineTo(x + 2f, centerY)
        lineTo(x - 2f, centerY + 4f)
    }
    drawPath(path, color, style = Stroke(width = 1.8f))
}

internal fun DrawScope.drawLabel(
    measurer: TextMeasurer,
    label: String,
    x: Float,
    centerY: Float,
    maxWidth: Float,
    style: TextStyle,
    centered: Boolean = false,
    // When given, text wider than maxWidth scrolls instead of being cut off with an ellipsis.
    marqueeMs: Long? = null,
) {
    if (marqueeMs != null) {
        val full = measurer.measure(text = label, style = style, softWrap = false, maxLines = 1)
        if (full.size.width > maxWidth) {
            val originX = if (centered) x - maxWidth / 2f else x
            val top = centerY - full.size.height / 2f
            val shift = marqueeOffset(full.size.width - maxWidth, marqueeMs)
            clipRect(originX, top, originX + maxWidth, top + full.size.height) {
                drawText(full, topLeft = Offset(originX - shift, top))
            }
            return
        }
    }
    val layout = measurer.measure(
        text = label,
        style = style,
        overflow = TextOverflow.Ellipsis,
        maxLines = 1,
        constraints = Constraints(maxWidth = maxWidth.toInt()),
    )
    val originX = if (centered) x - layout.size.width / 2f else x
    drawText(layout, topLeft = Offset(originX, centerY - layout.size.height / 2f))
}

private const val SLIDE_MS = 220

internal class Slide(val from: Screen, val direction: Int, val progress: Float)

// Going deeper slides the new screen in from the right; going back slides it in from the left.
internal class SlideTracker {
    private var lastScreen: Screen? = null
    private var lastDepth: Int? = null
    var from: Screen? = null
        private set
    var direction = 1
        private set
    var version = 0
        private set

    fun observe(screen: Screen, depth: Int) {
        val previousDepth = lastDepth
        if (previousDepth != null && depth != previousDepth) {
            from = lastScreen
            direction = if (depth > previousDepth) 1 else -1
            version++
        }
        lastScreen = screen
        lastDepth = depth
    }
}
