package com.smaran.kotlipod.core

import com.smaran.kotlipod.core.audio.PlaybackState

// A full screen opened from a menu that is not itself a list.
internal interface Page {
    fun screen(playback: PlaybackState): Screen
    fun scroll(detents: Int) {}
    fun select() {}

    // True if the page used Menu itself and should stay open.
    fun back(): Boolean = false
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

internal class NotePage(private val note: Note) : Page {
    private val lines = wrapText(note.text, NOTE_COLUMNS)
    private var first = 0

    override fun screen(playback: PlaybackState) =
        NoteScreen(note.name, lines.drop(first).take(NOTE_ROWS), playback)

    override fun scroll(detents: Int) {
        first = (first + detents).coerceIn(0, maxOf(0, lines.size - NOTE_ROWS))
    }

    private companion object {
        const val NOTE_COLUMNS = 30
        const val NOTE_ROWS = 8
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
