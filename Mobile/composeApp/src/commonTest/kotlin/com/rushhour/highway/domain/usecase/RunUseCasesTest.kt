package com.rushhour.highway.domain.usecase

import com.rushhour.highway.data.InMemoryKeyValueStore
import com.rushhour.highway.data.KeyValueGameRepository
import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameMode
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.model.RunEnd
import com.rushhour.highway.domain.model.RunResult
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

    private fun classic(meters: Float) = RunResult(GameMode.Classic, meters, 60f, RunEnd.Wrecked)

    @Test fun everyModeKeepsItsOwnBest() {
        finishRun(classic(500f))
        assertTrue(finishRun(RunResult(GameMode.TimeAttack, 300f, 60f, RunEnd.TimeUp)))
        assertEquals(500L, repo.bestScore())
        assertEquals(300L, repo.bestScore(GameMode.TimeAttack))
        assertEquals(0L, repo.bestScore(GameMode.FuelRun))
    }

    @Test fun theFastestWonRaceIsTheBest() {
        fun race(seconds: Float, end: RunEnd) = finishRun(RunResult(GameMode.RivalRace, 5000f, seconds, end))
        assertFalse(race(80f, RunEnd.Lost), "only a won race counts")
        assertEquals(0L, repo.bestScore(GameMode.RivalRace))
        assertTrue(race(100f, RunEnd.Won))
        assertFalse(race(110f, RunEnd.Won))
        assertTrue(race(95.5f, RunEnd.Won))
        assertEquals(95_500L, repo.bestScore(GameMode.RivalRace))
    }

    @Test fun recordsNewBestAndClearsSavedRun() {
        repo.saveRun(someRun())
        assertTrue(finishRun(classic(1234.9f)))
        assertEquals(1234L, repo.bestScore())
        assertFalse(repo.hasSavedRun())
    }

    @Test fun lowerScoreIsNotANewBest() {
        finishRun(classic(500f))
        assertFalse(finishRun(classic(400f)))
        assertEquals(500L, repo.bestScore())
    }
}
