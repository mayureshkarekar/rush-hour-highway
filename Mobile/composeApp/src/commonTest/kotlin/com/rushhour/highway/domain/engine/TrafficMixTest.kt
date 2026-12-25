package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.math.abs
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
        assertTrue(share(TrafficType.Truck) + share(TrafficType.Bus) < 0.45f, "$case: too many trucks: $seen")
        assertTrue(share(TrafficType.Car) > 0.3f, "$case: too few cars: $seen")
        assertTrue(share(TrafficType.Weaver) > 0.08f, "$case: too few weavers: $seen")
        for (type in TrafficType.entries) assertTrue(share(type) > 0f, "$case: no $type: $seen")
    }

    @Test fun allTypesAppearAtEveryDistanceAndDifficulty() {
        for (level in Difficulty.entries) for (km in listOf(0, 3, 10, 50)) {
            assertMixed(seenTypes(level, km * 1000f), "$level at $km km")
        }
    }

    @Test fun allTypesAppearWhenCrashingRepeatedly() {
        for (level in Difficulty.entries) {
            // Every 2 s the car is knocked down to the lowest post-crash speed.
            // Few vehicles pass at that speed, so several runs are counted together.
            val runs = (1..4).map { seed ->
                seenTypes(level, 1000f, seconds = 300, seed = seed) { e, frame ->
                    if (frame % 120 == 0) e.player.speed = GC.POST_CRASH_MIN_SPEED
                }
            }
            val seen = TrafficType.entries.associateWith { type -> runs.sumOf { it[type] ?: 0 } }
            assertMixed(seen, "$level with repeated crashes")
        }
    }

    /** Runs the game and calls [onSpawn] with each new vehicle and the traffic already on the road. */
    private fun watchSpawns(level: Difficulty, startAt: Float, crashing: Boolean, onSpawn: (TrafficCar, List<TrafficCar>) -> Unit) {
        val e = GameEngine(500f, 900f, Random(7), level)
        e.setDistance(startAt)
        val gas = GameInput().apply { accelerate = true }
        var before = emptyList<TrafficCar>()
        repeat(180 * 60) { frame ->
            e.player.health = GC.MAX_HEALTH
            if (crashing && frame % 120 == 0) e.player.speed = GC.POST_CRASH_MIN_SPEED
            e.step(gas, 1f, none)
            e.traffic.filter { it !in before }.forEach { new -> onSpawn(new, e.traffic.filter { it !== new }) }
            before = e.traffic.toList()
        }
    }

    private fun forEachCase(check: (Difficulty, Float, Boolean) -> Unit) {
        for (level in Difficulty.entries) for (km in listOf(0, 10)) for (crashing in listOf(false, true)) check(level, km * 1000f, crashing)
    }

    @Test fun otherVehiclesSpawnBetweenTrucks() = forEachCase { level, startAt, crashing ->
        var sinceTruck = GC.TRUCK_MIN_VEHICLES_BETWEEN
        watchSpawns(level, startAt, crashing) { new, _ ->
            if (new.type.heavy) {
                assertTrue(sinceTruck >= GC.TRUCK_MIN_VEHICLES_BETWEEN, "$level at $startAt m: only $sinceTruck vehicles between trucks")
                sinceTruck = 0
            } else sinceTruck++
        }
    }

    @Test fun trucksKeepTheirDistanceInEveryLane() = forEachCase { level, startAt, crashing ->
        watchSpawns(level, startAt, crashing) { new, others ->
            if (!new.type.heavy) return@watchSpawns
            val nearest = others.filter { it.type.heavy }.minOfOrNull { abs(it.y - new.y) } ?: return@watchSpawns
            // Vehicles move a little in the frame they spawn, hence the small tolerance.
            assertTrue(nearest >= GC.TRUCK_SPACING - 1f, "$level at $startAt m: trucks only $nearest apart")
        }
    }

    @Test fun trucksStillAppearRegularly() = forEachCase { level, startAt, crashing ->
        var trucks = 0; var total = 0
        watchSpawns(level, startAt, crashing) { new, _ -> total++; if (new.type.heavy) trucks++ }
        assertTrue(trucks / total.toFloat() in 0.08f..0.3f, "$level at $startAt m (crashing=$crashing): $trucks trucks of $total")
    }
}
