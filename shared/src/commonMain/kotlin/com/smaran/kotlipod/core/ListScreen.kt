package com.smaran.kotlipod.core

import com.smaran.kotlipod.core.audio.PlaybackState

data class ListRow(val text: String, val hasChildren: Boolean)

data class ListScreen(
    override val title: String,
    val rows: List<ListRow>,
    val selectedIndex: Int,
    val firstVisibleIndex: Int,
    val visibleRowCount: Int,
    override val playback: PlaybackState = PlaybackState.Stopped,
) : Screen
