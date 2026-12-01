package com.smaran.kotlipod.core

fun isLeapYear(year: Int): Boolean = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)

fun daysInMonth(year: Int, month: Int): Int = when (month) {
    2 -> if (isLeapYear(year)) 29 else 28
    4, 6, 9, 11 -> 30
    else -> 31
}

private val MONTH_OFFSETS = intArrayOf(0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4)

// Sakamoto's method, 0 = Sunday. Gregorian dates with year >= 1.
fun dayOfWeek(year: Int, month: Int, day: Int): Int {
    // January and February count with the previous year, which puts the leap day last.
    val y = if (month < 3) year - 1 else year
    return (y + y / 4 - y / 100 + y / 400 + MONTH_OFFSETS[month - 1] + day) % 7
}
