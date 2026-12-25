package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

class RunSnapshotTest {
    private val none = object : GameEvents {}

    /** A run some way in, with traffic, scenery, an obstacle, a pack and a few crashes behind it. */
    private fun midRun(seed: Int = 3) = GameEngine(571f, 1270f, Random(seed), Difficulty.Hard, listOf(Zone.Beach) + ZoneMap.ORDER).apply {
        setDistance(900f)
        val gas = GameInput().apply { accelerate = true }
        repeat(60 * 25) { player.health = 60f; step(gas, 1f, none) }
        packs += HealthPack(200f, 300f)
        coins += Coin(200f, 350f)
        stats.coins = 17
        obstacles += Obstacle(laneCenter(0) + GC.LANE_W / 2, 100f, ObstacleType.Barrels)
        for (toRight in listOf(true, false)) repeat(5) { step(GameInput().apply { right = toRight; left = !toRight }, 1f, none) }
        traffic += TrafficCar(player.x + GC.P_W + 10f, player.y + 40f, 2, TrafficType.Car, GC.P_W, GC.P_H, 3f, 0, 0f)
        step(GameInput(), 1f, none) // near miss: combo running
        player.nitro = 12f; player.nitroLock = true
    }

    @Test fun restoredRunIsIdentical() {
        val e = midRun()
        val s = e.snapshot()
        assertTrue(s.traffic.isNotEmpty() && s.scenery.isNotEmpty() && s.stats.crashes > 0 && s.combo > 0)
        assertEquals(s, GameEngine.restore(s).snapshot())
    }

    @Test fun restoredRunKeepsItsRoute() {
        assertEquals(Zone.Beach, GameEngine.restore(midRun().snapshot()).zone)
    }

    @Test fun restoredRunDrivesOnTheSame() {
        val s = midRun().snapshot()
        val a = GameEngine.restore(s, Random(9)); val b = GameEngine.restore(s, Random(9))
        val gas = GameInput().apply { accelerate = true }
        repeat(120) { a.step(gas, 1f, none); b.step(gas, 1f, none) }
        assertEquals(a.snapshot(), b.snapshot())
        assertTrue(a.distance > s.distance)
        assertNotSame(a.traffic, b.traffic)
    }

    @Test fun snapshotDoesNotChangeWhileDriving() {
        val e = midRun()
        val s = e.snapshot()
        val y = s.traffic.map { it.y }
        repeat(30) { e.step(GameInput(), 1f, none) }
        assertEquals(y, s.traffic.map { it.y })
    }

    @Test fun healthPackIsNotHandedOutTwice() {
        val e = midRun()
        e.packs.clear()
        val r = GameEngine.restore(e.snapshot())
        r.step(GameInput(), 1f, none)
        assertTrue(r.packs.isEmpty(), "the last milestone was already rewarded")
    }
}
