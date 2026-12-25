package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/** How far a careful bot gets on each level: Easy is the longest, but not endless. */
class RunLengthTest {
    private val none = object : GameEvents {}

    @Test fun easyRunsAreLongerButNotEndless() {
        val km = Difficulty.entries.associateWith { level ->
            val runs = (1..RUNS).map { drive(level, it) }.sortedBy { it.first }
            println("RL $level km median ${runs[RUNS / 2].first} p90 ${runs[RUNS * 9 / 10].first} minutes ${runs[RUNS / 2].second}")
            runs[RUNS / 2].first
        }
        assertTrue(km.getValue(Difficulty.Easy) > km.getValue(Difficulty.Normal) * 1.2f, "$km")
        assertTrue(km.getValue(Difficulty.Easy) < 13f, "$km")
        assertTrue(km.getValue(Difficulty.Normal) > km.getValue(Difficulty.Hard), "$km")
    }

    /** Kilometers and minutes until the car is wrecked. */
    private fun drive(level: Difficulty, seed: Int): Pair<Float, Float> {
        val e = GameEngine(571f, 1270f, Random(seed), level)
        val input = GameInput()
        val bot = CarefulBot(e)
        var frame = 0
        while (!e.isGameOver && frame < 60 * 60 * 40) {
            if (frame++ % 15 == 0) bot.decide()
            bot.steer(input)
            e.step(input, 1f, none)
        }
        return e.distance / 1000 to e.stats.elapsedSeconds / 60
    }

    private companion object { const val RUNS = 40 }
}
