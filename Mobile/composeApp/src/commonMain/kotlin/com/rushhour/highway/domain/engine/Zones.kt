package com.rushhour.highway.domain.engine

import kotlin.math.floor

/** Scenes along the road. Every run passes through [ZoneMap.ORDER]; the others are unlocked in the shop. */
enum class Zone { City, Village, Jungle, Bridge, Hills, Desert, Beach, Blossom }

/** The side of the road whose outer lane closes. */
enum class Side { Left, Right }

/** A two-lane stretch: from [start] to [end] meters within one zone cycle, with the lane on [side] closed. */
data class Narrowing(val start: Float, val end: Float, val side: Side)

object ZoneMap {
    /** The standard route, in driving order; it repeats. Each scene lasts [ZoneConfig.ZONE_M]. */
    val ORDER = listOf(Zone.City, Zone.Village, Zone.Jungle, Zone.Bridge, Zone.Hills)
    /** Lane closures repeat after this many meters, whatever the route: every scene has them in the same places. */
    val CYCLE_M = ORDER.size * ZoneConfig.ZONE_M

    private fun local(d: Float): Float = ((d % CYCLE_M) + CYCLE_M) % CYCLE_M

    fun zoneAt(d: Float, route: List<Zone> = ORDER): Zone = phaseAt(d, route).from

    /** Zone mix at [d]: the last [ZoneConfig.BLEND_M] meters of a zone fade into the next one. */
    fun phaseAt(d: Float, route: List<Zone> = ORDER): Phase<Zone> {
        val i = floor(d / ZoneConfig.ZONE_M).toInt()
        val into = d - i * ZoneConfig.ZONE_M
        val t = ((into - (ZoneConfig.ZONE_M - ZoneConfig.BLEND_M)) / ZoneConfig.BLEND_M).coerceIn(0f, 1f)
        return Phase(route[i.mod(route.size)], route[(i + 1).mod(route.size)], t)
    }

    /** Two-lane stretches of one zone cycle in driving order, closing the right and left lane in turn. */
    val NARROWINGS: List<Narrowing> = List((CYCLE_M / ZoneConfig.NARROW_EVERY_M).toInt()) { i ->
        val start = ZoneConfig.FIRST_NARROW_M + i * ZoneConfig.NARROW_EVERY_M
        Narrowing(start, start + ZoneConfig.NARROW_LENGTH_M, if (i % 2 == 0) Side.Right else Side.Left)
    }

    /** The two-lane stretch at [d], or null on the three-lane road. */
    fun narrowingAt(d: Float): Narrowing? = local(d).let { x -> NARROWINGS.firstOrNull { x >= it.start && x < it.end } }

    /** 0 = full three-lane road, 1 = two lanes. Ramps smoothly at both ends of a narrow stretch. */
    fun narrowAt(d: Float): Float {
        val n = narrowingAt(d) ?: return 0f
        val x = local(d)
        return smooth((minOf(x - n.start, n.end - x) / ZoneConfig.NARROW_RAMP_M).coerceIn(0f, 1f))
    }

    /** The next stretch, once it is [ZoneConfig.NARROW_WARN_M] ahead or closer. */
    fun narrowingAhead(d: Float): Narrowing? = NARROWINGS.firstOrNull { metersTo(it, d).let { m -> m > 0f && m <= ZoneConfig.NARROW_WARN_M } }

    /** Meters until the next narrowing starts, or null when it's further than [ZoneConfig.NARROW_WARN_M]. */
    fun narrowAheadMeters(d: Float): Float? = narrowingAhead(d)?.let { metersTo(it, d) }

    private fun metersTo(n: Narrowing, d: Float): Float = local(n.start - d)

    /** The side whose lane is closed or about to close at [d], or null when all lanes are usable. */
    fun closingSideAt(d: Float): Side? = (narrowingAt(d) ?: narrowingAhead(d))?.side

    private fun smooth(t: Float) = t * t * (3 - 2 * t)
}
