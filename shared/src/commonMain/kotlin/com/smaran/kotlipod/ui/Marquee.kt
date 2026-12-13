package com.smaran.kotlipod.ui

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import com.smaran.kotlipod.core.ListScreen
import com.smaran.kotlipod.core.NowPlayingScreen
import com.smaran.kotlipod.core.Screen

internal const val ROW_TEXT_WIDTH = PodLayout.SCREEN_WIDTH - 28f
internal const val TITLE_TEXT_WIDTH = PodLayout.SCREEN_WIDTH - 56f
internal const val PLAYING_TEXT_WIDTH = PodLayout.SCREEN_WIDTH - 16f

private const val MARQUEE_UNITS_PER_SECOND = 28f
private const val MARQUEE_PAUSE_MS = 1_200L

// How far shift text that is overflow units too wide.
internal fun marqueeOffset(overflow: Float, timeMs: Long): Float {
    val travelMs = (overflow / MARQUEE_UNITS_PER_SECOND * 1000).toLong()
    val t = timeMs % (2 * MARQUEE_PAUSE_MS + travelMs)
    return when {
        t < MARQUEE_PAUSE_MS -> 0f
        t < MARQUEE_PAUSE_MS + travelMs -> (t - MARQUEE_PAUSE_MS) / 1000f * MARQUEE_UNITS_PER_SECOND
        else -> overflow
    }
}

internal fun marqueeKey(screen: Screen): Any = when (screen) {
    is ListScreen -> screen.title to screen.selectedIndex
    is NowPlayingScreen -> Triple(screen.title, screen.songTitle, screen.artist)
    else -> screen.title
}

internal fun Density.hasOverlongText(screen: Screen, measurer: TextMeasurer): Boolean {
    fun tooWide(text: String, size: Float, bold: Boolean, maxWidth: Float): Boolean {
        val style = TextStyle(fontSize = size.toSp(), fontWeight = if (bold) FontWeight.Bold else null)
        return measurer.measure(text, style, softWrap = false, maxLines = 1).size.width > maxWidth
    }
    if (tooWide(screen.title, 12f, true, TITLE_TEXT_WIDTH)) return true
    return when (screen) {
        is ListScreen -> screen.rows.getOrNull(screen.selectedIndex)?.let { tooWide(it.text, 12f, false, ROW_TEXT_WIDTH) } == true
        is NowPlayingScreen -> tooWide(screen.songTitle, 11f, true, PLAYING_TEXT_WIDTH) ||
            tooWide(screen.artist, 11f, false, PLAYING_TEXT_WIDTH) ||
            tooWide(screen.album, 11f, false, PLAYING_TEXT_WIDTH)
        else -> false
    }
}
