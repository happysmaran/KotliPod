package com.smaran.kotlipod.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class MergeSortTest {
    @Test
    fun agreesWithTheStableStandardSortOnManySizes() {
        val random = Random(3)
        // Few distinct keys force many ties, so any instability would show up as a mismatch.
        val byKey = compareBy<Pair<Int, Int>> { it.first }
        for (size in 0..200) {
            val items = List(size) { random.nextInt(8) to it }
            assertEquals(items.sortedWith(byKey), mergeSortedWith(items, byKey), "size $size")
        }
    }

    @Test
    fun leavesTheInputUntouched() {
        val items = listOf(3, 1, 2)
        assertEquals(listOf(1, 2, 3), mergeSortedWith(items, naturalOrder()))
        assertEquals(listOf(3, 1, 2), items)
    }

    @Test
    fun albumTracksSortByDiscThenTrackThenTitle() {
        fun song(title: String, disc: Int, track: Int) = Song(title, "A", "B", "C", 1, title, track, disc)
        val songs = listOf(song("d", 2, 1), song("c", 1, 10), song("b", 1, 2), song("a", 1, 2))
        assertEquals(listOf("a", "b", "c", "d"), mergeSortedWith(songs, AlbumTrackOrder).map { it.title })
    }
}
