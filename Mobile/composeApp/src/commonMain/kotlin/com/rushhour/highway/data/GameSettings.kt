package com.rushhour.highway.data

import com.rushhour.highway.game.Difficulty

enum class SeasonSetting(val label: String) {
    Automatic("Auto"), Summer("Summer"), Winter("Winter"), Autumn("Autumn"), Rainy("Rainy")
}

enum class TimeSetting(val label: String) {
    Automatic("Auto"), Morning("Morning"), Evening("Evening"), Night("Night")
}

enum class DistanceUnit(val label: String) { Meters("Meters"), Kilometers("Km") }

data class GameSettings(
    val soundOn: Boolean = true,
    val vibrationOn: Boolean = true,
    val season: SeasonSetting = SeasonSetting.Automatic,
    val time: TimeSetting = TimeSetting.Automatic,
    val distanceUnit: DistanceUnit = DistanceUnit.Meters,
    val difficulty: Difficulty = Difficulty.Normal,
)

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
