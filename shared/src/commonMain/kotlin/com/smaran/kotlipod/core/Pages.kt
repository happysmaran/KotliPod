package com.smaran.kotlipod.core

import com.smaran.kotlipod.core.audio.PlaybackState

// A full screen opened from a menu that is not itself a list.
internal interface Page {
    fun screen(playback: PlaybackState): Screen
    fun scroll(detents: Int) {}
    fun select() {}
    fun replace(text: String) {}

    // Whether Next and Previous move the page instead of changing the track.
    val usesSkipButtons: Boolean get() = false
    val acceptsText: Boolean get() = false

    // True if the page used Menu itself and should stay open.
    fun back(): Boolean = false

    // The page has nothing more to do and is closed.
    val finished: Boolean get() = false
}

internal class ClockPage(private val clock: DeviceClock) : Page {
    override fun screen(playback: PlaybackState) = ClockScreen(clock.now(), playback)
}

// Outlives its page, so timing continues while other screens are open.
internal class Stopwatch(private val clock: DeviceClock) {
    private var accumulatedMs = 0L
    private var startedAt: Long? = null

    val running: Boolean get() = startedAt != null
    val elapsedMs: Long get() = accumulatedMs + (startedAt?.let { clock.monotonicMs() - it } ?: 0L)

    fun toggle() {
        if (running) {
            accumulatedMs = elapsedMs
            startedAt = null
        } else {
            startedAt = clock.monotonicMs()
        }
    }

    fun reset() {
        accumulatedMs = 0L
        startedAt = null
    }
}

internal class StopwatchPage(private val stopwatch: Stopwatch) : Page {
    private var selected = 0

    override fun screen(playback: PlaybackState) = StopwatchScreen(
        elapsedMs = stopwatch.elapsedMs,
        running = stopwatch.running,
        buttons = listOf(if (stopwatch.running) "Stop" else "Start", "Reset"),
        selectedButton = selected,
        playback = playback,
    )

    override fun scroll(detents: Int) {
        selected = (selected + detents).coerceIn(0, 1)
    }

    override fun select() {
        if (selected == 0) stopwatch.toggle() else stopwatch.reset()
    }
}

private val MONTH_NAMES = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December",
)

// The wheel moves day by day and carries over into the neighbouring months.
internal class CalendarPage(private val clock: DeviceClock) : Page {
    private var year = clock.now().year
    private var month = clock.now().month
    private var day = clock.now().day

    override fun screen(playback: PlaybackState): Screen {
        val now = clock.now()
        return CalendarScreen(
            title = "${MONTH_NAMES[month - 1]} $year",
            firstWeekday = dayOfWeek(year, month, 1),
            dayCount = daysInMonth(year, month),
            selectedDay = day,
            today = now.day.takeIf { now.year == year && now.month == month },
            playback = playback,
        )
    }

    override fun scroll(detents: Int) {
        day += detents
        while (day < 1) {
            if (--month < 1) {
                month = 12
                year--
            }
            day += daysInMonth(year, month)
        }
        while (day > daysInMonth(year, month)) {
            day -= daysInMonth(year, month)
            if (++month > 12) {
                month = 1
                year++
            }
        }
    }
}

internal const val MAX_NOTE_CHARS = 4096

// `onEdited` receives the note when editing ends with changed text. Nothing is written to disk.
internal class NotePage(
    private var note: Note,
    private val editable: Boolean = false,
    private val onEdited: (Note) -> Unit = {},
) : Page {
    private var text = note.text
    private var editing = false
    private var first = 0

    override val acceptsText: Boolean get() = editing

    override fun screen(playback: PlaybackState): Screen {
        val lines = shownLines()
        if (editing) first = maxOf(0, lines.size - NOTE_ROWS)
        return NoteScreen(note.name, lines.drop(first).take(NOTE_ROWS), text, editing, playback)
    }

    override fun scroll(detents: Int) {
        if (editing) return
        first = (first + detents).coerceIn(0, maxOf(0, shownLines().size - NOTE_ROWS))
    }

    override fun select() {
        if (editable && !editing) editing = true
    }

    override fun replace(text: String) {
        if (editing) this.text = text.take(MAX_NOTE_CHARS)
    }

    override fun back(): Boolean {
        if (!editing) return false
        editing = false
        if (text != note.text) {
            note = note.copy(text = text)
            onEdited(note)
        }
        first = 0
        return true
    }

    // The cursor is drawn as an underscore at the end of the text.
    private fun shownLines() = wrapText(if (editing) "${text}_" else text, NOTE_COLUMNS)

    private companion object {
        const val NOTE_COLUMNS = 30
        const val NOTE_ROWS = 8
    }
}

internal class BrickPage(private val game: BrickGame, private val clock: DeviceClock) : Page {
    override val usesSkipButtons: Boolean get() = true

    override fun screen(playback: PlaybackState): Screen {
        game.advance(clock.monotonicMs())
        return BrickScreen(
            bricks = game.bricks.map { it.toList() },
            paddleX = game.paddleX,
            ballX = game.ballX,
            ballY = game.ballY,
            score = game.score,
            lives = game.lives,
            state = game.state,
            playback = playback,
        )
    }

    override fun scroll(detents: Int) = game.movePaddle(detents)

    override fun select() {
        game.advance(clock.monotonicMs())
        game.press()
    }
}

// Greedy word wrap by character count; words longer than a line are split.
internal fun wrapText(text: String, columns: Int): List<String> = text.lines().flatMap { paragraph ->
    val lines = mutableListOf<String>()
    var line = ""
    for (word in paragraph.split(' ', '\t').filter { it.isNotEmpty() }) {
        for (piece in word.chunked(columns)) {
            when {
                line.isEmpty() -> line = piece
                line.length + 1 + piece.length <= columns -> line += " $piece"
                else -> {
                    lines += line
                    line = piece
                }
            }
        }
    }
    lines += line
    lines
}

internal class PhotosPage(
    private val photos: List<Photo>,
    private val thumbnail: (Photo) -> PixelImage?,
    private val loadFull: (Photo, (PixelImage?) -> Unit) -> Unit,
) : Page {
    private var selected = 0
    private var viewing = false
    private var full: Pair<Photo, PixelImage?>? = null

    override fun screen(playback: PlaybackState): Screen {
        if (viewing) {
            val photo = photos[selected]
            return PhotoScreen(photo.name, full?.takeIf { it.first == photo }?.second, playback)
        }
        val pageStart = selected / PAGE_SIZE * PAGE_SIZE
        return PhotoGridScreen(
            thumbnails = photos.drop(pageStart).take(PAGE_SIZE).map(thumbnail),
            selected = selected - pageStart,
            position = if (photos.isEmpty()) 0 else selected + 1,
            count = photos.size,
            playback = playback,
        )
    }

    override fun scroll(detents: Int) {
        if (photos.isEmpty()) return
        selected = (selected + detents).coerceIn(0, photos.lastIndex)
        if (viewing) open()
    }

    override fun select() {
        if (photos.isEmpty() || viewing) return
        viewing = true
        open()
    }

    override fun back(): Boolean {
        if (!viewing) return false
        viewing = false
        full = null
        return true
    }

    private fun open() {
        val photo = photos[selected]
        if (full?.first == photo) return
        full = photo to null
        loadFull(photo) { image ->
            if (full?.first == photo) full = photo to image
        }
    }

    companion object {
        const val PAGE_SIZE = 12
    }
}

internal class ContrastPage(private var value: Float, private val onChange: (Float) -> Unit) : Page {
    override fun screen(playback: PlaybackState) = ContrastScreen(value, playback)

    override fun scroll(detents: Int) {
        value = (value + detents * STEP).coerceIn(0f, 1f)
        onChange(value)
    }

    private companion object {
        const val STEP = 0.05f
    }
}

// The first time through, the digits entered become the combination; after that they must match it.
// Menu does nothing while locked.
internal class LockPage(private var code: String?, private val onCodeSet: (String) -> Unit) : Page {
    private val entered = StringBuilder()
    private var digit = 0
    private var wrong = false
    private var unlocked = false

    override val finished: Boolean get() = unlocked

    override fun screen(playback: PlaybackState): Screen {
        val prompt = when {
            code == null -> "Set combination"
            wrong -> "Wrong combination"
            else -> "Enter combination"
        }
        return LockScreen(prompt, entered.length, CODE_LENGTH, digit, playback)
    }

    override fun scroll(detents: Int) {
        digit = ((digit + detents) % 10 + 10) % 10
    }

    override fun select() {
        wrong = false
        entered.append(digit)
        digit = 0
        if (entered.length < CODE_LENGTH) return
        val attempt = entered.toString()
        entered.clear()
        val expected = code
        when {
            expected == null -> {
                code = attempt
                onCodeSet(attempt)
            }
            attempt == expected -> unlocked = true
            else -> wrong = true
        }
    }

    override fun back(): Boolean = !unlocked

    private companion object {
        const val CODE_LENGTH = 4
    }
}
