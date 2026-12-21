package com.rushhour.highway.data

import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.domain.model.TimeSetting
import com.rushhour.highway.domain.model.SeasonSetting
import com.rushhour.highway.domain.model.Difficulty
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pins current persistence behaviour before the clean-architecture refactor. */
class GameRepositoryTest {
    private val store = InMemoryKeyValueStore()
    private val repo = GameRepository(store)

    @Test fun emptyStoreGivesDefaultSettings() {
        assertEquals(GameSettings(), repo.loadSettings())
    }

    @Test fun settingsRoundTrip() {
        val s = GameSettings(
            soundOn = false,
            vibrationOn = false,
            season = SeasonSetting.Winter,
            time = TimeSetting.Night,
            distanceUnit = DistanceUnit.Kilometers,
            difficulty = Difficulty.Hard,
        )
        repo.saveSettings(s)
        assertEquals(s, GameRepository(store).loadSettings())
    }

    @Test fun unknownStoredValuesFallBackToDefaults() {
        store.putString("settings.season", "Monsoon")
        store.putString("settings.sound", "maybe")
        val s = repo.loadSettings()
        assertEquals(SeasonSetting.Automatic, s.season)
        assertFalse(s.soundOn, "non-'true' text reads as false")
    }

    @Test fun bestScoreStartsAtZero() {
        assertEquals(0L, repo.bestScore())
    }

    @Test fun onlyHigherScoresBecomeBest() {
        assertTrue(repo.submitScore(500))
        assertFalse(repo.submitScore(500), "equal is not a new best")
        assertFalse(repo.submitScore(300))
        assertEquals(500L, repo.bestScore())
        assertTrue(repo.submitScore(501))
        assertEquals(501L, repo.bestScore())
    }

    @Test fun corruptBestScoreReadsAsZero() {
        store.putString("highway_highscore", "abc")
        assertEquals(0L, repo.bestScore())
    }

    @Test fun savedRunLifecycle() {
        assertFalse(repo.hasSavedRun())
        assertNull(repo.loadRun())
        repo.saveRun("snapshot-1")
        assertTrue(repo.hasSavedRun())
        assertEquals("snapshot-1", repo.loadRun())
        repo.clearRun()
        assertFalse(repo.hasSavedRun())
    }
}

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
}
