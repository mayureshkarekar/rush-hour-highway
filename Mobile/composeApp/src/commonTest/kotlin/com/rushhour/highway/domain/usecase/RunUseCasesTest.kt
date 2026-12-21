package com.rushhour.highway.domain.usecase

import com.rushhour.highway.data.InMemoryKeyValueStore
import com.rushhour.highway.data.KeyValueGameRepository
import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.port.DeviceClock
import com.rushhour.highway.domain.engine.seasonForMonth
import com.rushhour.highway.domain.engine.timeForHour
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private object NightInJanuary : DeviceClock {
    override fun month() = 1
    override fun hour() = 22
}

class StartRunTest {
    private val repo = KeyValueGameRepository(InMemoryKeyValueStore())
    private val startRun = StartRun(repo, NightInJanuary)

    @Test fun takesStartingSeasonAndTimeFromTheClock() {
        val setup = startRun(GameSettings())
        assertEquals(seasonForMonth(1), setup.season)
        assertEquals(timeForHour(22), setup.time)
    }

    @Test fun usesChosenDifficulty() {
        assertEquals(Difficulty.Hard, startRun(GameSettings(difficulty = Difficulty.Hard)).difficulty)
    }

    @Test fun marksARunAsInProgress() {
        startRun(GameSettings())
        assertTrue(repo.hasSavedRun())
    }
}

class FinishRunTest {
    private val repo = KeyValueGameRepository(InMemoryKeyValueStore())
    private val finishRun = FinishRun(repo)

    @Test fun recordsNewBestAndClearsSavedRun() {
        repo.saveRun("in-progress")
        assertTrue(finishRun(1234.9f))
        assertEquals(1234L, repo.bestScore())
        assertFalse(repo.hasSavedRun())
    }

    @Test fun lowerScoreIsNotANewBest() {
        finishRun(500f)
        assertFalse(finishRun(400f))
        assertEquals(500L, repo.bestScore())
    }
}
