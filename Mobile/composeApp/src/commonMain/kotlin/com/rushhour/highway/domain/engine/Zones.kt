package com.rushhour.highway.domain.engine

/** Stretches of road the run passes through, in this order, then repeats. */
enum class Zone(val label: String) { City("CITY"), Village("VILLAGE"), Jungle("JUNGLE"), Bridge("BRIDGE"), Hills("HILLS") }

/** The side of the road whose outer lane closes. */
enum class Side { Left, Right }

/** A two-lane stretch: from [start] to [end] meters within one zone cycle, with the lane on [side] closed. */
data class Narrowing(val start: Float, val end: Float, val side: Side)

object ZoneMap {
    /** Zones in driving order, with their lengths in meters. */
    val ORDER = Zone.entries.map { it to ZoneConfig.ZONE_M }
    val CYCLE_M = ORDER.sumOf { it.second.toDouble() }.toFloat()

    private fun local(d: Float): Float = ((d % CYCLE_M) + CYCLE_M) % CYCLE_M

    fun zoneAt(d: Float): Zone {
        var x = local(d)
        for ((z, len) in ORDER) { if (x < len) return z; x -= len }
        return ORDER.last().first
    }

    /** Zone mix at [d]: the last [ZoneConfig.BLEND_M] meters of a zone fade into the next one. */
    fun phaseAt(d: Float): Phase<Zone> {
        var x = local(d)
        for ((i, pair) in ORDER.withIndex()) {
            val (z, len) = pair
            if (x < len) {
                val next = ORDER[(i + 1) % ORDER.size].first
                val t = ((x - (len - ZoneConfig.BLEND_M)) / ZoneConfig.BLEND_M).coerceIn(0f, 1f)
                return Phase(z, next, t)
            }
            x -= len
        }
        return Phase(ORDER.last().first, ORDER.first().first, 0f)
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
