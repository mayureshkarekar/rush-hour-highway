package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.SeasonSetting
import com.rushhour.highway.domain.model.TimeSetting
import kotlin.test.Test
import kotlin.test.assertEquals

class EnvironmentTest {
    private val auto = Environment(SeasonSetting.Automatic, TimeSetting.Automatic, Season.Summer, DayTime.Morning)

    @Test fun startsFromDeviceValues() {
        val s = auto.at(0f)
        assertEquals(Season.Summer, s.season.from); assertEquals(0f, s.season.blend)
        assertEquals(DayTime.Morning, s.time.from); assertEquals(0f, s.time.blend)
    }

    private val phase = EnvConfig.TIME_PHASE_M
    private val day = phase * 3
    private val season = day * EnvConfig.DAYS_PER_SEASON
    private val halfBlend = EnvConfig.TIME_BLEND_M / 2

    @Test fun timeBlendsThenAdvances() {
        val mid = auto.at(phase - halfBlend)
        assertEquals(DayTime.Morning, mid.time.from); assertEquals(DayTime.Evening, mid.time.to)
        assertEquals(0.5f, mid.time.blend, 0.001f)
        assertEquals(DayTime.Evening, auto.at(phase + 1).time.from)
        assertEquals(DayTime.Night, auto.at(phase * 2 + 1).time.from)
        assertEquals(DayTime.Morning, auto.at(day + 1).time.from) // wraps
    }

    @Test fun seasonsFollowTheRealYearInOrder() {
        assertEquals(Season.Summer, auto.at(season - EnvConfig.TIME_BLEND_M - 1).season.from)
        assertEquals(Season.Rainy, auto.at(season + 1).season.from)
        assertEquals(Season.Autumn, auto.at(season * 2 + 1).season.from)
        assertEquals(Season.Winter, auto.at(season * 3 + 1).season.from)
        assertEquals(Season.Summer, auto.at(season * 4 + 1).season.from)
    }

    @Test fun seasonOnlyChangesOvernight() {
        val dawn = auto.at(season - halfBlend) // last night of the season, half-way through the dawn blend
        assertEquals(DayTime.Night, dawn.time.from); assertEquals(DayTime.Morning, dawn.time.to)
        assertEquals(Season.Summer, dawn.season.from); assertEquals(Season.Rainy, dawn.season.to)
        assertEquals(0.5f, dawn.season.blend, 0.001f)
        // Evening blends never touch the season.
        assertEquals(0f, auto.at(phase - halfBlend).season.blend)
    }

    @Test fun automaticLeavesTheStartingSeasonEarlyInARun() {
        // A December run must not be snow all the way, whatever the time of day it starts at.
        for (time in DayTime.entries) {
            val december = Environment(SeasonSetting.Automatic, TimeSetting.Automatic, seasonForMonth(12), time)
            assertEquals(Season.Winter, december.at(0f).season.from)
            assertEquals(0f, december.at(2000f).season.weight(Season.Winter), "still snowing at 2 km, started at $time")
        }
    }

    @Test fun automaticShowsEverySeasonWithinTenKilometres() {
        for (start in Season.entries) {
            val env = Environment(SeasonSetting.Automatic, TimeSetting.Automatic, start, DayTime.Morning)
            val seen = (0..10_000 step 50).map { env.at(it.toFloat()).season.from }.toSet()
            assertEquals(Season.entries.toSet(), seen, "started in $start")
        }
    }

    @Test fun manualSettingsAreFixed() {
        val e = Environment(SeasonSetting.Winter, TimeSetting.Night, Season.Summer, DayTime.Morning)
        val s = e.at(9999f)
        assertEquals(1f, s.season.weight(Season.Winter)); assertEquals(1f, s.time.weight(DayTime.Night))
    }

    @Test fun deviceMapping() {
        assertEquals(Season.Winter, seasonForMonth(1)); assertEquals(Season.Summer, seasonForMonth(4))
        assertEquals(Season.Rainy, seasonForMonth(7)); assertEquals(Season.Autumn, seasonForMonth(10))
        assertEquals(DayTime.Morning, timeForHour(9)); assertEquals(DayTime.Evening, timeForHour(18))
        assertEquals(DayTime.Night, timeForHour(23)); assertEquals(DayTime.Night, timeForHour(3))
    }
}
