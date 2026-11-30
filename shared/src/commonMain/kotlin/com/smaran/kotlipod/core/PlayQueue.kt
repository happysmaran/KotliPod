package com.smaran.kotlipod.core

import kotlin.random.Random

enum class ShuffleMode { Off, Songs, Albums }

enum class RepeatMode { Off, One, All }

class PlayQueue(private val random: Random = Random.Default) {
    var shuffle = ShuffleMode.Off
        private set
    var repeat = RepeatMode.Off
        private set

    private var songs: List<Song> = emptyList()

    private var order: List<Int> = emptyList()
    private var position = 0

    val current: Song? get() = order.getOrNull(position)?.let { songs[it] }
    val trackNumber: Int get() = position + 1
    val trackCount: Int get() = order.size

    // Throws IllegalArgumentException if index is outside list.
    fun start(list: List<Song>, index: Int, mode: ShuffleMode = shuffle) {
        require(index in list.indices) { "No song at $index" }
        songs = list
        arrange(index, mode)
    }

    fun clear() {
        songs = emptyList()
        order = emptyList()
        position = 0
    }

    fun next(): Boolean {
        if (position < order.lastIndex) {
            position++
        } else if (repeat == RepeatMode.All && order.isNotEmpty()) {
            position = 0
        } else {
            return false
        }
        return true
    }

    fun previous(): Boolean {
        if (position > 0) {
            position--
        } else if (repeat == RepeatMode.All && order.isNotEmpty()) {
            position = order.lastIndex
        } else {
            return false
        }
        return true
    }

    fun cycleShuffle() {
        shuffle = ShuffleMode.entries[(shuffle.ordinal + 1) % ShuffleMode.entries.size]
        order.getOrNull(position)?.let { arrange(it, shuffle) }
    }

    fun cycleRepeat() {
        repeat = RepeatMode.entries[(repeat.ordinal + 1) % RepeatMode.entries.size]
    }

    private fun arrange(currentIndex: Int, mode: ShuffleMode) {
        val all = songs.indices.toList()
        order = when (mode) {
            ShuffleMode.Off -> all
            ShuffleMode.Songs -> listOf(currentIndex) + fisherYatesShuffled(all - currentIndex, random)
            ShuffleMode.Albums -> {
                val albums = all.groupBy { songs[it].artist to songs[it].album }
                val currentAlbum = songs[currentIndex].artist to songs[currentIndex].album
                val others = fisherYatesShuffled((albums - currentAlbum).values.toList(), random)
                albums.getValue(currentAlbum) + others.flatten()
            }
        }
        position = order.indexOf(currentIndex)
    }
}
