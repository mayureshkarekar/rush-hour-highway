package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The road edge and the lane dividers are clear of traffic, so staying on them must not be a safe way to drive. */
class LaneRidingTest {
    private val none = object : GameEvents {}
    private fun gas() = GameInput().apply { accelerate = true }
    private fun engine(level: Difficulty = Difficulty.Normal, seed: Int = 1) = GameEngine(571f, 1270f, Random(seed), level)

    /** The four lines a player could hide on, from left to right. */
    private fun GameEngine.lines() = listOf(
        "left edge" to roadLeft + player.w / 2,
        "left divider" to laneCenter(0) + GC.LANE_W / 2,
        "right divider" to laneCenter(1) + GC.LANE_W / 2,
        "right edge" to roadRight - player.w / 2,
    )

    @Test fun nobodySurvivesByStayingOnALine() {
        for (level in Difficulty.entries) for (line in 0..3) for (seed in 1..5) {
            val e = engine(level, seed)
            val name = e.lines()[line].first
            repeat(60 * 90) {
                e.player.x = e.lines()[line].second
                e.step(gas(), 1f, none)
            }
            assertTrue(e.isGameOver, "$level, $name, seed $seed: still driving after 90 s with ${e.player.health} health")
        }
    }

    /** Holds the car at [x] for [seconds], before any traffic arrives. */
    private fun GameEngine.hold(x: Float, seconds: Float, events: GameEvents = none) =
        repeat((seconds * 60).toInt()) { player.x = x; step(gas(), 1f, events) }

    @Test fun everyLineSlowsTheCarThenCostsHealth() {
        for (line in 0..3) {
            val e = engine()
            val (name, x) = e.lines()[line]
            e.player.speed = e.level.maxSpeed
            e.hold(x, GC.LINE_GRACE_S - 0.1f)
            assertFalse(e.ridingLine, "$name: a short touch is fine")
            assertTrue(e.player.speed >= e.level.maxSpeed - 0.2f, "$name: ${e.player.speed}")
            e.hold(x, 0.9f)
            assertTrue(e.ridingLine, name)
            assertEquals(GC.MAX_HEALTH, e.player.health, "$name: slows down before it hurts")
            assertTrue(e.player.speed < e.level.maxSpeed - 1f, "$name: ${e.player.speed}")
            e.hold(x, 1.5f)
            assertEquals(e.level.maxSpeed * GC.LINE_SPEED_RATIO, e.player.speed, 0.2f, name)
            assertTrue(e.player.health < GC.MAX_HEALTH, "$name: ${e.player.health}")
        }
    }

    @Test fun nitroDoesNotBeatTheSlowdown() {
        val e = engine()
        val input = GameInput().apply { accelerate = true; nitro = true }
        repeat(210) { e.player.x = e.lines()[1].second; e.step(input, 1f, none) }
        assertTrue(e.player.speed <= e.level.maxSpeed * GC.LINE_SPEED_RATIO + 0.3f, "speed ${e.player.speed}")
    }

    @Test fun drivingInALaneAndChangingLanesIsFree() {
        val e = engine()
        for (lane in 0 until GC.LANES) { e.hold(e.laneCenter(lane), 1f); assertFalse(e.ridingLine) }
        e.player.x = e.laneCenter(0)
        while (e.player.x < e.laneCenter(2)) {
            e.step(GameInput().apply { accelerate = true; right = true }, 1f, none)
            assertFalse(e.ridingLine, "changing lanes at ${e.player.x}")
        }
        assertEquals(GC.MAX_HEALTH, e.player.health)
    }

    @Test fun penaltyEndsBackInTheLane() {
        val e = engine()
        e.hold(e.lines()[1].second, 2.5f)
        val health = e.player.health
        e.hold(e.laneCenter(1), 1f)
        assertFalse(e.ridingLine)
        assertEquals(health, e.player.health)
    }

    @Test fun quickDipsIntoTheLaneDoNotResetTheGraceTime() {
        val e = engine()
        repeat(6) { e.hold(e.lines()[1].second, 0.5f); e.hold(e.laneCenter(1), 0.05f) }
        assertTrue(e.player.health < GC.MAX_HEALTH)
    }

    @Test fun standingStillDoesNotHurt() {
        val e = engine()
        e.player.speed = 0f
        repeat(230) { e.player.x = e.lines()[1].second; e.step(GameInput().apply { brake = true }, 1f, none) }
        assertEquals(GC.MAX_HEALTH, e.player.health)
    }

    @Test fun warnsOncePerRideAndEndsTheRunOnlyOnce() {
        var warnings = 0
        var overs = 0
        val ev = object : GameEvents {
            override fun onLineRiding() { warnings++ }
            override fun onGameOver() { overs++ }
        }
        val e = engine()
        e.hold(e.lines()[1].second, 2f, ev)
        assertEquals(1, warnings)
        e.hold(e.laneCenter(1), 1.5f, ev)
        e.player.health = 1f
        e.hold(e.lines()[1].second, 4f, ev)
        assertEquals(2, warnings)
        assertTrue(e.isGameOver)
        assertEquals(0f, e.player.health)
        assertEquals(1, overs)
    }
}
