package com.rushhour.highway.ui.format

import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.domain.model.GameMode
import kotlin.test.Test
import kotlin.test.assertEquals

class FormattingTest {
    @Test fun metersDropFraction() {
        assertEquals("0 m", formatDistance(0.0, DistanceUnit.Meters))
        assertEquals("1234 m", formatDistance(1234.9, DistanceUnit.Meters))
    }

    @Test fun kilometersShowTwoTruncatedDecimals() {
        assertEquals("0.00 km", formatDistance(0.0, DistanceUnit.Kilometers))
        assertEquals("0.05 km", formatDistance(50.0, DistanceUnit.Kilometers))
        assertEquals("0.99 km", formatDistance(999.0, DistanceUnit.Kilometers))
        assertEquals("1.23 km", formatDistance(1234.0, DistanceUnit.Kilometers))
        assertEquals("12.00 km", formatDistance(12000.0, DistanceUnit.Kilometers))
    }

    @Test fun runTimeFormats() {
        assertEquals("0s", formatRunTime(0.0))
        assertEquals("59s", formatRunTime(59.9))
        assertEquals("1m 0s", formatRunTime(60.0))
        assertEquals("2m 5s", formatRunTime(125.0))
        assertEquals("0s", formatRunTime(-5.0))
    }

    @Test fun bestIsATimeOnlyWhereTheFastestWins() {
        assertEquals("1m 38.4s", formatBest(98_460, GameMode.RivalRace, DistanceUnit.Meters))
        assertEquals("59.9s", formatRaceTime(59_999))
        assertEquals("1m 0.0s", formatRaceTime(60_000))
        assertEquals("500 m", formatBest(500, GameMode.FuelRun, DistanceUnit.Meters))
        assertEquals("-", formatBest(0, GameMode.RivalRace, DistanceUnit.Meters))
    }
}
