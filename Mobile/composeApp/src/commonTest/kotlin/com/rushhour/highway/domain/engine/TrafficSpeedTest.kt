package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Each kind of vehicle has its own speed, and vehicles keep their distance along the road. */
class TrafficSpeedTest {
    private val none = object : GameEvents {}
    private fun gas() = GameInput().apply { accelerate = true }

    /** Drives [seconds] from [startAt]; [each] sees the traffic every frame and which vehicles are new. */
    private fun drive(level: Difficulty, startAt: Float, seconds: Int = 120, seed: Int = 5, each: (GameEngine, List<TrafficCar>) -> Unit) {
        val e = GameEngine(500f, 900f, Random(seed), level)
        e.setDistance(startAt)
        var before = emptyList<TrafficCar>()
        repeat(seconds * 60) {
            e.player.health = GC.MAX_HEALTH
            e.player.speed = e.player.maxSpeed // crashes are covered in TrafficMixTest
            lanesBefore = e.traffic.associateWith { it.lane }
            e.step(gas(), 1f, none)
            each(e, e.traffic.filter { it !in before })
            before = e.traffic.toList()
        }
    }

    /** Lanes just before the latest step; traffic can change lanes in the frame something spawns. */
    private var lanesBefore = emptyMap<TrafficCar, Int>()

    private fun kind(c: TrafficCar) = when (c.type) {
        TrafficType.Car -> CarModel.entries.first { it.color == c.color }.name
        else -> c.type.name
    }

    @Test fun everyKindHasItsOwnSpeedRangeAtAnyDistance() {
        for (level in Difficulty.entries) for (km in listOf(1, 5, 20)) {
            val speeds = mutableMapOf<String, MutableList<Float>>()
            // Growth depends on distance, so hold it still while sampling.
            var topSpeed = 0f
            drive(level, km * 1000f, seconds = 240) { e, new ->
                topSpeed = maxOf(topSpeed, e.player.maxSpeed)
                new.forEach { speeds.getOrPut(kind(it)) { mutableListOf() } += it.cruiseSpeed }
                e.setDistance(km * 1000f + e.stats.nearMissBonus)
            }
            val order = listOf("Tractor", "Bus", "Blue", "Green", "Yellow", "Purple").map { speeds.getValue(it) }
            for ((slow, fast) in order.zipWithNext()) assertTrue(slow.max() < fast.min(), "$level at $km km: $speeds")
            assertTrue(speeds.getValue("Truck").max() < speeds.getValue("Blue").min() && speeds.getValue("Truck").min() > speeds.getValue("Tractor").max())
            assertTrue(speeds.getValue("Truck").toSet().size > 1, "trucks vary too")
            assertTrue(speeds.values.flatten().max() <= topSpeed * GC.TRAFFIC_MAX_SPEED_RATIO + 0.01f)
        }
    }

    /** Where a vehicle is, even if it has just chosen another lane. */
    private fun GameEngine.nearestLane(c: TrafficCar) = (0..2).minBy { abs(laneCenter(it) - c.x) }

    @Test fun vehiclesSpawnWithVerticalSpaceInEveryLane() {
        for (level in Difficulty.entries) drive(level, 5000f) { e, new ->
            for (n in new) for (o in e.traffic) if (o !== n) {
                val sameLane = (lanesBefore[o] ?: o.lane) == e.nearestLane(n)
                val min = if (sameLane) GC.SPAWN_GAP_SAME_LANE else GC.SPAWN_GAP_OTHER_LANE
                // They move in the spawn frame, apart from each other by no more than the fastest traffic does.
                val moved = e.player.maxSpeed * GC.TRAFFIC_MAX_SPEED_RATIO
                assertTrue(abs(o.y - n.y) > min - moved, "$level: only ${abs(o.y - n.y)} apart")
            }
        }
    }

    private fun car(e: GameEngine, lane: Int, y: Float, speed: Float) =
        TrafficCar(e.laneCenter(lane), y, lane, TrafficType.Car, GC.P_W, GC.P_H, speed, CarModel.Blue.color, 0f).also { e.addTraffic(it) }

    @Test fun fasterCarSettlesAtASafeGapBehindASlowerOne() {
        val e = GameEngine(500f, 900f, Random(1))
        e.player.speed = 4f
        val slow = car(e, 2, 100f, 4f)
        val fast = car(e, 2, 320f, 6f)
        repeat(300) { e.player.speed = 4f; e.step(GameInput(), 1f, none); e.traffic.retainAll(listOf(slow, fast)) }
        val gap = fast.y - slow.y - GC.P_H
        assertTrue(gap in GC.FOLLOW_GAP * 0.8f..GC.FOLLOW_GAP * 1.2f, "gap $gap")
        assertEquals(4f, fast.speed, 0.3f)
    }

    @Test fun carSpeedsUpAgainWhenTheLaneClears() {
        val e = GameEngine(500f, 900f, Random(1))
        val slow = car(e, 2, 200f, 4f)
        val fast = car(e, 2, 300f, 6f)
        e.player.speed = 4f
        repeat(30) { e.player.speed = 4f; e.step(GameInput(), 1f, none) }
        assertTrue(fast.speed < 5f)
        e.traffic.remove(slow)
        repeat(60) { e.player.speed = 4f; e.step(GameInput(), 1f, none) }
        assertEquals(6f, fast.speed)
    }
}
