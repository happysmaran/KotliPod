package com.smaran.kotlipod.audio

import android.os.SystemClock
import com.smaran.kotlipod.core.DateTime
import com.smaran.kotlipod.core.DeviceClock
import java.util.Calendar

// java.util.Calendar because java.time needs API 26.
class AndroidClock : DeviceClock {
    override fun now(): DateTime = Calendar.getInstance().run {
        DateTime(
            get(Calendar.YEAR),
            get(Calendar.MONTH) + 1,
            get(Calendar.DAY_OF_MONTH),
            get(Calendar.HOUR_OF_DAY),
            get(Calendar.MINUTE),
            get(Calendar.SECOND),
        )
    }

    override fun monotonicMs(): Long = SystemClock.elapsedRealtime()
}
