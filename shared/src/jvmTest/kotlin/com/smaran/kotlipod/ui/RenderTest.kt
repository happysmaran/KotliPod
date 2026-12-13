package com.smaran.kotlipod.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.smaran.kotlipod.core.DateTime
import com.smaran.kotlipod.core.DeviceClock
import com.smaran.kotlipod.core.Display
import com.smaran.kotlipod.core.FolderPicker
import com.smaran.kotlipod.core.ImmediateTaskRunner
import com.smaran.kotlipod.core.Input
import com.smaran.kotlipod.core.LibraryScanner
import com.smaran.kotlipod.core.ListScreen
import com.smaran.kotlipod.core.Photo
import com.smaran.kotlipod.core.PickedFolder
import com.smaran.kotlipod.core.PixelImage
import com.smaran.kotlipod.core.PlatformServices
import com.smaran.kotlipod.core.Pod
import com.smaran.kotlipod.core.Song
import java.io.File
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class RenderTest {
    private val clock = object : DeviceClock {
        var ticks = 0L
        override fun now() = DateTime(2026, 12, 14, 9, 5, 7)
        override fun monotonicMs() = ticks
    }

    private val songs = listOf(
        Song("A Very Long Song Title That Cannot Possibly Fit On The Screen", "Artist With A Rather Long Name Too", "An Album Title That Is Also Far Too Long", "Rock", 200, "/a.mp3"),
        Song("Short", "Band", "Album", "Rock", 200, "/b.mp3"),
    )

    private val scanner = object : LibraryScanner {
        override fun scan(folderPath: String) = songs
        override fun scanPhotos(folderPath: String) = List(5) { Photo("p$it", "/p$it.png") }
        override fun loadImage(path: String) = gradient(300 + path.length, 220)
    }

    private fun gradient(width: Int, height: Int) = PixelImage(
        width, height,
        IntArray(width * height) { i ->
            val x = i % width * 255 / width
            val y = i / width * 255 / height
            (0xFF shl 24) or (x shl 16) or (y shl 8) or 0x80
        },
    )

    private fun newPod() = Pod(
        PlatformServices(
            folderPicker = object : FolderPicker {
                override fun pickFolder(initialLocation: String?, onResult: (PickedFolder?) -> Unit) =
                    onResult(PickedFolder("/m", "m"))
            },
            libraryScanner = scanner,
            audioPlayer = PlatformServices.Unavailable.audioPlayer,
            taskRunner = ImmediateTaskRunner,
            clock = clock,
        ),
    )

    private fun render(pod: Pod, name: String, display: Display = pod.display, times: List<Long> = listOf(0L)): Bitmap {
        val scene = ImageComposeScene(540, 1170, Density(1f)) {
            PodView(screen = pod.screen, depth = pod.depth, display = display, onInput = {})
        }
        var bitmap = Bitmap()
        times.forEach { time ->
            val image: Image = scene.render(time * 1_000_000)
            bitmap = Bitmap.makeFromImage(image)
        }
        scene.close()
        val directory = File("build/render-check").apply { mkdirs() }
        val data = Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!
        File(directory, "$name.png").writeBytes(data.bytes)
        return bitmap
    }

    private fun Bitmap.brightness(x: Int, y: Int): Int = getColor(x, y) shr 8 and 0xFF

    private val whiteX = 270
    private val whiteY = 363

    @Test
    fun theDisplayFilterDimsAndFlattensTheScreen() {
        val pod = newPod()
        val normal = render(pod, "normal")
        assertEquals(255, normal.brightness(whiteX, whiteY))

        val unlit = render(pod, "unlit", Display(backlit = false, contrast = 0.5f, timed = false))
        assertTrue(unlit.brightness(whiteX, whiteY) in 70..82, "unlit=${unlit.brightness(whiteX, whiteY)}")

        val flat = render(pod, "low-contrast", Display(backlit = true, contrast = 0f, timed = false))
        assertTrue(flat.brightness(whiteX, whiteY) in 172..185, "flat=${flat.brightness(whiteX, whiteY)}")
    }

    @Test
    fun theBodyOutsideTheScreenIsNotAffectedByTheFilter() {
        val pod = newPod()
        val normal = render(pod, "body-normal")
        val unlit = render(pod, "body-unlit", Display(backlit = false, contrast = 0.5f, timed = false))
        assertEquals(normal.getColor(30, 1100), unlit.getColor(30, 1100))
    }

    @Test
    fun overlongTitlesScrollOnlyWhenSelectedAndRestart() {
        val pod = newPod()
        pod.chooseMusicFolder()
        pod.handle(Input.Select)
        pod.handle(Input.Scroll(3))
        pod.handle(Input.Select)
        assertTrue(pod.screen is ListScreen)
        assertEquals("Songs", pod.screen.title)
        val atRest = render(pod, "marquee-0", times = listOf(0L))
        val later = render(pod, "marquee-2s", times = listOf(0L, 16L, 3000L, 3016L))
        var differing = 0
        for (x in 40 until 480) for (y in 118 until 140) if (atRest.getColor(x, y) != later.getColor(x, y)) differing++
        assertNotEquals(0, differing, "selected row did not move")
    }

    @Test
    fun everyScreenRenders() {
        val pod = newPod()
        pod.chooseMusicFolder()
        pod.play(songs, 0)
        render(pod, "now-playing")
        pod.handle(Input.Select)
        render(pod, "now-playing-scrub")
        pod.handle(Input.Back)
        pod.handle(Input.Back)

        listOf<Pair<String, (Pod) -> Unit>>(
            "clock" to Pod::openClock,
            "stopwatch" to Pod::openStopwatch,
            "calendar" to Pod::openCalendar,
            "brick" to Pod::openBrick,
            "lock" to Pod::openLock,
            "contrast" to Pod::openContrast,
            "about" to Pod::openAbout,
            "photos" to Pod::openPhotos,
        ).forEach { (name, open) ->
            val fresh = newPod().also { it.chooseMusicFolder() }
            open(fresh)
            render(fresh, name)
        }
    }

    private fun Bitmap.screenPixels(): List<Int> =
        (75 until 465 step 3).flatMap { x -> (120 until 365 step 3).map { y -> getColor(x, y) } }

    @Test
    fun openingAScreenSlidesItInFromTheRightAndGoingBackSlidesItFromTheLeft() {
        val pod = newPod()
        var screen by mutableStateOf(pod.screen)
        var depth by mutableStateOf(pod.depth)
        val scene = ImageComposeScene(540, 1170, Density(1f)) {
            PodView(screen = screen, depth = depth, display = Display.Default, onInput = {})
        }
        fun frame(millis: Long): List<Int> = Bitmap.makeFromImage(scene.render(millis * 1_000_000)).screenPixels()

        val start = frame(0)
        pod.handle(Input.Select)
        screen = pod.screen
        depth = pod.depth
        frame(100)
        frame(116)
        val middle = frame(216)
        val end = frame(1_000)
        assertNotEquals(start, middle)
        assertNotEquals(end, middle)
        assertNotEquals(start, end)

        pod.handle(Input.Back)
        screen = pod.screen
        depth = pod.depth
        frame(1_100)
        frame(1_116)
        val backMiddle = frame(1_216)
        val backEnd = frame(2_000)
        assertNotEquals(backEnd, backMiddle)
        assertEquals(start, backEnd)
        scene.close()
    }
}
