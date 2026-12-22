package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tractors keep to the road edge; ambulances and fire trucks pass everyone safely. */
class SpecialVehiclesTest {
    private val none = object : GameEvents {}
    private fun gas() = GameInput().apply { accelerate = true }
    private fun engine(seed: Int = 1, level: Difficulty = Difficulty.Normal) = GameEngine(571f, 1270f, Random(seed), level)
    private fun vehicle(e: GameEngine, type: TrafficType, lane: Int, y: Float, speed: Float) =
        TrafficCar(e.laneCenter(lane), y, lane, type, type.w, type.h, speed, type.color, 0f).also { e.addTraffic(it) }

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

    /** Even for a player who never steers and crashes all the time; a few may turn off before getting past. */
    @Test fun emergencyVehiclesComeFromBehindAndPassThePlayer() {
        for (level in Difficulty.entries) {
            var seen = 0
            var passed = 0
            for (seed in 1..40) {
                val e = engine(seed, level)
                var current: TrafficCar? = null
                var isPast = false
                var frames = 0
                var count = 0
                repeat(60 * 180) {
                    e.player.health = GC.MAX_HEALTH
                    e.step(gas(), 1f, none)
                    val around = e.traffic.filter { it.type.emergency }
                    assertTrue(around.size <= 1, "one at a time")
                    val t = around.firstOrNull()
                    if (t != null && t !== current) {
                        assertTrue(t.y > e.worldH - 60, "$level: appears behind the player, not ahead")
                        count++; isPast = false; frames = 0
                    }
                    current = t ?: current
                    if (t == null) return@repeat
                    frames++
                    assertTrue(frames < 60 * 60, "$level seed $seed: siren for over a minute")
                    if (!isPast && t.y < e.player.y - 200) { isPast = true; passed++ }
                }
                assertTrue(count in 3..6, "$level seed $seed: $count in 3 minutes")
                seen += count
            }
            println("EMERGENCY $level: $passed of $seen passed")
            // About 75-77% in practice; the margin allows for chance.
            assertTrue(passed > seen * 2 / 3, "$level: only $passed of $seen got past")
        }
    }

    /**
     * This player never steers or brakes, so it may drive into an ambulance held up in its own lane.
     * That only counts as fair when the ambulance was ahead there long enough to react to.
     */
    @Test fun emergencyVehiclesNeverRamOrCutOffThePlayer() {
        for (level in Difficulty.entries) for (seed in 1..30) {
            val e = engine(seed, level)
            var framesAhead = 0
            var touching = false
            repeat(60 * 180) { frame ->
                e.player.health = GC.MAX_HEALTH
                e.player.invuln = 100f // ordinary crashes don't matter here
                e.step(gas(), 1f, none)
                val t = e.traffic.firstOrNull { it.type.emergency }
                val hit = t != null && overlaps(t, e.player)
                if (hit && !touching) assertTrue(framesAhead >= 45, "$level seed $seed: hit at frame $frame after $framesAhead frames ahead")
                touching = hit
                val inTheWay = t != null && abs(t.x - e.player.x) < (t.w + e.player.w) / 2 && t.y < e.player.y
                framesAhead = if (inTheWay) framesAhead + 1 else 0
            }
        }
    }

    @Test fun ambulanceWeavesAroundASlowVehicle() {
        val e = engine()
        e.player.x = e.laneCenter(2)
        // The tractor can't yield, so the ambulance has to go around it.
        val tractor = vehicle(e, TrafficType.Tractor, 0, 500f, 1f).apply { edgeSide = Side.Left }
        val ambulance = vehicle(e, TrafficType.Ambulance, 0, 900f, 21f)
        repeat(90) { e.step(gas(), 1f, none); assertFalse(overlaps(tractor, ambulance)) }
        assertTrue(ambulance.y < tractor.y, "ambulance is past it")
    }

    @Test fun emergencyVehiclesGlidePastRatherThanShootPast() {
        for (level in Difficulty.entries) for (share in listOf(0.7f, 1f)) {
            val e = engine(level = level)
            val ambulance = vehicle(e, TrafficType.Ambulance, 2, 1200f, level.maxSpeed)
            repeat(60) {
                e.player.speed = level.maxSpeed * share
                e.step(gas(), 1f, none)
            }
            val faster = ambulance.speed - e.player.speed
            assertTrue(faster in 1f..GC.EMERGENCY_OVERTAKE_SPEED + 0.01f, "$level at $share: $faster faster than the player")
        }
    }

    @Test fun trafficMakesWayForTheSiren() {
        val e = engine()
        val car = vehicle(e, TrafficType.Car, 2, 400f, 5f)
        vehicle(e, TrafficType.FireTruck, 2, 800f, 21f)
        assertTrue(e.sirenOn)
        e.step(gas(), 1f, none)
        assertEquals(1, car.lane)
    }

    @Test fun touchingAnAmbulanceDoesNotSpeedThePlayerUp() {
        val e = engine()
        e.player.speed = 10f
        vehicle(e, TrafficType.Ambulance, 1, e.player.y, 21f)
        e.step(gas(), 1f, none)
        assertEquals(1, e.stats.crashes)
        assertTrue(e.player.speed <= 10.2f, "speed ${e.player.speed}")
    }
}
