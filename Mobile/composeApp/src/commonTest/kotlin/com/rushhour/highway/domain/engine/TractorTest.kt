package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Tractors keep to the road edge and come one at a time. */
class TractorTest {
    private val none = object : GameEvents {}
    private fun gas() = GameInput().apply { accelerate = true }
    private fun engine(seed: Int = 1, level: Difficulty = Difficulty.Normal) = GameEngine(571f, 1270f, Random(seed), level)

    @Test fun tractorsDriveAlongTheRoadEdge() {
        val e = engine()
        val edgeSides = mutableSetOf<Side>()
        var settled = 0
        repeat(60 * 400) {
            e.player.health = GC.MAX_HEALTH
            e.step(gas(), 1f, none)
            for (t in e.traffic.filter { it.type == TrafficType.Tractor && it.y > 0 }) {
                assertTrue(t.x - t.w / 2 >= e.roadLeftAt(t.y) - 1f && t.x + t.w / 2 <= e.roadRightAt(t.y) + 1f, "stays on the road")
                if (e.narrowAtY(t.y) > 0f || e.narrowAheadMeters != null || t.x != t.targetX) continue
                val gap = if (t.edgeSide == Side.Left) t.x - t.w / 2 - e.roadLeft else e.roadRight - t.x - t.w / 2
                if (abs(gap - GC.TRACTOR_EDGE_GAP) < 0.5f) { settled++; edgeSides += t.edgeSide!! }
            }
        }
        assertTrue(settled > 200, "settled frames: $settled")
        assertEquals(setOf(Side.Left, Side.Right), edgeSides)
    }

    @Test fun onlyOneTractorAtATime() {
        for (level in Difficulty.entries) for (seed in 1..10) {
            val e = engine(seed, level)
            val seen = mutableSetOf<TrafficCar>()
            repeat(60 * 180) {
                e.player.health = GC.MAX_HEALTH
                e.step(gas(), 1f, none)
                val tractors = e.traffic.filter { it.type == TrafficType.Tractor }
                assertTrue(tractors.size <= 1, "$level seed $seed: ${tractors.size} tractors")
                seen += tractors
            }
            assertTrue(seen.size >= 3, "$level seed $seed: tractors still appear, ${seen.size}")
        }
    }
}
