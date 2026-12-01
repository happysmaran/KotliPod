package com.smaran.kotlipod.audio

import com.smaran.kotlipod.core.DateTime
import com.smaran.kotlipod.core.DeviceClock
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMinute
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitSecond
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSProcessInfo

class IosClock : DeviceClock {
    override fun now(): DateTime {
        val units = NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay or
            NSCalendarUnitHour or NSCalendarUnitMinute or NSCalendarUnitSecond
        val parts = NSCalendar.currentCalendar.components(units, NSDate())
        return DateTime(
            parts.year.toInt(),
            parts.month.toInt(),
            parts.day.toInt(),
            parts.hour.toInt(),
            parts.minute.toInt(),
            parts.second.toInt(),
        )
    }

    override fun monotonicMs(): Long = (NSProcessInfo.processInfo.systemUptime * 1000).toLong()
}
