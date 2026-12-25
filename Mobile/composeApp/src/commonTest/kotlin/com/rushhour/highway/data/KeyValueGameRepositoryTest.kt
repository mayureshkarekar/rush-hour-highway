package com.rushhour.highway.data

import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.model.TimeSetting
import com.rushhour.highway.domain.model.SeasonSetting
import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.engine.Coin
import com.rushhour.highway.domain.engine.DayTime
import com.rushhour.highway.domain.engine.FuelCan
import com.rushhour.highway.domain.engine.GameEngine
import com.rushhour.highway.domain.model.GameMode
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
            musicOn = false,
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

    @Test fun theHighestOfTheFormerBestsPerLevelIsKept() {
        store.putString("best.Easy", "900")
        store.putString("best.Normal", "10757")
        assertEquals(10757L, KeyValueGameRepository(store).bestScore())
        assertNull(store.getString("best.Normal"), "moved")
        store.putString("best.Hard", "50")
        assertEquals(10757L, KeyValueGameRepository(store).bestScore(), "never lowered")
    }

    @Test fun musicStaysOffForPlayersWhoHadSwitchedTheSoundOff() {
        assertTrue(KeyValueGameRepository(store).loadSettings().musicOn)
        store.putString("settings.sound", "false")
        assertFalse(KeyValueGameRepository(store).loadSettings().musicOn)
        store.putString("settings.music", "true")
        assertTrue(KeyValueGameRepository(store).loadSettings().musicOn)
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

    @Test fun walletAddsUpAndIsKept() {
        assertEquals(0L, repo.coins())
        repo.addCoins(30); repo.addCoins(12)
        assertEquals(42L, KeyValueGameRepository(store).coins())
        store.putString("wallet.coins", "abc")
        assertEquals(0L, repo.coins())
    }

    @Test fun corruptBestScoreReadsAsZero() {
        store.putString("highway_highscore", "abc")
        assertEquals(0L, repo.bestScore())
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
        // Version 5 had no modes (three parts), version 4 no banked coins, version 3 no route either.
        store.putString("run.saved", (listOf("5") + parts.drop(1).dropLast(3)).joinToString("\n"))
        assertEquals(run, repo.loadRun())
        store.putString("run.saved", (listOf("4") + parts.drop(1).dropLast(4)).joinToString("\n"))
        assertEquals(run.copy(coinsBanked = 0), repo.loadRun())
        store.putString("run.saved", (listOf("3") + parts.drop(1).dropLast(5)).joinToString("\n"))
        assertEquals(run.copy(engine = run.engine.copy(route = ZoneMap.ORDER), coinsBanked = 0), repo.loadRun())
    }

    @Test fun runsOfEveryModeAreSavedAndRestored() {
        for (mode in GameMode.entries) {
            val e = GameEngine(571f, 1270f, Random(2), mode = mode)
            repeat(60 * 12) { e.player.health = 80f; e.step(GameInput().apply { accelerate = true }, 1f, object : GameEvents {}) }
            e.tank?.let { it.cans += FuelCan(200f, 300f) }
            val run = SavedRun(Season.Winter, DayTime.Night, e.snapshot())
            repo.saveRun(run)
            assertEquals(run, repo.loadRun(), mode.name)
            store.putString("run.saved", store.getString("run.saved")!!.trim())
            assertEquals(run, repo.loadRun(), "${mode.name}, trimmed by the storage")
            assertEquals(run.engine, GameEngine.restore(run.engine).snapshot(), mode.name)
        }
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
