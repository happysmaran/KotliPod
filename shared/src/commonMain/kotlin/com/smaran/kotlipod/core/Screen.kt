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
    val scrubbing: Boolean,
    override val playback: PlaybackState,
) : Screen {
    override val title: String get() = "Now Playing"
}

data class ClockScreen(val time: DateTime, override val playback: PlaybackState) : Screen {
    override val title: String get() = "Clock"
}

data class StopwatchScreen(
    val elapsedMs: Long,
    val running: Boolean,
    val buttons: List<String>,
    val selectedButton: Int,
    override val playback: PlaybackState,
) : Screen {
    override val title: String get() = "Stopwatch"
}

data class CalendarScreen(
    override val title: String,
    // 0 = Sunday.
    val firstWeekday: Int,
    val dayCount: Int,
    val selectedDay: Int,
    // null when another month is shown.
    val today: Int?,
    override val playback: PlaybackState,
) : Screen

data class NoteScreen(
    override val title: String,
    val lines: List<String>,
    // The whole text, to seed the text field while editing.
    val text: String,
    val editing: Boolean,
    override val playback: PlaybackState,
) : Screen

data class BrickScreen(
    val bricks: List<List<Boolean>>,
    val paddleX: Float,
    val ballX: Float,
    val ballY: Float,
    val score: Int,
    val lives: Int,
    val state: BrickState,
    override val playback: PlaybackState,
) : Screen {
    override val title: String get() = "Brick"
}

// One page of thumbnails; null is a photo that is still loading or cannot be read.
data class PhotoGridScreen(
    val thumbnails: List<PixelImage?>,
    val selected: Int,
    val position: Int,
    val count: Int,
    override val playback: PlaybackState,
) : Screen {
    override val title: String get() = "Photos"
}

data class PhotoScreen(
    override val title: String,
    val image: PixelImage?,
    override val playback: PlaybackState,
) : Screen


data class ContrastScreen(val value: Float, override val playback: PlaybackState) : Screen {
    override val title: String get() = "Contrast"
}

data class LockScreen(
    val prompt: String,
    val enteredCount: Int,
    val codeLength: Int,
    val digit: Int,
    override val playback: PlaybackState,
) : Screen {
    override val title: String get() = "Screen Lock"
}
