package com.smaran.kotlipod.core

// Songs stay in the order the playlist file lists them.
data class Playlist(val name: String, val songs: List<Song>)
