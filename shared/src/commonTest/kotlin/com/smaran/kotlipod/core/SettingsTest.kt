package com.smaran.kotlipod.core

import com.smaran.kotlipod.core.audio.AudioPlayer
import com.smaran.kotlipod.core.audio.PlaybackState
import com.smaran.kotlipod.ui.marqueeOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsTest {
    private class Clock : DeviceClock {
        var ticks = 0L
        override fun now() = DateTime(2026, 12, 1, 0, 0, 0)
        override fun monotonicMs() = ticks
    }

    private class Player : AudioPlayer {
        override var state = PlaybackState.Stopped
        override var positionMs = 0L
        override var durationMs = 0L
        override var onTrackEnded: (() -> Unit)? = null
        val seeks = mutableListOf<Long>()
        override fun load(path: String) {
            durationMs = 120_000
            positionMs = 0
        }
        override fun play() {
            state = PlaybackState.Playing
        }
        override fun pause() {
            state = PlaybackState.Paused
        }
        override fun stop() {
            state = PlaybackState.Stopped
        }
        override fun seekTo(positionMs: Long) {
            seeks += positionMs
            this.positionMs = positionMs
        }
        override fun close() = Unit
    }

    private val clock = Clock()
    private val player = Player()
    private val pod = Pod(
        PlatformServices(
            folderPicker = PlatformServices.Unavailable.folderPicker,
            libraryScanner = PlatformServices.Unavailable.libraryScanner,
            audioPlayer = player,
            taskRunner = ImmediateTaskRunner,
            clock = clock,
        ),
    )

    private val song = Song("Title", "Artist", "Album", "Rock", 120, "/a.mp3")

    private fun Pod.openSettingsRow(row: Int) {
        handle(Input.Scroll(3))
        handle(Input.Select)
        handle(Input.Scroll(row))
        handle(Input.Select)
    }

    @Test
    fun everyMenuEntryOpensOrDoesSomething() {
        fun check(node: MenuNode, path: String) {
            node.children().forEach { child ->
                assertTrue(child.hasChildren || child.isAction, "$path/${child.title} does nothing")
                check(child, "$path/${child.title}")
            }
        }
        check(MenuTree.build(), "")
    }

    @Test
    fun contrastFollowsTheWheelAndStaysInRange() {
        pod.openSettingsRow(5)
        assertEquals("Contrast", pod.screen.title)
        pod.handle(Input.Scroll(4))
        assertEquals(0.7f, pod.display.contrast, 0.001f)
        pod.handle(Input.Scroll(100))
        assertEquals(1f, pod.display.contrast)
        pod.handle(Input.Scroll(-100))
        assertEquals(0f, pod.display.contrast)
        pod.handle(Input.Back)
        assertEquals("Settings", pod.screen.title)
    }

    @Test
    fun backlightGoesOutAfterItsTimeoutAndComesBackOnInput() {
        pod.openSettingsRow(4)
        assertEquals("Backlight: Off", (pod.screen as ListScreen).rows[4].text)
        assertFalse(pod.display.backlit)

        pod.handle(Input.Select)
        assertEquals("Backlight: 2 Secs", (pod.screen as ListScreen).rows[4].text)
        assertTrue(pod.display.backlit)
        assertTrue(pod.display.timed)

        clock.ticks = 1_999
        assertTrue(pod.display.backlit)
        clock.ticks = 2_001
        assertFalse(pod.display.backlit)

        clock.ticks = 2_500
        pod.handle(Input.Scroll(0))
        assertTrue(pod.display.backlit)
    }

    @Test
    fun theMainMenuBacklightEntryLightsTheScreenEvenWhenOff() {
        pod.openSettingsRow(4)
        pod.handle(Input.Back)
        pod.handle(Input.Back)
        pod.handle(Input.Scroll(-10))
        pod.handle(Input.Scroll(5))
        clock.ticks = 10
        pod.handle(Input.Select)
        assertTrue(pod.display.backlit)
        clock.ticks = 10_011
        assertFalse(pod.display.backlit)
    }

    @Test
    fun alwaysOnNeverTimesOut() {
        clock.ticks = 1_000_000
        assertTrue(pod.display.backlit)
        assertFalse(pod.display.timed)
    }

    @Test
    fun theWheelScrubsThePlaybackPositionAfterSelect() {
        pod.play(listOf(song), 0)
        player.positionMs = 10_000
        pod.handle(Input.Select)
        assertTrue((pod.screen as NowPlayingScreen).scrubbing)
        pod.handle(Input.Scroll(3))
        assertEquals(16_000L, player.positionMs)
        pod.handle(Input.Scroll(-100))
        assertEquals(0L, player.positionMs)
        pod.handle(Input.Scroll(1000))
        assertEquals(120_000L, player.positionMs)
    }

    @Test
    fun menuLeavesScrubbingBeforeLeavingNowPlaying() {
        pod.play(listOf(song), 0)
        pod.handle(Input.Select)
        pod.handle(Input.Back)
        val screen = pod.screen as NowPlayingScreen
        assertFalse(screen.scrubbing)
        pod.handle(Input.Back)
        assertTrue(pod.screen is ListScreen)
    }

    @Test
    fun theWheelDoesNotSeekUnlessScrubbing() {
        pod.play(listOf(song), 0)
        pod.handle(Input.Scroll(5))
        assertTrue(player.seeks.isEmpty())
    }

    @Test
    fun theScreenLockSetsACombinationThenRequiresIt() {
        fun enter(vararg digits: Int) = digits.forEach {
            pod.handle(Input.Scroll(it))
            pod.handle(Input.Select)
        }
        pod.openLock()
        assertEquals("Set combination", (pod.screen as LockScreen).prompt)
        enter(1, 2, 3, 4)
        assertEquals("Enter combination", (pod.screen as LockScreen).prompt)

        pod.handle(Input.Back)
        assertTrue(pod.screen is LockScreen)
        enter(0, 0, 0, 0)
        assertEquals("Wrong combination", (pod.screen as LockScreen).prompt)
        enter(1, 2, 3, 4)
        assertTrue(pod.screen is ListScreen)

        pod.openLock()
        assertEquals("Enter combination", (pod.screen as LockScreen).prompt)
    }

    @Test
    fun depthRisesWhenAScreenOpensAndFallsOnBack() {
        assertEquals(1, pod.depth)
        pod.handle(Input.Select)
        assertEquals(2, pod.depth)
        pod.openClock()
        assertEquals(3, pod.depth)
        pod.handle(Input.Back)
        assertEquals(2, pod.depth)
    }

    @Test
    fun aboutShowsWhatIsLoaded() {
        pod.openAbout()
        val screen = pod.screen as NoteScreen
        assertEquals("About", screen.title)
        assertTrue(screen.lines.any { it.startsWith("Songs: 0") })
    }

    @Test
    fun marqueeWaitsScrollsAndRestarts() {
        assertEquals(0f, marqueeOffset(56f, 0))
        assertEquals(0f, marqueeOffset(56f, 1_199))
        assertEquals(14f, marqueeOffset(56f, 1_700), 0.01f)
        assertEquals(56f, marqueeOffset(56f, 3_300))
        assertEquals(0f, marqueeOffset(56f, 2 * 1_200 + 2_000))
    }
}
