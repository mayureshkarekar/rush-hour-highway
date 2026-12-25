package com.rushhour.highway.domain.engine

import kotlin.math.abs

/** A careful driver: keeps to the freest lane, brakes when boxed in and picks up repair kits. Let it [decide] every quarter second. */
class CarefulBot(private val e: GameEngine, /** Boosts whenever the road ahead is free. */ private val usesNitro: Boolean = false) {
    private var target = 1
    private var brake = false
    private var boost = false

    fun decide() {
        val p = e.player
        val now = (0 until GC.LANES).minByOrNull { abs(e.laneCenter(it) - p.x) }!!
        fun score(lane: Int) = framesFree(lane) + (if (lane == now) 10f else 0f) +
            (if (p.health < GC.MAX_HEALTH && e.packs.any { it.y < p.y && abs(it.x - e.laneCenter(lane)) < GC.LANE_W / 2 }) 40f else 0f) +
            (if (e.tank?.cans.orEmpty().any { it.y < p.y && abs(it.x - e.laneCenter(lane)) < GC.LANE_W / 2 }) 60f else 0f)
        val best = listOf(now, now - 1, now + 1).filter { it in 0 until GC.LANES }.maxByOrNull { score(it) }!!
        target = if (framesFree(best) > 30f || framesFree(best) > framesFree(now) + 10) best else now
        brake = framesFree(target) < 45f
        boost = usesNitro && framesFree(target) > 70f
    }

    fun steer(input: GameInput) {
        val dx = e.laneCenter(target) - e.player.x
        input.left = dx < -6; input.right = dx > 6; input.brake = brake; input.accelerate = !brake; input.nitro = boost
    }

    /** Frames until something is hit in [lane]. */
    private fun framesFree(lane: Int): Float {
        val p = e.player
        val c = e.laneCenter(lane)
        for (dy in 0..500 step 100) if (c - 20 < e.roadLeftAt(p.y - dy) || c + 20 > e.roadRightAt(p.y - dy)) return -1f
        var best = 1_000f
        for (b in e.traffic + e.obstacles) {
            val inWay = abs(b.x - c) < (b.w + p.w) / 2 + 6 || (b is Obstacle && abs(b.x - (c + p.x) / 2) < 45)
            val gap = p.y - b.y - (b.h + p.h) / 2
            if (!inWay || gap < -(b.h + p.h) - 20) continue
            best = minOf(best, if (gap <= 0) 0f else gap / maxOf(0.5f, p.speed - ((b as? TrafficCar)?.speed ?: 0f)))
        }
        return best
    }
}
