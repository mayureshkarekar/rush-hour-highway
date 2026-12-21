package com.rushhour.highway.domain.engine

/** Stretches of road the run passes through, in this order, then repeats. */
enum class Zone(val label: String) { City("CITY"), Village("VILLAGE"), Jungle("JUNGLE"), Bridge("BRIDGE"), Hills("HILLS") }

object ZoneMap {
    /** Length of each zone in meters, in driving order. */
    val ORDER = listOf(Zone.City to 600f, Zone.Village to 700f, Zone.Jungle to 600f, Zone.Bridge to 250f, Zone.Hills to 700f)
    val CYCLE_M = ORDER.sumOf { it.second.toDouble() }.toFloat()

    /** Colours fade between zones over this many meters. */
    const val BLEND_M = 60f
    /** The right lane tapers away (and later reopens) over this many meters, like a real lane drop. */
    const val NARROW_RAMP_M = 30f
    /** The "road narrows" alert shows this far before the narrowing starts. */
    const val NARROW_WARN_M = 200f

    /** Zones with a two-lane road. */
    val NARROW = setOf(Zone.Jungle, Zone.Bridge)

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

    /** Start and end (meters, within one cycle) of the two-lane stretch (Jungle + Bridge). */
    private val narrowRange: Pair<Float, Float> = run {
        var start = 0f; var s = -1f; var e = 0f
        for ((z, len) in ORDER) {
            if (z in NARROW && s < 0) s = start
            if (z in NARROW) e = start + len
            start += len
        }
        s to e
    }

    /** 0 = full three-lane road, 1 = two lanes. Ramps smoothly at both ends of the narrow stretch. */
    fun narrowAt(d: Float): Float {
        val x = local(d)
        val (s, e) = narrowRange
        return when {
            x < s || x >= e -> 0f
            x < s + NARROW_RAMP_M -> smooth((x - s) / NARROW_RAMP_M)
            x > e - NARROW_RAMP_M -> smooth((e - x) / NARROW_RAMP_M)
            else -> 1f
        }
    }

    /** Meters until the next narrowing starts, or null when it's further than [NARROW_WARN_M]. */
    fun narrowAheadMeters(d: Float): Float? {
        val x = local(d)
        val s = narrowRange.first
        val ahead = if (x <= s) s - x else CYCLE_M - x + s
        return ahead.takeIf { it > 0f && it <= NARROW_WARN_M }
    }

    private fun smooth(t: Float) = t * t * (3 - 2 * t)
}
