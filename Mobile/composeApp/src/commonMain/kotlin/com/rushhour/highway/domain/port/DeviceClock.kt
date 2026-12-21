package com.rushhour.highway.domain.port

/** Provides the device date/time for Automatic starting points. */
interface DeviceClock {
    fun month(): Int // 1..12
    fun hour(): Int  // 0..23
}

object FixedClock : DeviceClock {
    override fun month() = 7
    override fun hour() = 12
}
