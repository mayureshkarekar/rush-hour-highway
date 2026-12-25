package com.rushhour.highway.domain.usecase

import com.rushhour.highway.data.InMemoryKeyValueStore
import com.rushhour.highway.data.KeyValueGameRepository
import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.engine.Season
import com.rushhour.highway.domain.engine.DayTime
import com.rushhour.highway.domain.engine.GameEngine
import com.rushhour.highway.domain.model.SavedRun
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun someRun() = SavedRun(Season.Summer, DayTime.Morning, GameEngine(571f, 1270f).apply { stats.coins = 9 }.snapshot())

class StartRunTest {
    private val repo = KeyValueGameRepository(InMemoryKeyValueStore())
    private val startRun = StartRun(repo, Random(1))

    private val starts = List(1000) { startRun(GameSettings()) }

    @Test fun mostRunsStartOnASummerDay() {
        val share = starts.count { it.season == Season.Summer && it.time == DayTime.Morning } / 1000f
        assertTrue(share in 0.6f..0.7f, "summer day: $share")
    }

    @Test fun otherRunsStartInEveryOtherSeasonAndTime() {
        assertEquals(Season.entries.size * DayTime.entries.size, starts.map { it.season to it.time }.toSet().size)
    }

    @Test fun usesChosenDifficulty() {
        assertEquals(Difficulty.Hard, startRun(GameSettings(difficulty = Difficulty.Hard)).difficulty)
    }

    @Test fun addsOnlyCoinsThatAreNotInTheWalletYet() {
        repo.saveRun(someRun().copy(coinsBanked = 7)) // 9 collected
        startRun(GameSettings())
        assertEquals(2L, repo.coins())
    }

    @Test fun discardsThePreviousRun() {
        repo.saveRun(someRun())
        startRun(GameSettings())
        assertFalse(repo.hasSavedRun())
        assertEquals(9L, repo.coins(), "its coins are kept")
        startRun(GameSettings())
        assertEquals(9L, repo.coins(), "but only once")
    }
}

class FinishRunTest {
    private val repo = KeyValueGameRepository(InMemoryKeyValueStore())
    private val finishRun = FinishRun(repo)

    @Test fun recordsNewBestAndClearsSavedRun() {
        repo.saveRun(someRun())
        assertTrue(finishRun(Difficulty.Normal, 1234.9f))
        assertEquals(1234L, repo.bestScore(Difficulty.Normal))
        assertFalse(repo.hasSavedRun())
    }

    @Test fun lowerScoreIsNotANewBest() {
        finishRun(Difficulty.Normal, 500f)
        assertFalse(finishRun(Difficulty.Normal, 400f))
        assertEquals(500L, repo.bestScore(Difficulty.Normal))
    }
}
