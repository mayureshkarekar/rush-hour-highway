package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The road keeps getting harder with distance instead of levelling off after the first kilometer. */
class RisingDifficultyTest {
    private val none = object : GameEvents {}

    @Test fun topSpeedKeepsRising() {
        for (level in Difficulty.entries) {
            val speeds = listOf(0f, 1_000f, 3_000f, 6_000f, 10_000f, 20_000f, 40_000f).map { at ->
                GameEngine(571f, 1270f, Random(1), level).run { setDistance(at); step(GameInput(), 1f, none); player.maxSpeed }
            }
            assertEquals(level.maxSpeed, speeds.first(), 0.01f)
            speeds.zipWithNext { a, b -> assertTrue(b > a, "$level: $speeds") }
            assertTrue(speeds.last() < level.maxSpeed * (1 + GC.RAMP_TOP_SPEED), "$level stays drivable: $speeds")
        }
    }

    @Test fun careWearsThinnerTheFartherYouGo() {
        for (level in Difficulty.entries) {
            val lost = listOf(1_000f, 20_000f).map { healthLostPerMinute(level, it) }
            println("RV $level health lost/min at 1, 20 km: $lost")
            assertTrue(lost[1] > lost[0] * 1.1f, "$level: $lost")
        }
    }

    @Test fun weaversBecomeMoreCommon() {
        fun share(at: Float): Float {
            var weavers = 0; var all = 0
            for (seed in 1..6) {
                val e = GameEngine(571f, 1270f, Random(seed)); e.setDistance(at)
                var before = emptySet<TrafficCar>()
                repeat(60 * 120) {
                    e.player.health = GC.MAX_HEALTH
                    e.step(GameInput().apply { accelerate = true }, 1f, none)
                    e.traffic.filter { it !in before }.forEach { all++; if (it.type == TrafficType.Weaver) weavers++ }
                    before = e.traffic.toSet()
                }
            }
            return weavers / all.toFloat()
        }
        assertTrue(share(20_000f) > share(0f) * 1.3f)
    }

    /** A careful driver: keeps to the freest lane and brakes when boxed in. Reacts every quarter second. */
    private fun healthLostPerMinute(level: Difficulty, at: Float): Float {
        var lost = 0f
        for (seed in 1..RUNS) {
            val e = GameEngine(571f, 1270f, Random(seed), level)
            val input = GameInput()
            var target = 1; var brake = false
            e.setDistance(at)
            repeat(60 * 60) { frame ->
                if (frame % 15 == 0) {
                    val p = e.player
                    fun frames(lane: Int): Float { // until something is hit in that lane
                        val c = e.laneCenter(lane)
                        for (dy in 0..500 step 100) if (c - 20 < e.roadLeftAt(p.y - dy) || c + 20 > e.roadRightAt(p.y - dy)) return -1f
                        var best = 1e6f
                        for (b in e.traffic + e.obstacles) {
                            val inWay = abs(b.x - c) < (b.w + p.w) / 2 + 6 || (b is Obstacle && abs(b.x - (c + p.x) / 2) < 45)
                            val gap = p.y - b.y - (b.h + p.h) / 2
                            if (!inWay || gap < -(b.h + p.h) - 20) continue
                            best = minOf(best, if (gap <= 0) 0f else gap / maxOf(0.5f, p.speed - ((b as? TrafficCar)?.speed ?: 0f)))
                        }
                        return best
                    }
                    val now = (0 until GC.LANES).minByOrNull { abs(e.laneCenter(it) - p.x) }!!
                    val best = listOf(now, now - 1, now + 1).filter { it in 0 until GC.LANES }.maxByOrNull { frames(it) + if (it == now) 10f else 0f }!!
                    target = if (frames(best) > 30f || frames(best) > frames(now) + 10) best else now
                    brake = frames(target) < 45f
                }
                val dx = e.laneCenter(target) - e.player.x
                input.left = dx < -6; input.right = dx > 6; input.brake = brake; input.accelerate = !brake
                e.player.health = GC.MAX_HEALTH
                e.packs.clear()
                e.step(input, 1f, none)
                lost += GC.MAX_HEALTH - e.player.health
            }
        }
        return lost / RUNS
    }

    private companion object { const val RUNS = 60 }
}
