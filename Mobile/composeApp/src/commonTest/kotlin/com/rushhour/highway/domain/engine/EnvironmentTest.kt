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

    private fun auto(season: Season, time: DayTime) = Environment(SeasonSetting.Automatic, TimeSetting.Automatic, season, time)

    @Test fun timeOfDayChangesEveryFiveKilometres() {
        assertEquals(DayTime.Morning, auto.at(4_999f).time.from)
        assertEquals(DayTime.Evening, auto.at(5_000f).time.from)
        assertEquals(DayTime.Night, auto.at(10_000f).time.from)
        assertEquals(DayTime.Morning, auto.at(15_000f).time.from) // wraps
    }

    @Test fun seasonChangesEveryTenKilometresWhateverTheStartingTime() {
        for (time in DayTime.entries) {
            val env = auto(Season.Summer, time)
            assertEquals(Season.Summer, env.at(9_999f).season.from, "started at $time")
            assertEquals(Season.Rainy, env.at(10_000f).season.from, "started at $time")
        }
    }

    @Test fun seasonsFollowTheRealYearFromAnyStart() {
        val year = listOf(Season.Summer, Season.Rainy, Season.Autumn, Season.Winter)
        for (start in year.indices) {
            val env = auto(year[start], DayTime.Morning)
            for (step in 0..4) assertEquals(year[(start + step) % 4], env.at(step * 10_000f).season.from, "start ${year[start]}, step $step")
        }
    }

    @Test fun changesBlendInJustBeforeTheBoundary() {
        val half = EnvConfig.BLEND_M / 2
        val evening = auto.at(5_000f - half)
        assertEquals(DayTime.Morning, evening.time.from); assertEquals(DayTime.Evening, evening.time.to)
        assertEquals(0.5f, evening.time.blend, 0.01f)
        assertEquals(0f, evening.season.blend, "season is steady at 5 km")

        val newSeason = auto.at(10_000f - half)
        assertEquals(Season.Summer, newSeason.season.from); assertEquals(Season.Rainy, newSeason.season.to)
        assertEquals(0.5f, newSeason.season.blend, 0.01f)
    }

    @Test fun manualSettingsAreFixed() {
        val e = Environment(SeasonSetting.Winter, TimeSetting.Night, Season.Summer, DayTime.Morning)
        val s = e.at(9999f)
        assertEquals(1f, s.season.weight(Season.Winter)); assertEquals(1f, s.time.weight(DayTime.Night))
    }

    @Test fun deviceMapping() {
        assertEquals(DayTime.Morning, timeForHour(9)); assertEquals(DayTime.Evening, timeForHour(18))
        assertEquals(DayTime.Night, timeForHour(23)); assertEquals(DayTime.Night, timeForHour(3))
    }
}
