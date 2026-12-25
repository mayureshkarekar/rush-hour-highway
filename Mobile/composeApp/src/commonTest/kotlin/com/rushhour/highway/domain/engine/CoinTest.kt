package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CoinTest {
    private val none = object : GameEvents {}
    private fun gas() = GameInput().apply { accelerate = true }
    private fun engine(seed: Int = 1) = GameEngine(571f, 1270f, Random(seed))

    @Test fun drivingOverACoinCollectsItOnce() {
        val e = engine()
        var collected = 0
        e.coins += Coin(e.player.x + 10f, e.player.y)
        e.coins += Coin(e.player.x + GC.LANE_W, e.player.y) // next lane
        repeat(3) { e.step(gas(), 1f, object : GameEvents { override fun onCoin() { collected++ } }) }
        assertEquals(1, collected)
        assertEquals(1, e.stats.coins)
        assertEquals(1, e.coins.size, "the other coin stays on the road")
    }

    @Test fun hardPaysDoubleForCoinsAndNewScenes() {
        for ((level, times) in listOf(Difficulty.Easy to 1, Difficulty.Normal to 1, Difficulty.Hard to 2)) {
            val e = GameEngine(571f, 1270f, Random(1), level)
            e.coins += Coin(e.player.x, e.player.y)
            e.step(gas(), 1f, none)
            assertEquals(times, e.stats.coins, "$level: a coin")
            e.setDistance(ZoneConfig.ZONE_M - 0.1f)
            e.step(gas(), 1f, none)
            assertEquals(times * (1 + GC.SCENE_COINS), e.stats.coins, "$level: and a new scene")
        }
    }

    @Test fun mostlySingleCoinsInTheMiddleOfOpenLanes() {
        val sizes = mutableMapOf<Int, Int>()
        for (seed in 1..10) {
            val e = engine(seed)
            var rows = 0
            var known = emptySet<Coin>()
            repeat(60 * 120) {
                e.player.health = GC.MAX_HEALTH
                e.step(gas(), 1f, none)
                val new = e.coins.filter { it !in known }
                known = e.coins.toSet()
                if (new.isNotEmpty()) {
                    rows++
                    sizes[new.size] = (sizes[new.size] ?: 0) + 1
                    assertEquals(1, new.map { it.x }.toSet().size, "one lane")
                    assertTrue(e.stats.elapsedSeconds >= GC.TRAFFIC_START_DELAY_S, "after the countdown")
                }
                for (c in e.coins) {
                    assertTrue((0 until GC.LANES).any { abs(e.laneCenter(it) - c.x) < 0.5f })
                    assertTrue(c.x > e.roadLeftAt(c.y) + GC.LANE_W / 3 && c.x < e.roadRightAt(c.y) - GC.LANE_W / 3, "never beside the road")
                }
            }
            assertTrue(rows >= 15, "$rows groups in 2 minutes")
        }
        assertEquals(setOf(1, 3, 5), sizes.keys)
        assertTrue(sizes.getValue(1) > 2 * sizes.getValue(3) && sizes.getValue(3) > sizes.getValue(5), "$sizes")
    }

    @Test fun coinsScrollWithTheRoadAndDisappearBelow() {
        val e = engine()
        e.player.speed = 10f
        e.coins += Coin(e.laneCenter(0), 100f)
        e.step(GameInput(), 1f, none)
        assertEquals(100f + e.player.speed, e.coins.first().y, 0.1f)
        e.coins += Coin(e.laneCenter(0), e.worldH + 100f)
        e.step(GameInput(), 1f, none)
        assertEquals(1, e.coins.size)
    }
}
