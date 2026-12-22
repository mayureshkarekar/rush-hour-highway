package com.rushhour.highway.domain.engine

/** Stretches of road the run passes through, in this order, then repeats. */
enum class Zone(val label: String) { City("CITY"), Village("VILLAGE"), Jungle("JUNGLE"), Bridge("BRIDGE"), Hills("HILLS") }

/** The side of the road whose outer lane closes. */
enum class Side { Left, Right }

/** A two-lane stretch: from [start] to [end] meters within one zone cycle, with the lane on [side] closed. */
data class Narrowing(val start: Float, val end: Float, val side: Side)

object ZoneMap {
    /** Every scene lasts this long. */
    const val ZONE_M = 3_500f
    /** Zones in driving order, with their lengths in meters. */
    val ORDER = Zone.entries.map { it to ZONE_M }
    val CYCLE_M = ORDER.sumOf { it.second.toDouble() }.toFloat()

    /** Colours fade between zones over this many meters. */
    const val BLEND_M = 60f
    /** The closing lane tapers away (and later reopens) over this many meters, like a real lane drop. */
    const val NARROW_RAMP_M = 30f
    /** The "road narrows" alert shows this far before the narrowing starts. */
    const val NARROW_WARN_M = 200f

    /** Two-lane stretches: the first one starts here, then one every [NARROW_EVERY_M], each [NARROW_LENGTH_M] long. */
    const val FIRST_NARROW_M = 1_300f
    /** Divides the zone cycle into an even number of stretches, so the sides keep alternating when it repeats. */
    const val NARROW_EVERY_M = 1_750f
    const val NARROW_LENGTH_M = 350f

    private fun local(d: Float): Float = ((d % CYCLE_M) + CYCLE_M) % CYCLE_M

    fun zoneAt(d: Float): Zone {
        var x = local(d)
        for ((z, len) in ORDER) { if (x < len) return z; x -= len }
        return ORDER.last().first
    }

    /** Zone mix at [d]: the last [BLEND_M] meters of a zone fade into the next one. */
    fun phaseAt(d: Float): Phase<Zone> {
        var x = local(d)
        for ((i, pair) in ORDER.withIndex()) {
            val (z, len) = pair
            if (x < len) {
                val next = ORDER[(i + 1) % ORDER.size].first
                val t = ((x - (len - BLEND_M)) / BLEND_M).coerceIn(0f, 1f)
                return Phase(z, next, t)
            }
            x -= len
        }
        return Phase(ORDER.last().first, ORDER.first().first, 0f)
    }

    /** Two-lane stretches of one zone cycle in driving order, closing the right and left lane in turn. */
    val NARROWINGS: List<Narrowing> = List((CYCLE_M / NARROW_EVERY_M).toInt()) { i ->
        val start = FIRST_NARROW_M + i * NARROW_EVERY_M
        Narrowing(start, start + NARROW_LENGTH_M, if (i % 2 == 0) Side.Right else Side.Left)
    }

    /** The two-lane stretch at [d], or null on the three-lane road. */
    fun narrowingAt(d: Float): Narrowing? = local(d).let { x -> NARROWINGS.firstOrNull { x >= it.start && x < it.end } }

    /** 0 = full three-lane road, 1 = two lanes. Ramps smoothly at both ends of a narrow stretch. */
    fun narrowAt(d: Float): Float {
        val n = narrowingAt(d) ?: return 0f
        val x = local(d)
        return smooth((minOf(x - n.start, n.end - x) / NARROW_RAMP_M).coerceIn(0f, 1f))
    }

    /** The next stretch, once it is [NARROW_WARN_M] ahead or closer. */
    fun narrowingAhead(d: Float): Narrowing? = NARROWINGS.firstOrNull { metersTo(it, d).let { m -> m > 0f && m <= NARROW_WARN_M } }

    /** Meters until the next narrowing starts, or null when it's further than [NARROW_WARN_M]. */
    fun narrowAheadMeters(d: Float): Float? = narrowingAhead(d)?.let { metersTo(it, d) }

    private fun metersTo(n: Narrowing, d: Float): Float = local(n.start - d)

    /** The side whose lane is closed or about to close at [d], or null when all lanes are usable. */
    fun closingSideAt(d: Float): Side? = (narrowingAt(d) ?: narrowingAhead(d))?.side

    private fun smooth(t: Float) = t * t * (3 - 2 * t)
}
