package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The road edge is ordinary road: no penalty for driving there, only tractors to avoid. */
class RoadEdgeTest {
    private val none = object : GameEvents {}
    private fun gas() = GameInput().apply { accelerate = true }
    private fun engine(seed: Int = 1, level: Difficulty = Difficulty.Normal) = GameEngine(571f, 1270f, Random(seed), level)
    private fun GameEngine.edgeX(side: Side) = if (side == Side.Left) roadLeft + player.w / 2 else roadRight - player.w / 2

    @Test fun drivingAlongTheEdgeCostsNothing() {
        for (side in Side.entries) {
            val e = engine()
            e.player.speed = e.level.maxSpeed
            repeat(210) { e.player.x = e.edgeX(side); e.step(gas(), 1f, none) } // before any traffic arrives
            assertEquals(GC.MAX_HEALTH, e.player.health, "$side")
            assertTrue(e.player.speed >= e.level.maxSpeed - 0.2f, "$side: ${e.player.speed}")
        }
    }

    @Test fun tractorsKeepTheEdgeFromBeingSafe() {
        for (level in Difficulty.entries) for (side in Side.entries) for (seed in 1..10) {
            val e = engine(seed, level)
            repeat(60 * 300) { e.player.x = e.edgeX(side); e.step(gas(), 1f, none) }
            assertTrue(e.isGameOver, "$level, $side, seed $seed: ${e.player.health} health after 5 min")
        }
    }
}
