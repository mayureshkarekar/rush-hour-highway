package com.rushhour.highway.ui.format

import com.rushhour.highway.domain.model.DistanceUnit

/** Formats an internal distance (always meters) for display. See GAME_SPEC §16.4. */
fun formatDistance(meters: Double, unit: DistanceUnit): String = when (unit) {
    DistanceUnit.Meters -> "${meters.toLong()} m"
    DistanceUnit.Kilometers -> {
        val hundredths = (meters / 10).toLong()
        "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')} km"
    }
}

/** Formats elapsed seconds as "Xs" or "Mm Ss". */
fun formatRunTime(seconds: Double): String {
    val total = seconds.toLong().coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return if (m > 0) "${m}m ${s}s" else "${s}s"
}
