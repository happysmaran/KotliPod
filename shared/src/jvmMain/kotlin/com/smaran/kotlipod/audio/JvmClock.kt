package com.smaran.kotlipod.audio

import com.smaran.kotlipod.core.DateTime
import com.smaran.kotlipod.core.DeviceClock
import java.time.LocalDateTime

class JvmClock : DeviceClock {
    override fun now(): DateTime = LocalDateTime.now().run {
        DateTime(year, monthValue, dayOfMonth, hour, minute, second)
    }

    override fun monotonicMs(): Long = System.nanoTime() / 1_000_000
}
