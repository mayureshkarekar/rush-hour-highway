package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/** The player must keep meeting every vehicle type, however far they drive or often they crash. */
class TrafficMixTest {
    private val none = object : GameEvents {}

    /** Drives for [seconds] and counts the distinct vehicles that actually came on screen, by type. */
    private fun seenTypes(
        level: Difficulty, startAt: Float, seconds: Int = 180, seed: Int = 1, eachFrame: (GameEngine, Int) -> Unit = { _, _ -> },
    ): Map<TrafficType, Int> {
        val e = GameEngine(500f, 900f, Random(seed), level)
        e.setDistance(startAt)
        val seen = mutableSetOf<TrafficCar>()
        val gas = GameInput().apply { accelerate = true }
        repeat(seconds * 60) { frame ->
            e.player.health = GC.MAX_HEALTH // keep the run going through crashes
            eachFrame(e, frame)
            e.step(gas, 1f, none)
            seen += e.traffic.filter { it.y > 0f }
        }
        return seen.groupingBy { it.type }.eachCount()
    }

    private fun assertMixed(seen: Map<TrafficType, Int>, case: String) {
        val total = seen.values.sum()
        fun share(t: TrafficType) = (seen[t] ?: 0) / total.toFloat()
        assertTrue(total >= 30, "$case: too little traffic: $seen")
        assertTrue(share(TrafficType.Truck) < 0.45f, "$case: too many trucks: $seen")
        assertTrue(share(TrafficType.Car) > 0.3f, "$case: too few cars: $seen")
        assertTrue(share(TrafficType.Weaver) > 0.08f, "$case: too few weavers: $seen")
    }

    @Test fun allTypesAppearAtEveryDistanceAndDifficulty() {
        for (level in Difficulty.entries) for (km in listOf(0, 3, 10, 50)) {
            assertMixed(seenTypes(level, km * 1000f), "$level at $km km")
        }
    }

    @Test fun allTypesAppearWhenCrashingRepeatedly() {
        for (level in Difficulty.entries) {
            // Every 2 s the car is knocked down to the lowest post-crash speed.
            val seen = seenTypes(level, 1000f, seconds = 300) { e, frame ->
                if (frame % 120 == 0) e.player.speed = GC.POST_CRASH_MIN_SPEED
            }
            assertMixed(seen, "$level with repeated crashes")
        }
    }
}
