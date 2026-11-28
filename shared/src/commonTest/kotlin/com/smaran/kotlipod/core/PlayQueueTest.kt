package com.smaran.kotlipod.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayQueueTest {
    private val songs = (0 until 12).map { Song("S$it", "Artist", "Album ${it / 3}", "Rock", 100, "/$it.mp3") }

    private fun PlayQueue.remaining(): List<String> {
        val titles = mutableListOf(current!!.title)
        while (next()) titles += current!!.title
        return titles
    }

    @Test
    fun playsInListOrderAndStopsAtTheEnd() {
        val queue = PlayQueue()
        queue.start(songs, 10)
        assertEquals(listOf("S10", "S11"), queue.remaining())
        assertEquals("S11", queue.current?.title)
    }

    @Test
    fun repeatAllWrapsInBothDirections() {
        val queue = PlayQueue()
        queue.cycleRepeat()
        queue.cycleRepeat()
        queue.start(songs, 0)
        assertTrue(queue.previous())
        assertEquals("S11", queue.current?.title)
        assertTrue(queue.next())
        assertEquals("S0", queue.current?.title)
    }

    @Test
    fun thereIsNothingBeforeTheFirstSongWithoutRepeat() {
        val queue = PlayQueue()
        queue.start(songs, 0)
        assertFalse(queue.previous())
    }

    @Test
    fun shufflingSongsStartsWithTheChosenOneAndPlaysEachOnce() {
        val queue = PlayQueue(Random(1))
        queue.start(songs, 5, ShuffleMode.Songs)
        assertEquals(1, queue.trackNumber)
        val played = queue.remaining()
        assertEquals("S5", played.first())
        assertEquals(songs.map { it.title }.sorted(), played.sorted())
    }

    @Test
    fun shufflingAlbumsKeepsEachAlbumTogetherAndInOrder() {
        val queue = PlayQueue(Random(1))
        queue.cycleShuffle()
        queue.cycleShuffle()
        queue.start(songs, 3)
        val played = queue.remaining().map { it.drop(1).toInt() }
        assertEquals(listOf(3, 4, 5), played.take(3))
        played.chunked(3).forEach { album -> assertEquals(listOf(album[0], album[0] + 1, album[0] + 2), album) }
        assertEquals(12, played.toSet().size)
    }

    @Test
    fun turningShuffleOffRestoresListOrderAtTheCurrentSong() {
        val queue = PlayQueue(Random(1))
        queue.cycleShuffle()
        queue.start(songs, 4)
        queue.next()
        val current = queue.current
        queue.cycleShuffle()
        queue.cycleShuffle()
        assertEquals(ShuffleMode.Off, queue.shuffle)
        assertEquals(current, queue.current)
        assertEquals(songs.indexOf(current) + 1, queue.trackNumber)
    }

    @Test
    fun fisherYatesProducesEveryOrderingAboutEquallyOften() {
        val random = Random(7)
        val counts = mutableMapOf<List<Int>, Int>()
        repeat(6000) {
            val order = fisherYatesShuffled(listOf(1, 2, 3), random)
            counts[order] = (counts[order] ?: 0) + 1
        }
        assertEquals(6, counts.size)
        assertTrue(counts.values.all { it in 850..1150 }, counts.toString())
    }
}
