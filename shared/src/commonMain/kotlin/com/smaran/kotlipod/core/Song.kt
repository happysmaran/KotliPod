package com.smaran.kotlipod.core

data class Song(
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val durationSeconds: Int,
    val path: String,
    // 0 when the file does not say.
    val trackNumber: Int = 0,
    val discNumber: Int = 0,
)
