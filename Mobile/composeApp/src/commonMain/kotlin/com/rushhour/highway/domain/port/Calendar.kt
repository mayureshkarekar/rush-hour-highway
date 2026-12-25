package com.rushhour.highway.domain.port

/** The player's date, for the daily challenge. */
fun interface Calendar {
    /** Days since 1 January 1970 in the phone's time zone. */
    fun today(): Long
}
