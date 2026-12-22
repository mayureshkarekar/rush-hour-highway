package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.SeasonSetting
import com.rushhour.highway.domain.model.TimeSetting
import kotlin.math.floor

/** Order of the automatic cycles (GAME_SPEC §16.2): seasons follow the real year (monsoon climate). */
enum class Season { Summer, Rainy, Autumn, Winter }
enum class DayTime { Morning, Evening, Night }

/** Visual-only environment. Physics never reads this (GAME_SPEC §16). */
object EnvConfig {
    /** Automatic: the time of day changes this often (Morning → Evening → Night). */
    const val TIME_PHASE_M = 5_000f
    /** Automatic: the season changes this often (Summer → Rainy → Autumn → Winter). */
    const val SEASON_M = 10_000f
    /** Each change fades in over this distance, finishing exactly at the boundary. */
    const val BLEND_M = 500f
}

/** Current state, possibly half-way between two phases ([blend] 0 = all [from], 1 = all [to]). */
data class Phase<T>(val from: T, val to: T, val blend: Float) {
    /** Weight of [value] in the current mix, 0..1. */
    fun weight(value: T): Float =
        (if (from == value) 1 - blend else 0f) + (if (to == value) blend else 0f)
}

data class EnvState(val season: Phase<Season>, val time: Phase<DayTime>)

/** Starting time of day for Automatic, taken from the device when a run starts. */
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
        val time = when (timeSetting) {
            TimeSetting.Automatic -> cycle(DayTime.entries, startTime.ordinal, d, EnvConfig.TIME_PHASE_M)
            TimeSetting.Morning -> fixed(DayTime.Morning)
            TimeSetting.Evening -> fixed(DayTime.Evening)
            TimeSetting.Night -> fixed(DayTime.Night)
        }
        val season = when (seasonSetting) {
            SeasonSetting.Automatic -> cycle(Season.entries, startSeason.ordinal, d, EnvConfig.SEASON_M)
            SeasonSetting.Summer -> fixed(Season.Summer)
            SeasonSetting.Autumn -> fixed(Season.Autumn)
            SeasonSetting.Winter -> fixed(Season.Winter)
            SeasonSetting.Rainy -> fixed(Season.Rainy)
        }
        return EnvState(season, time)
    }

    /** Steps through [values] in order, one every [length] metres, fading into the next one at the end of each. */
    private fun <T> cycle(values: List<T>, start: Int, d: Float, length: Float): Phase<T> {
        val step = floor(d / length).toInt()
        val from = values[(start + step) % values.size]
        val blend = (d - step * length - (length - EnvConfig.BLEND_M)) / EnvConfig.BLEND_M
        return if (blend > 0f) Phase(from, values[(start + step + 1) % values.size], blend.coerceAtMost(1f)) else fixed(from)
    }

    private fun <T> fixed(v: T) = Phase(v, v, 0f)
}
