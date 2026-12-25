package com.rushhour.highway.ui.format

import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.domain.model.GameMode

/** Formats an internal distance (always meters) for display. See GAME_SPEC §16.4. */
fun formatDistance(meters: Double, unit: DistanceUnit): String = when (unit) {
    DistanceUnit.Meters -> "${meters.toLong()} m"
    DistanceUnit.Kilometers -> {
        val hundredths = (meters / 10).toLong()
        "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')} km"
    }
}

/** Race time with tenths: "1m 38.4s". */
fun formatRaceTime(millis: Long): String {
    val tenths = millis / 100
    val rest = "${tenths % 600 / 10}.${tenths % 10}s"
    return if (tenths >= 600) "${tenths / 600}m $rest" else rest
}

/** The best of [mode] in its own unit, or a dash when there is none. */
fun formatBest(best: Long, mode: GameMode, unit: DistanceUnit): String = when {
    best == 0L -> "-"
    mode.fastestWins -> formatRaceTime(best)
    else -> formatDistance(best.toDouble(), unit)
}

/** Formats elapsed seconds as "Xs" or "Mm Ss". */
fun formatRunTime(seconds: Double): String {
    val total = seconds.toLong().coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return if (m > 0) "${m}m ${s}s" else "${s}s"
}
