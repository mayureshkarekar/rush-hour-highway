package com.rushhour.highway.domain.engine

/** Stretches of road the run passes through, in this order, then repeats. */
enum class Zone(val label: String) { City("CITY"), Village("VILLAGE"), Jungle("JUNGLE"), Bridge("BRIDGE"), Hills("HILLS") }

/** Where one zone ends and the next begins, in meters along the road. */
data class ZoneBorder(val at: Float, val before: Zone, val after: Zone)

/** The side of the road whose outer lane closes. */
enum class Side { Left, Right }

/** A two-lane stretch: from [start] to [end] meters within one zone cycle, with the lane on [side] closed. */
data class Narrowing(val start: Float, val end: Float, val side: Side)

object ZoneMap {
    /** Length of each zone in meters, in driving order. */
    val ORDER = listOf(Zone.City to 600f, Zone.Village to 700f, Zone.Jungle to 600f, Zone.Bridge to 250f, Zone.Hills to 700f)
    val CYCLE_M = ORDER.sumOf { it.second.toDouble() }.toFloat()

    /** The closing lane tapers away (and later reopens) over this many meters, like a real lane drop. */
    const val NARROW_RAMP_M = 30f
    /** The "road narrows" alert shows this far before the narrowing starts. */
    const val NARROW_WARN_M = 200f

    /** The Jungle's two-lane stretch covers only its first part, so the road is wide again before the bridge. */
    const val JUNGLE_NARROW_M = 350f

    private fun local(d: Float): Float = ((d % CYCLE_M) + CYCLE_M) % CYCLE_M

    fun zoneAt(d: Float): Zone {
        var x = local(d)
        for ((z, len) in ORDER) { if (x < len) return z; x -= len }
        return ORDER.last().first
    }

    /** Zone borders in ([from], [to]], in driving order, so the renderer can draw each at its place on the road. */
    fun bordersBetween(from: Float, to: Float): List<ZoneBorder> = buildList {
        var at = from - local(from) // start of the current cycle
        while (at <= to) {
            for ((i, pair) in ORDER.withIndex()) {
                at += pair.second
                if (at > from && at <= to) add(ZoneBorder(at, pair.first, ORDER[(i + 1) % ORDER.size].first))
            }
        }
    }

    private fun startOf(zone: Zone) = ORDER.takeWhile { it.first != zone }.sumOf { it.second.toDouble() }.toFloat()

    /** Two-lane stretches in driving order. Sides alternate: right in the Jungle, left on the Bridge. */
    val NARROWINGS: List<Narrowing> = run {
        val jungle = startOf(Zone.Jungle)
        val bridge = startOf(Zone.Bridge)
        listOf(
            Narrowing(jungle, jungle + JUNGLE_NARROW_M, Side.Right),
            Narrowing(bridge, bridge + ORDER.first { it.first == Zone.Bridge }.second, Side.Left),
        )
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
