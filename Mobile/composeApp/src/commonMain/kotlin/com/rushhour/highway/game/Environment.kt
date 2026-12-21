package com.rushhour.highway.game

import com.rushhour.highway.domain.model.SeasonSetting
import com.rushhour.highway.domain.model.TimeSetting
import kotlin.math.floor

/** Order of the automatic cycles (GAME_SPEC §16.2): seasons follow the real year (monsoon climate). */
enum class Season { Summer, Rainy, Autumn, Winter }
enum class DayTime { Morning, Evening, Night }

/** Visual-only environment. Physics never reads this (GAME_SPEC §16). */
object EnvConfig {
    /** Each time-of-day phase lasts this long; a full day (Morning→Evening→Night) is 3x. */
    const val TIME_PHASE_M = 1500f
    const val TIME_BLEND_M = 300f
    /** A season lasts this many full in-game days and only changes overnight (Night → Morning). */
    const val DAYS_PER_SEASON = 3
}

/** Current state, possibly half-way between two phases ([blend] 0 = all [from], 1 = all [to]). */
data class Phase<T>(val from: T, val to: T, val blend: Float) {
    /** Weight of [value] in the current mix, 0..1. */
    fun weight(value: T): Float =
        (if (from == value) 1 - blend else 0f) + (if (to == value) blend else 0f)
}

data class EnvState(val season: Phase<Season>, val time: Phase<DayTime>)

/** Starting point for Automatic, taken from the device when a run starts. */
fun seasonForMonth(month: Int): Season = when (month) { // 1..12
    3, 4, 5 -> Season.Summer
    6, 7, 8, 9 -> Season.Rainy
    10, 11 -> Season.Autumn
    else -> Season.Winter
}

fun timeForHour(hour: Int): DayTime = when (hour) {
    in 5..16 -> DayTime.Morning
    in 17..19 -> DayTime.Evening
    else -> DayTime.Night
}

class Environment(
    private val seasonSetting: SeasonSetting,
    private val timeSetting: TimeSetting,
    private val startSeason: Season,
    private val startTime: DayTime,
) {
    fun at(distanceMeters: Float): EnvState {
        val d = distanceMeters.coerceAtLeast(0f)
        val phaseStep = floor(d / EnvConfig.TIME_PHASE_M).toInt()
        val into = d - phaseStep * EnvConfig.TIME_PHASE_M
        val blendStart = EnvConfig.TIME_PHASE_M - EnvConfig.TIME_BLEND_M
        val timeBlend = if (into > blendStart) ((into - blendStart) / EnvConfig.TIME_BLEND_M).coerceIn(0f, 1f) else 0f

        // Absolute phase index counted from the start time; every 3 phases is one day.
        val k = startTime.ordinal + phaseStep
        val timeFrom = DayTime.entries[k % 3]
        val timeTo = DayTime.entries[(k + 1) % 3]
        val day = k / 3 // days completed since the start day's morning

        val time = when (timeSetting) {
            TimeSetting.Automatic -> Phase(timeFrom, timeTo, timeBlend)
            TimeSetting.Morning -> fixed(DayTime.Morning)
            TimeSetting.Evening -> fixed(DayTime.Evening)
            TimeSetting.Night -> fixed(DayTime.Night)
        }

        val season = when (seasonSetting) {
            SeasonSetting.Automatic -> {
                val seasonStep = day / EnvConfig.DAYS_PER_SEASON
                val from = Season.entries[(startSeason.ordinal + seasonStep) % 4]
                // The season turns over during the dawn blend (Night → Morning) on a season-boundary day.
                val nextDay = day + 1
                val changesAtDawn = timeFrom == DayTime.Night && nextDay % EnvConfig.DAYS_PER_SEASON == 0
                if (changesAtDawn && timeBlend > 0f) {
                    Phase(from, Season.entries[(startSeason.ordinal + seasonStep + 1) % 4], timeBlend)
                } else {
                    fixed(from)
                }
            }
            SeasonSetting.Summer -> fixed(Season.Summer)
            SeasonSetting.Autumn -> fixed(Season.Autumn)
            SeasonSetting.Winter -> fixed(Season.Winter)
            SeasonSetting.Rainy -> fixed(Season.Rainy)
        }
        return EnvState(season, time)
    }

    private fun <T> fixed(v: T) = Phase(v, v, 0f)
}

/** Provides the device date/time for Automatic starting points. */
interface DeviceClock {
    fun month(): Int // 1..12
    fun hour(): Int  // 0..23
}

object FixedClock : DeviceClock {
    override fun month() = 7
    override fun hour() = 12
}
