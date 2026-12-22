package com.rushhour.highway.domain.port

/** Provides the device time for the Automatic starting time of day. */
interface DeviceClock {
    fun hour(): Int  // 0..23
}

object FixedClock : DeviceClock {
    override fun hour() = 12
}
