package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.math.abs
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun assertEquals(expected: Int, actual: Int, tol: Int) =
    kotlin.test.assertTrue(abs(expected - actual) <= tol, "expected $expected±$tol, got $actual")

/** Acceptance checks from GAME_SPEC §15. */
class GameEngineTest {
    private val none = object : GameEvents {}
    private fun engine() = GameEngine(500f, 900f, Random(1))

    @Test fun distanceOneFrameAtSpeed16() {
        val e = engine(); e.player.speed = 20f
        val input = GameInput().apply { accelerate = true } // keep speed from coasting
        e.player.speed = 15.9f
        e.step(input, 1f, none)
        assertEquals(0.8f, e.distance, 0.01f)
    }

    @Test fun steeringMovesAndClamps() {
        val e = engine()
        val start = e.player.x
        e.step(GameInput().apply { left = true }, 1f, none)
        assertEquals(start - GC.SIDE_SPEED, e.player.x, 0.001f)
        repeat(200) { e.step(GameInput().apply { left = true }, 1f, none) }
        assertEquals(e.roadLeft + GC.P_W / 2, e.player.x, 0.001f)
    }

    @Test fun nitroBoostsDrainsAndLocks() {
        val e = engine()
        val input = GameInput().apply { nitro = true }
        e.step(input, 1f, none)
        assertTrue(e.player.usingNitro)
        assertEquals(GC.BASE_MAX_SPEED * GC.NITRO_MAX_MULT, e.player.maxSpeed)
        var frames = 0
        while (!e.player.nitroLock && frames < 1000) { e.step(input, 1f, none); frames++ }
        assertTrue(e.player.nitroLock)
        assertEquals(167, frames, 2) // 100 / 0.6 per frame
        e.step(input, 1f, none)
        assertFalse(e.player.usingNitro, "locked until it refills to 25")
    }

    @Test fun crashDamageAndInvulnerability() {
        val e = engine()
        e.player.speed = 16f
        var crashes = 0
        val ev = object : GameEvents { override fun onCrash() { crashes++ } }
        e.addTraffic(TrafficCar(e.player.x, e.player.y, 1, TrafficType.Car, 30f, 55f, 3f, 0, 0f))
        e.step(GameInput().apply { accelerate = true }, 1f, ev)
        assertEquals(1, crashes)
        assertEquals(100f - 26f, e.player.health, 0.5f)
        assertEquals(1f, e.player.speed, 0.2f)
        e.step(GameInput(), 1f, ev)
        assertEquals(1, crashes, "no damage while invulnerable")
    }

    @Test fun trafficSpawnsOverTime() {
        val e = engine()
        repeat(600) { e.step(GameInput().apply { accelerate = true }, 1f, none) }
        assertTrue(e.traffic.isNotEmpty() || e.stats.crashes > 0)
    }

    @Test fun healthPackSpawnsAtMilestone() {
        val e = engine()
        e.setDistance(999.9f)
        e.step(GameInput().apply { accelerate = true }, 1f, none)
        assertEquals(1, e.packs.size)
    }
}

class NitroFromLowSpeedTest {
    @Test fun nitroAloneWorksFromSpeedOne() {
        val e = GameEngine(500f, 900f, Random(2))
        e.player.speed = 1f
        val input = GameInput().apply { nitro = true }
        repeat(20) { e.step(input, 1f, object : GameEvents {}) }
        assertTrue(e.player.usingNitro)
        assertTrue(e.player.nitro < GC.MAX_NITRO)
    }
}

class ScenerySpawnTest {
    @Test fun cityBuildingsStandCloseTogetherWithoutOverlapping() {
        for (level in Difficulty.entries) {
            val e = GameEngine(GC.ROAD_W / 0.70f, 900f, Random(3), level)
            var checked = 0
            repeat(1500) { // stays inside or just past the first city
                e.traffic.clear()
                e.step(GameInput().apply { accelerate = true; nitro = true }, 1f, object : GameEvents {})
                val (left, right) = e.scenery.filter { it.type == SceneryType.Building }.partition { it.x < e.worldW / 2 }
                for (row in listOf(left, right)) for ((near, far) in row.zipWithNext()) {
                    val gap = (near.y - near.h / 2) - (far.y + far.h / 2)
                    assertTrue(gap >= GC.BUILDING_GAP - 0.01f && gap <= GC.BUILDING_GAP + 1f, "$level: gap $gap")
                    checked++
                }
            }
            assertTrue(checked > 1000, "$level: rows of buildings on screen")
        }
    }

    @Test fun spawnsVarietyBesideTheRoad() {
        // Phone-like world: road is 70% of the width.
        val e = GameEngine(GC.ROAD_W / 0.70f, 900f, Random(7))
        val seen = mutableSetOf<SceneryType>()
        // Drive a full zone cycle (City, Village, Jungle, Bridge, Hills).
        repeat(9000) {
            e.player.health = GC.MAX_HEALTH
            e.traffic.clear() // no crashes slowing the drive
            e.step(GameInput().apply { accelerate = true }, 1f, object : GameEvents {})
            e.scenery.forEach { s ->
                seen += s.type
                val onRoad = s.x + s.w / 2 > e.roadLeftAt(s.y) - GC.CURB && s.x - s.w / 2 < e.roadRightAt(s.y) + GC.CURB
                assertFalse(onRoad, "${s.type} overlaps the road")
            }
        }
        assertEquals(SceneryType.entries.toSet(), seen)
    }
}
