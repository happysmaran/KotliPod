package com.smaran.kotlipod.core

enum class Backlight(val label: String, val timeoutMs: Long?) {
    Off("Off", 0L),
    Seconds2("2 Secs", 2_000L),
    Seconds5("5 Secs", 5_000L),
    Seconds10("10 Secs", 10_000L),
    Seconds20("20 Secs", 20_000L),
    Always("Always On", null),
}

data class Display(val backlit: Boolean, val contrast: Float, val timed: Boolean) {
    companion object {
        val Default = Display(backlit = true, contrast = 0.5f, timed = false)
    }
}
