package com.rushhour.highway.domain.model

enum class SeasonSetting(val label: String) {
    Automatic("Auto"), Summer("Summer"), Winter("Winter"), Autumn("Autumn"), Rainy("Rainy")
}

enum class TimeSetting(val label: String) {
    Automatic("Auto"), Morning("Morning"), Evening("Evening"), Night("Night")
}

enum class DistanceUnit(val label: String) { Meters("Meters"), Kilometers("Km") }

data class GameSettings(
    val soundOn: Boolean = true,
    val musicOn: Boolean = true,
    val vibrationOn: Boolean = true,
    val season: SeasonSetting = SeasonSetting.Automatic,
    val time: TimeSetting = TimeSetting.Automatic,
    val distanceUnit: DistanceUnit = DistanceUnit.Meters,
    val difficulty: Difficulty = Difficulty.Normal,
    /** For light-sensitive players: no red flash on crashes, and the car fades instead of blinking. */
    val reduceFlashing: Boolean = false,
)
