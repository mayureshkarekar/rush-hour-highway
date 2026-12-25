package com.rushhour.highway.data

import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.model.TimeSetting
import com.rushhour.highway.domain.model.SeasonSetting
import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.engine.Coin
import com.rushhour.highway.domain.engine.DayTime
import com.rushhour.highway.domain.engine.GameEngine
import com.rushhour.highway.domain.engine.GameEvents
import com.rushhour.highway.domain.engine.GameInput
import com.rushhour.highway.domain.engine.HealthPack
import com.rushhour.highway.domain.engine.Season
import com.rushhour.highway.domain.engine.Zone
import com.rushhour.highway.domain.engine.ZoneMap
import com.rushhour.highway.domain.model.SavedRun
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pins current persistence behaviour before the clean-architecture refactor. */
class KeyValueGameRepositoryTest {
    private val store = InMemoryKeyValueStore()
    private val repo = KeyValueGameRepository(store)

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
            reduceFlashing = true,
        )
        repo.saveSettings(s)
        assertEquals(s, KeyValueGameRepository(store).loadSettings())
    }

    @Test fun unknownStoredValuesFallBackToDefaults() {
        store.putString("settings.season", "Monsoon")
        store.putString("settings.sound", "maybe")
        val s = repo.loadSettings()
        assertEquals(SeasonSetting.Automatic, s.season)
        assertFalse(s.soundOn, "non-'true' text reads as false")
    }

    @Test fun eachLevelHasItsOwnBest() {
        assertTrue(repo.submitScore(Difficulty.Easy, 900))
        assertTrue(repo.submitScore(Difficulty.Hard, 200))
        assertEquals(listOf(900L, 0L, 200L), Difficulty.entries.map { repo.bestScore(it) })
    }

    @Test fun theOldSharedBestGoesToTheChosenLevel() {
        repo.saveSettings(GameSettings(difficulty = Difficulty.Hard))
        store.putString("highway_highscore", "10750")
        val updated = KeyValueGameRepository(store)
        assertEquals(listOf(0L, 0L, 10750L), Difficulty.entries.map { updated.bestScore(it) })
        updated.saveSettings(GameSettings(difficulty = Difficulty.Easy))
        assertEquals(0L, KeyValueGameRepository(store).bestScore(Difficulty.Easy), "moved once")
    }

    @Test fun bestScoreStartsAtZero() {
        assertEquals(0L, repo.bestScore(Difficulty.Normal))
    }

    @Test fun onlyHigherScoresBecomeBest() {
        assertTrue(repo.submitScore(Difficulty.Normal, 500))
        assertFalse(repo.submitScore(Difficulty.Normal, 500), "equal is not a new best")
        assertFalse(repo.submitScore(Difficulty.Normal, 300))
        assertEquals(500L, repo.bestScore(Difficulty.Normal))
        assertTrue(repo.submitScore(Difficulty.Normal, 501))
        assertEquals(501L, repo.bestScore(Difficulty.Normal))
    }

    @Test fun walletAddsUpAndIsKept() {
        assertEquals(0L, repo.coins())
        repo.addCoins(30); repo.addCoins(12)
        assertEquals(42L, KeyValueGameRepository(store).coins())
        store.putString("wallet.coins", "abc")
        assertEquals(0L, repo.coins())
    }

    @Test fun corruptBestScoreReadsAsZero() {
        store.putString("highway_highscore", "abc")
        assertEquals(0L, repo.bestScore(Difficulty.Normal))
    }

    private fun savedRun(): SavedRun {
        val e = GameEngine(571f, 1270f, Random(2), Difficulty.Easy, listOf(Zone.Desert) + ZoneMap.ORDER)
        repeat(60 * 20) { e.player.health = 80f; e.step(GameInput().apply { accelerate = true }, 1f, object : GameEvents {}) }
        e.packs += HealthPack(200f, 300f)
        e.coins += Coin(200f, 350f)
        return SavedRun(Season.Winter, DayTime.Night, e.snapshot(), coinsBanked = 3)
    }

    @Test fun unreadableSavedRunsAreIgnored() {
        repo.saveRun(savedRun())
        val good = store.getString("run.saved")!!
        val bad = listOf("in-progress", "", "1", good.dropLast(good.length / 2), good.replace("Winter", "Monsoon"), "99" + good.dropWhile { it != '\n' })
        for (text in bad) {
            store.putString("run.saved", text)
            assertNull(repo.loadRun(), text.take(20))
            assertFalse(repo.hasSavedRun())
        }
    }

    @Test fun olderSavedRunsStillLoad() {
        val run = savedRun()
        repo.saveRun(run)
        val parts = store.getString("run.saved")!!.split("\n")
        // Version 4 had no banked coins, version 3 no route either.
        store.putString("run.saved", (listOf("4") + parts.drop(1).dropLast(1)).joinToString("\n"))
        assertEquals(run.copy(coinsBanked = 0), repo.loadRun())
        store.putString("run.saved", (listOf("3") + parts.drop(1).dropLast(2)).joinToString("\n"))
        assertEquals(run.copy(engine = run.engine.copy(route = ZoneMap.ORDER), coinsBanked = 0), repo.loadRun())
    }

    @Test fun savedRunLifecycle() {
        assertFalse(repo.hasSavedRun())
        assertNull(repo.loadRun())
        val run = savedRun()
        repo.saveRun(run)
        assertTrue(repo.hasSavedRun())
        assertEquals(run, KeyValueGameRepository(store).loadRun())
        repo.clearRun()
        assertFalse(repo.hasSavedRun())
    }
}
