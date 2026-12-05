package com.smaran.kotlipod.core

import com.smaran.kotlipod.core.audio.PlaybackState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExtrasTest {
    private class FakeClock(var date: DateTime = DateTime(2026, 12, 31, 9, 0, 0)) : DeviceClock {
        var ticks = 0L
        override fun now() = date
        override fun monotonicMs() = ticks
    }

    private val stopped = PlaybackState.Stopped

    @Test
    fun dayOfWeekMatchesKnownDates() {
        assertEquals(6, dayOfWeek(2000, 1, 1))
        assertEquals(4, dayOfWeek(2024, 2, 29))
        assertEquals(1, dayOfWeek(2026, 12, 7))
        assertEquals(1, dayOfWeek(1900, 1, 1))
    }

    @Test
    fun centuryYearsAreLeapOnlyWhenDivisibleBy400() {
        assertEquals(28, daysInMonth(1900, 2))
        assertEquals(29, daysInMonth(2000, 2))
    }

    @Test
    fun calendarScrollCarriesAcrossMonthsAndYears() {
        val page = CalendarPage(FakeClock())
        page.scroll(1)
        assertEquals("January 2027", (page.screen(stopped) as CalendarScreen).title)
        page.scroll(-32)
        val screen = page.screen(stopped) as CalendarScreen
        assertEquals("November 2026", screen.title)
        assertEquals(30, screen.selectedDay)
    }

    @Test
    fun stopwatchAccumulatesOnlyWhileRunning() {
        val clock = FakeClock()
        val stopwatch = Stopwatch(clock)
        stopwatch.toggle()
        clock.ticks = 1500
        stopwatch.toggle()
        clock.ticks = 9000
        assertEquals(1500L, stopwatch.elapsedMs)
        stopwatch.toggle()
        clock.ticks = 9500
        assertEquals(2000L, stopwatch.elapsedMs)
        stopwatch.reset()
        assertEquals(0L, stopwatch.elapsedMs)
    }

    @Test
    fun wrappingKeepsBlankLinesAndSplitsLongWords() {
        assertEquals(listOf("ab cd", "ef", "", "ghijk", "lm"), wrapText("ab cd ef\n\nghijklm", 5))
    }

    @Test
    fun boxFilterAveragesEachBlock() {
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        val source = PixelImage(4, 2, intArrayOf(black, white, white, white, white, black, white, white))
        val small = boxDownscale(source, 2, 2)
        assertEquals(2, small.width)
        assertEquals(1, small.height)
        assertEquals(listOf(0xFF7F7F7F.toInt(), white), small.argb.toList())
    }

    @Test
    fun boxFilterNeverEnlarges() {
        val small = boxDownscale(PixelImage(1, 1, intArrayOf(-1)), 40, 30)
        assertTrue(small.width == 1 && small.height == 1)
    }

    @Test
    fun menuOpensAnExtraAndMenuButtonReturns() {
        val pod = Pod(PlatformServices.Unavailable)
        pod.handle(Input.Scroll(2))
        pod.handle(Input.Select)
        pod.handle(Input.Select)
        assertTrue(pod.screen is ClockScreen)
        pod.handle(Input.Back)
        assertEquals("Extras", pod.screen.title)
    }

    private class NoteStore : LibraryScanner {
        override fun scan(folderPath: String) = emptyList<Song>()
        override fun scanNotes(folderPath: String) = listOf(Note("Old", "hello"))
    }

    private class OneFolder : FolderPicker {
        override fun pickFolder(initialLocation: String?, onResult: (PickedFolder?) -> Unit) =
            onResult(PickedFolder("/music", "music"))
    }

    private fun notesPod(): Pod {
        val services = PlatformServices(
            folderPicker = OneFolder(),
            libraryScanner = NoteStore(),
            audioPlayer = PlatformServices.Unavailable.audioPlayer,
            taskRunner = ImmediateTaskRunner,
        )
        return Pod(services).also { pod ->
            pod.chooseMusicFolder()
            repeat(2) { pod.handle(Input.Scroll(1)) }
            pod.handle(Input.Select)
            repeat(3) { pod.handle(Input.Scroll(1)) }
            pod.handle(Input.Select)
        }
    }

    private val Pod.rows get() = (screen as ListScreen).rows.map { it.text }

    private fun Pod.openOldNoteForEditing() {
        handle(Input.Scroll(1))
        handle(Input.Select)
        handle(Input.Select)
    }

    @Test
    fun anEditedNoteKeepsItsTextForTheRestOfTheSession() {
        val pod = notesPod()
        assertEquals(listOf("New Note", "Old"), pod.rows)
        pod.openOldNoteForEditing()
        pod.handle(Input.Replace("hello world"))
        assertEquals(listOf("hello world_"), (pod.screen as NoteScreen).lines)
        pod.handle(Input.Back)
        assertEquals(listOf("hello world"), (pod.screen as NoteScreen).lines)
        pod.handle(Input.Back)
        assertEquals("Notes", pod.screen.title)

        pod.handle(Input.Scroll(1))
        pod.handle(Input.Select)
        assertEquals("hello world", (pod.screen as NoteScreen).text)
    }

    @Test
    fun aNewNoteStartsEditingAndIsListedAfterItHasText() {
        val pod = notesPod()
        pod.handle(Input.Select)
        assertTrue((pod.screen as NoteScreen).editing)
        pod.handle(Input.Replace("hi"))
        pod.handle(Input.Back)
        pod.handle(Input.Back)
        assertEquals(listOf("New Note", "Note 1", "Old"), pod.rows)
    }

    @Test
    fun aNewNoteLeftEmptyIsNotKept() {
        val pod = notesPod()
        pod.handle(Input.Select)
        pod.handle(Input.Back)
        pod.handle(Input.Back)
        assertEquals(listOf("New Note", "Old"), pod.rows)
    }

    @Test
    fun noteTextIsLimitedAndIgnoredUnlessEditing() {
        val pod = notesPod()
        pod.handle(Input.Replace("ignored"))
        assertEquals(listOf("New Note", "Old"), pod.rows)
        pod.handle(Input.Select)
        pod.handle(Input.Replace("x".repeat(MAX_NOTE_CHARS + 10)))
        assertEquals(MAX_NOTE_CHARS, (pod.screen as NoteScreen).text.length)
    }

    @Test
    fun brickMovesWithTheWheelAndLaunchesOnSelect() {
        val clock = FakeClock()
        val services = PlatformServices(
            folderPicker = OneFolder(),
            libraryScanner = NoteStore(),
            audioPlayer = PlatformServices.Unavailable.audioPlayer,
            taskRunner = ImmediateTaskRunner,
            clock = clock,
        )
        val pod = Pod(services)
        pod.openBrick()
        val before = pod.screen as BrickScreen
        pod.handle(Input.Next)
        assertTrue((pod.screen as BrickScreen).paddleX > before.paddleX)
        pod.handle(Input.Select)
        assertEquals(BrickState.Playing, (pod.screen as BrickScreen).state)
    }
}
