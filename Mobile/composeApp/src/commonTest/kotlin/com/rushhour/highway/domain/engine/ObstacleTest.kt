package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Cones, barrels and barriers stand on the lane dividers, where no traffic drives. */
class ObstacleTest {
    private val none = object : GameEvents {}
    private fun gas() = GameInput().apply { accelerate = true }
    private fun engine(level: Difficulty = Difficulty.Normal, seed: Int = 1) = GameEngine(571f, 1270f, Random(seed), level)

    @Test fun noSpotBetweenTheLanesIsSafe() {
        // From just outside the reach of traffic in one lane, across the divider, to the same in the next lane.
        val spots = (0..1).flatMap { lane -> listOf(34f, 45f, 55f, 66f, 78f, 88f, 99f).map { lane to it } }
        for (level in Difficulty.entries) for ((lane, offset) in spots) for (seed in 1..3) {
            val e = engine(level, seed)
            repeat(60 * 300) {
                e.player.x = e.laneCenter(lane) + offset
                e.step(gas(), 1f, none)
            }
            assertTrue(e.isGameOver, "$level, lane $lane + $offset, seed $seed: ${e.player.health} health after 300 s")
        }
    }

    @Test fun obstaclesStandOnDividersBetweenOpenLanes() {
        val e = engine()
        val seen = mutableSetOf<ObstacleType>()
        repeat(60 * 200) {
            e.player.health = GC.MAX_HEALTH
            e.step(gas(), 1f, none)
            if (e.stats.elapsedSeconds < GC.TRAFFIC_START_DELAY_S) assertTrue(e.obstacles.isEmpty(), "calm start")
            for (o in e.obstacles) {
                seen += o.type
                val onDivider = (0 until GC.LANES - 1).any { abs(o.x - (e.laneCenter(it) + GC.LANE_W / 2)) < 0.5f }
                assertTrue(onDivider, "x = ${o.x}")
                val room = minOf(o.x - e.roadLeftAt(o.y), e.roadRightAt(o.y) - o.x)
                assertTrue(room >= GC.LANE_W - 0.5f, "an open lane on both sides, room $room")
            }
        }
        assertEquals(ObstacleType.entries.toSet(), seen)
    }

    @Test fun obstaclesAreFarApart() {
        for (seed in 1..5) {
            val e = engine(seed = seed)
            val spawnedAt = mutableListOf<Float>()
            var last: Obstacle? = null
            repeat(60 * 120) {
                e.player.health = GC.MAX_HEALTH
                e.step(gas(), 1f, none)
                val newest = e.obstacles.lastOrNull()
                if (newest != null && newest !== last && newest.y < 0) { spawnedAt += e.distance; last = newest }
            }
            assertTrue(spawnedAt.size >= 3, "still there: ${spawnedAt.size}")
            for ((a, b) in spawnedAt.zipWithNext()) assertTrue(b - a >= 145f, "only ${b - a} m apart")
        }
    }

    @Test fun lanesStayFreeForEveryVehicle() {
        for (type in ObstacleType.entries) for (v in TrafficType.entries) {
            assertTrue(type.w / 2 + v.w / 2 < GC.LANE_W / 2, "$v passes $type")
        }
    }

    @Test fun hittingAnObstacleIsACrashAndKnocksItAway() {
        for (type in ObstacleType.entries) {
            val e = engine()
            var crashes = 0
            e.player.speed = 12f
            e.obstacles += Obstacle(e.player.x, e.player.y, type)
            e.step(gas(), 1f, object : GameEvents { override fun onCrash() { crashes++ } })
            assertEquals(1, crashes, "$type")
            assertEquals(1, e.stats.crashes)
            assertEquals(GC.MAX_HEALTH - type.damage, e.player.health, 0.01f, "$type")
            assertTrue(e.player.speed < 12f * 0.7f, "$type: slows down, ${e.player.speed}")
            assertTrue(e.obstacles.isEmpty(), "$type is knocked away")
        }
    }

    @Test fun obstacleCanEndTheRun() {
        val e = engine()
        e.player.health = 1f
        e.obstacles += Obstacle(e.player.x, e.player.y, ObstacleType.Barrier)
        e.step(gas(), 1f, none)
        assertTrue(e.isGameOver)
    }

    @Test fun obstaclesScrollWithTheRoadAndDisappearBelow() {
        val e = engine()
        e.player.speed = 10f
        val o = Obstacle(e.laneCenter(0) + GC.LANE_W / 2, 100f, ObstacleType.Cones)
        e.obstacles += o
        e.step(GameInput(), 1f, none)
        assertEquals(100f + e.player.speed, o.y, 0.1f)
        repeat(200) { e.step(gas(), 1f, none) }
        assertFalse(o in e.obstacles)
    }

    @Test fun carWaitsForAnObstacleBeforeChangingLanes() {
        val e = engine()
        val truck = TrafficCar(e.laneCenter(2), 500f, 2, TrafficType.Truck, TrafficType.Truck.w, TrafficType.Truck.h, 2f, 0, 0f)
        val car = TrafficCar(e.laneCenter(2), 620f, 2, TrafficType.Car, GC.P_W, GC.P_H, 5f, 0, 0f)
        e.addTraffic(truck); e.addTraffic(car)
        val cones = Obstacle(e.laneCenter(1) + GC.LANE_W / 2, 560f, ObstacleType.Cones)
        e.obstacles += cones
        e.step(gas(), 1f, none)
        assertEquals(2, car.lane, "would hit the cones")
        e.obstacles.clear()
        e.step(gas(), 1f, none)
        assertEquals(1, car.lane)
    }

    @Test fun trafficDoesNotDriveThroughObstacles() {
        var hits = 0
        var frames = 0
        for (seed in 1..10) {
            val e = engine(seed = seed)
            repeat(60 * 120) {
                e.player.health = GC.MAX_HEALTH
                e.step(gas(), 1f, none)
                frames += e.obstacles.size
                hits += e.obstacles.count { o -> e.traffic.any { overlaps(it, o) } }
            }
        }
        println("OBSTACLES traffic overlaps: $hits of $frames")
        assertTrue(hits < frames / 500, "$hits of $frames") // a crash can still shove a car aside mid-change
    }
}
