package com.smaran.kotlipod.core

import com.smaran.kotlipod.core.audio.PlaybackState

sealed interface Screen {
    val title: String
    val playback: PlaybackState
}

// Album art is deliberately omitted.
data class NowPlayingScreen(
    val songTitle: String,
    val artist: String,
    val album: String,
    val trackNumber: Int,
    val trackCount: Int,
    val positionMs: Long,
    val durationMs: Long,
    val shuffle: ShuffleMode,
    val repeat: RepeatMode,
    override val playback: PlaybackState,
) : Screen {
    override val title: String get() = "Now Playing"
}
