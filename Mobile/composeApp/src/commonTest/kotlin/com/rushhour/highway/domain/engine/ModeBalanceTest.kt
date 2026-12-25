package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameMode
import com.rushhour.highway.domain.model.RunEnd
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/** What a careful bot achieves in each mode. It uses nitro only in the race. */
class ModeBalanceTest {
    private class Run(val end: RunEnd?, val km: Float, val seconds: Float)

    private fun runs(mode: GameMode, level: Difficulty) = (1..RUNS).map { seed ->
        val e = GameEngine(571f, 1270f, Random(seed), level, mode = mode)
        val input = GameInput(); val bot = CarefulBot(e, usesNitro = mode == GameMode.RivalRace)
        var frame = 0
        while (!e.isGameOver && frame < 60 * 60 * 20) {
            if (frame++ % 15 == 0) bot.decide()
            bot.steer(input)
            e.step(input, 1f, object : GameEvents {})
        }
        Run(e.end, e.distance / 1000, e.stats.elapsedSeconds)
    }

    private fun report(mode: GameMode) = Difficulty.entries.associateWith { level ->
        runs(mode, level).also { r ->
            println("MB $mode $level ${r.groupingBy { it.end }.eachCount()} km ${r.map { it.km }.sorted()[RUNS / 2]} s ${r.map { it.seconds }.sorted().let { listOf(it[RUNS / 10], it[RUNS / 2], it[RUNS * 9 / 10]) }}")
        }
    }

    @Test fun timeAttackIsShortAndMostlyEndsByTheClock() {
        for ((level, r) in report(GameMode.TimeAttack)) {
            assertTrue(r.map { it.seconds }.sorted()[RUNS / 2] in 60f..210f, "$level")
            assertTrue(r.count { it.end == RunEnd.TimeUp } > RUNS / 3, "$level")
        }
    }

    @Test fun fuelRunsOutSoonerOrLater() {
        for ((level, r) in report(GameMode.FuelRun)) {
            assertTrue(r.map { it.seconds }.sorted()[RUNS / 2] in 50f..300f, "$level")
            assertTrue(r.count { it.end == RunEnd.OutOfFuel } > RUNS / 4, "$level")
        }
    }

    @Test fun theRivalCanBeBeatenButNotAlways() {
        for ((level, r) in report(GameMode.RivalRace)) {
            assertTrue(r.count { it.end == RunEnd.Won } in RUNS / 5..RUNS * 4 / 5, "$level")
        }
    }

    private companion object { const val RUNS = 40 }
}
