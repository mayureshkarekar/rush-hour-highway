package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** One vehicle may hit the car once: afterwards the car drives through it, blinking, instead of being hit again. */
class CrashRecoveryTest {
    private val none = object : GameEvents {}
    private fun engine(level: Difficulty) = GameEngine(571f, 1270f, Random(1), level)

    private fun GameEngine.ahead(type: TrafficType, gap: Float = 60f, speed: Float = type.minSpeed) =
        TrafficCar(player.x, player.y - (player.h + type.h) / 2 - gap, 1, type, type.w, type.h, speed, 0, 0f).also { addTraffic(it) }

    @Test fun drivingStraightIntoAVehicleHitsItOnce() {
        for (level in Difficulty.entries) for (type in TrafficType.entries) {
            val e = engine(level)
            e.player.speed = level.maxSpeed
            val v = e.ahead(type)
            repeat(170) { e.traffic.retainAll { it === v }; e.step(GameInput().apply { accelerate = true }, 1f, none) }
            assertEquals(1, e.stats.crashes, "$level, $type")
            assertTrue(v !in e.traffic || v.y > e.player.y, "$level, $type: left behind")
        }
    }

    @Test fun brakingInsideAVehicleIsNotAnotherHit() {
        val e = engine(Difficulty.Normal)
        val v = e.ahead(TrafficType.Truck, gap = -5f)
        repeat(300) { e.traffic.retainAll { it === v }; e.player.speed = v.speed; e.step(GameInput(), 1f, none) }
        assertEquals(1, e.stats.crashes)
    }

    @Test fun anotherVehicleStillHitsOnceTheProtectionEnds() {
        val e = engine(Difficulty.Normal)
        e.ahead(TrafficType.Truck, gap = 0f)
        e.step(GameInput().apply { accelerate = true }, 1f, none)
        e.traffic.clear(); e.player.invuln = 0f
        e.ahead(TrafficType.Bus, gap = 0f)
        repeat(5) { e.player.speed = 12f; e.step(GameInput(), 1f, none) }
        assertEquals(2, e.stats.crashes)
    }

    @Test fun drivingThroughAVehicleIsNoNearMiss() {
        val e = engine(Difficulty.Normal)
        val v = e.ahead(TrafficType.Truck, gap = 10f)
        repeat(170) { e.traffic.retainAll { it === v }; e.step(GameInput().apply { accelerate = true }, 1f, none) }
        assertEquals(0, e.stats.nearMisses)
    }
}
