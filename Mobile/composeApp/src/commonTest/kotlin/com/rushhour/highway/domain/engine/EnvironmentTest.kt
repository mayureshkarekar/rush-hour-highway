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

    @Test fun timeBlendsThenAdvances() {
        val mid = auto.at(1350f) // half-way through the 300 m blend before 1500 m
        assertEquals(DayTime.Morning, mid.time.from); assertEquals(DayTime.Evening, mid.time.to)
        assertEquals(0.5f, mid.time.blend, 0.001f)
        assertEquals(DayTime.Evening, auto.at(1600f).time.from)
        assertEquals(DayTime.Night, auto.at(3100f).time.from)
        assertEquals(DayTime.Morning, auto.at(4600f).time.from) // wraps
    }

    @Test fun seasonFollowsRealYearAndChangesEveryThreeDays() {
        // Day = 3 phases x 1500 m = 4500 m; season = 3 days = 13500 m.
        assertEquals(Season.Summer, auto.at(13000f).season.from)
        assertEquals(Season.Rainy, auto.at(13600f).season.from)
        assertEquals(Season.Autumn, auto.at(27100f).season.from)
        assertEquals(Season.Winter, auto.at(40600f).season.from)
        assertEquals(Season.Summer, auto.at(54100f).season.from)
    }

    @Test fun seasonOnlyChangesOvernight() {
        val dawn = auto.at(13350f) // night of day 3, half-way through the dawn blend
        assertEquals(DayTime.Night, dawn.time.from); assertEquals(DayTime.Morning, dawn.time.to)
        assertEquals(Season.Summer, dawn.season.from); assertEquals(Season.Rainy, dawn.season.to)
        assertEquals(0.5f, dawn.season.blend, 0.001f)
        // The first night's dawn (day 1) is not a season boundary.
        assertEquals(0f, auto.at(4350f).season.blend)
        // Evening blends never touch the season.
        assertEquals(0f, auto.at(1350f).season.blend)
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
