package com.smaran.kotlipod.core

// month and day count from 1; hour is 0..23.
data class DateTime(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int, val second: Int)

interface DeviceClock {
    // Local time, for display.
    fun now(): DateTime

    // Unaffected by changes to the wall clock, for measuring intervals.
    fun monotonicMs(): Long

    companion object {
        val Unavailable: DeviceClock = object : DeviceClock {
            override fun now() = DateTime(2000, 1, 1, 0, 0, 0)
            override fun monotonicMs() = 0L
        }
    }
}
