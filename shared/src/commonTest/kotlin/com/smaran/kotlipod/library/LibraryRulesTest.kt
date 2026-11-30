package com.smaran.kotlipod.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LibraryRulesTest {
    @Test
    fun recognisesSupportedExtensionsCaseInsensitively() {
        assertTrue(isAudioFileName("a.mp3"))
        assertTrue(isAudioFileName("b.M4A"))
        assertTrue(isAudioFileName("c.aiff"))
        assertFalse(isAudioFileName("cover.jpg"))
        assertFalse(isAudioFileName("mp3"))
    }

    @Test
    fun ignoresMacCompanionFiles() {
        assertFalse(isAudioFileName("._a.mp3"))
    }

    @Test
    fun missingTagsFallBackToTheFileName() {
        val song = buildSong("My Song.mp3", "/m/My Song.mp3", null)
        assertEquals("My Song", song.title)
        assertEquals("Unknown Artist", song.artist)
        assertEquals("/m/My Song.mp3", song.path)
    }

    @Test
    fun blankTagFieldsFallBackIndividually() {
        val song = buildSong("x.m4a", "/x.m4a", SongTags("T", " ", null, "Jazz", 90))
        assertEquals("T", song.title)
        assertEquals("Unknown Artist", song.artist)
        assertEquals("Jazz", song.genre)
        assertEquals(90, song.durationSeconds)
    }

    @Test
    fun readsTrackNumbersWithOrWithoutATotal() {
        assertEquals(3, parseNumberTag("3"))
        assertEquals(3, parseNumberTag("3/12"))
        assertEquals(0, parseNumberTag(""))
        assertEquals(0, parseNumberTag(null))
    }

    @Test
    fun playlistParsingSkipsCommentsAndBlankLines() {
        val text = "\uFEFF#EXTM3U\r\n#EXTINF:1,x\r\na.mp3\r\n\r\n sub/b.mp3 \r\n"
        assertEquals(listOf("a.mp3", "sub/b.mp3"), parseM3u(text))
    }
}
