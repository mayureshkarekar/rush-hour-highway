package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pins current engine behaviour (speed, crashes, packs, near misses, traffic, resize)
 * so the clean-architecture refactor cannot change gameplay silently.
 */
class GameEngineBehaviourTest {
    private val none = object : GameEvents {}
    private fun engine(level: Difficulty = Difficulty.Normal) = GameEngine(500f, 900f, Random(1), level)
    private fun gas() = GameInput().apply { accelerate = true }
    private fun car(x: Float, y: Float, speed: Float, lane: Int = 1) =
        TrafficCar(x, y, lane, TrafficType.Car, GC.P_W, GC.P_H, speed, 0, 0f)

    // --- Speed ---

    @Test fun brakingSlowsThreeTimesAcceleration() {
        val e = engine(); e.player.speed = 10f
        e.step(GameInput().apply { brake = true }, 1f, none)
        assertEquals(10f - GC.ACC * GC.BRAKE_MULT, e.player.speed, 0.001f)
    }

    @Test fun brakingStopsAtZero() {
        val e = engine(); e.player.speed = 0.1f
        e.step(GameInput().apply { brake = true }, 1f, none)
        assertEquals(0f, e.player.speed)
    }

    @Test fun coastingSlowsButNotBelowCoastMin() {
        val e = engine(); e.player.speed = 10f
        e.step(GameInput(), 1f, none)
        assertEquals(10f - GC.DECEL, e.player.speed, 0.001f)

        e.player.speed = GC.COAST_MIN
        e.step(GameInput(), 1f, none)
        assertEquals(GC.COAST_MIN, e.player.speed)
    }

    @Test fun accelerationStopsAtMaxSpeed() {
        val e = engine(); e.player.speed = GC.BASE_MAX_SPEED
        e.step(gas(), 1f, none)
        assertEquals(GC.BASE_MAX_SPEED, e.player.speed)
    }

    @Test fun overMaxSpeedEasesDown() {
        val e = engine(); e.player.speed = 20f
        e.step(gas(), 1f, none)
        assertEquals(20f - GC.OVER_MAX_CLAMP, e.player.speed, 0.001f)
    }

    @Test fun largeFrameGapIsClampedToMaxDt() {
        val e = engine(); e.player.speed = GC.BASE_MAX_SPEED
        e.step(gas(), 10f, none)
        assertEquals(GC.BASE_MAX_SPEED * GC.DIST_MULT * GC.MAX_DT, e.distance, 0.001f)
    }

    @Test fun difficultyLevelSetsMaxSpeed() {
        assertEquals(Difficulty.Easy.maxSpeed, engine(Difficulty.Easy).player.maxSpeed)
        assertEquals(Difficulty.Hard.maxSpeed, engine(Difficulty.Hard).player.maxSpeed)
    }

    // --- Nitro ---

    @Test fun nitroUnlocksAfterRefillingToThreshold() {
        val e = engine()
        e.player.nitro = 0f; e.player.nitroLock = true
        var frames = 0
        while (e.player.nitroLock && frames < 1000) { e.step(gas(), 1f, none); frames++ }
        assertFalse(e.player.nitroLock)
        assertTrue(kotlin.math.abs(frames - 167) <= 2, "25 / 0.15 per frame ≈ 167, got $frames")
    }

    // --- Crashes ---

    @Test fun slowCrashDealsMinimumDamage() {
        val e = engine(); e.player.speed = 3.5f
        e.addTraffic(car(e.player.x, e.player.y, 3f))
        e.step(GameInput(), 1f, none)
        assertEquals(GC.MAX_HEALTH - GC.MIN_DAMAGE, e.player.health, 0.001f)
        assertEquals(1, e.stats.crashes)
    }

    @Test fun hardModeMultipliesDamage() {
        val e = engine(Difficulty.Hard); e.player.speed = 16f
        e.addTraffic(car(e.player.x, e.player.y, 3f))
        e.step(gas(), 1f, none) // speed 16.1 → floor(13.1 * 2) = 26 → × 1.3
        assertEquals(GC.MAX_HEALTH - 26f * 1.3f, e.player.health, 0.01f)
    }

    @Test fun lethalCrashEndsRunOnce() {
        val e = engine(); e.player.speed = 16f; e.player.health = 5f
        var gameOvers = 0
        val ev = object : GameEvents { override fun onGameOver() { gameOvers++ } }
        e.addTraffic(car(e.player.x, e.player.y, 3f))
        e.step(gas(), 1f, ev)
        assertTrue(e.isGameOver)
        assertEquals(0f, e.player.health)
        assertEquals(1, gameOvers)

        val distance = e.distance
        e.step(gas(), 1f, ev)
        assertEquals(distance, e.distance, "no simulation after game over")
        assertEquals(1, gameOvers)
    }

    // --- Reposition after repeated crashes ---

    private class Repositions : GameEvents { var count = 0; override fun onReposition() { count++ } }

    /** One crash into a car placed on the player, then the road is cleared again. */
    private fun GameEngine.crashOnce(ev: GameEvents) {
        player.invuln = 0f
        addTraffic(car(player.x, player.y, 3f))
        step(GameInput(), 1f, ev)
        traffic.clear()
    }

    @Test fun threeQuickCrashesMoveThePlayerToAClearLane() {
        val e = engine() // player starts in lane 1
        val ev = Repositions()
        e.crashOnce(ev); e.crashOnce(ev)
        assertEquals(0, ev.count)
        // Lanes 0 and 1 are busy just ahead; lane 2 is free.
        e.addTraffic(car(e.laneCenter(0), e.player.y - 200f, 3f, lane = 0))
        e.addTraffic(car(e.laneCenter(1), e.player.y - 200f, 3f, lane = 1))
        e.player.invuln = 0f
        e.addTraffic(car(e.player.x, e.player.y, 3f))
        e.step(GameInput(), 1f, ev)

        assertEquals(1, ev.count)
        assertEquals(e.laneCenter(2), e.player.x)
        assertEquals(GC.REPOSITION_INVULN_FRAMES, e.player.invuln)
        assertTrue(e.traffic.none { overlapsPadded(e.player, it, GC.REPOSITION_CLEAR_PAD) }, "space around the car is cleared")
    }

    @Test fun repositionClearsTrafficAroundTheNewSpot() {
        val e = engine() // player starts in lane 1
        val ev = Repositions()
        e.crashOnce(ev); e.crashOnce(ev)
        // Every lane has a car right ahead, so the car has to land next to one.
        val ahead = List(GC.LANES) { lane -> car(e.laneCenter(lane), e.player.y - 90f, 3f, lane).also { e.addTraffic(it) } }
        e.player.invuln = 0f
        e.addTraffic(car(e.player.x, e.player.y, 3f))
        e.step(GameInput(), 1f, ev)

        assertEquals(1, ev.count)
        val landedIn = (0 until GC.LANES).first { e.laneCenter(it) == e.player.x }
        assertFalse(ahead[landedIn] in e.traffic, "the car in the way is removed")
        assertTrue(e.traffic.none { overlapsPadded(e.player, it, GC.REPOSITION_CLEAR_PAD) })
    }

    @Test fun spreadOutCrashesDoNotReposition() {
        val e = engine()
        val ev = Repositions()
        repeat(3) {
            e.crashOnce(ev)
            repeat((GC.CRASH_STREAK_WINDOW_S * 60).toInt() + 1) { e.traffic.clear(); e.step(GameInput(), 1f, ev) }
        }
        assertEquals(0, ev.count)
    }

    @Test fun crashCountStartsOverAfterReposition() {
        val e = engine()
        val ev = Repositions()
        repeat(3) { e.crashOnce(ev) }
        assertEquals(1, ev.count)
        e.crashOnce(ev); e.crashOnce(ev)
        assertEquals(1, ev.count, "needs three new crashes")
    }

    // --- Health packs ---

    private fun healAt(health: Float): Pair<Int, HealKind> {
        val e = engine(); e.player.health = health
        var result: Pair<Int, HealKind>? = null
        val ev = object : GameEvents { override fun onHeal(amount: Int, kind: HealKind) { result = amount to kind } }
        e.packs += HealthPack(e.player.x, e.player.y)
        e.step(gas(), 1f, ev)
        assertTrue(e.packs.isEmpty(), "pack is consumed")
        assertEquals(1, e.stats.healthPacks)
        return result!!
    }

    @Test fun packHealsPartially() = assertEquals(50 to HealKind.Partial, healAt(30f))
    @Test fun packRecoversToFull() = assertEquals(30 to HealKind.Recovered, healAt(70f))
    @Test fun packAtFullHealthHealsNothing() = assertEquals(0 to HealKind.Full, healAt(100f))

    // --- Near misses ---

    /**
     * Drives with one other car on the road, which starts [gap] px straight ahead and [side] px to the right, in the middle of its lane;
     * [steer] gives the direction (-1, 0, 1) for each frame.
     */
    private fun GameEngine.driveWith(gap: Float, side: Float = 0f, frames: Int = 60, ev: GameEvents = none, steer: (Int, TrafficCar) -> Int): TrafficCar {
        player.x = laneCenter(1) - side
        val other = car(laneCenter(1), player.y - GC.P_H - gap, 3f)
        traffic.clear(); addTraffic(other)
        for (f in 0 until frames) {
            traffic.retainAll { it === other }; obstacles.clear(); coins.clear()
            player.speed = 10f
            val dir = steer(f, other)
            step(GameInput().apply { left = dir < 0; right = dir > 0 }, 1f, ev)
        }
        return other
    }

    /** Swerves out from right behind a car and past it; stops at the reward. */
    private fun GameEngine.cutPast() {
        player.x = laneCenter(1)
        val before = stats.nearMisses
        val other = car(player.x, player.y - GC.P_H - 70f, 3f)
        traffic.clear(); addTraffic(other)
        var f = 0
        while (stats.nearMisses == before && f++ < 60) {
            traffic.retainAll { it === other }; obstacles.clear(); coins.clear()
            player.speed = 10f
            step(GameInput().apply { right = f < 9 }, 1f, none)
        }
        traffic.clear()
        assertEquals(before + 1, stats.nearMisses)
        assertEquals(0, stats.crashes)
    }

    @Test fun lateSwerveIsANearMissOnce() {
        val e = engine()
        var bonuses = 0f
        val ev = object : GameEvents { override fun onNearMiss(bonus: Float) { bonuses += bonus } }
        val road = e.roadPosition
        e.driveWith(gap = 70f, ev = ev) { f, _ -> if (f < 8) 1 else if (f in 30..36) -1 else 0 }
        assertEquals(1, e.stats.nearMisses, "swerving back doesn't count the same car again")
        assertEquals(GC.NM_BONUS, bonuses)
        assertEquals(e.roadPosition + GC.NM_BONUS, e.distance, 0.01f)
        assertTrue(e.roadPosition > road)
        assertEquals(1, e.stats.coins)
    }

    @Test fun cuttingInCloseAfterOvertakingIsANearMiss() {
        val e = engine()
        e.driveWith(gap = -30f, side = GC.P_W + 12f) { _, other -> if (other.y - e.player.y > GC.P_H && e.player.x < other.x) 1 else 0 }
        assertEquals(1, e.stats.nearMisses)
        assertEquals(0, e.stats.crashes)
    }

    @Test fun stayingBesideOtherCarsIsNoNearMiss() {
        for (side in listOf(2f, 10f, 30f)) {
            val e = engine()
            e.driveWith(gap = 100f, side = GC.P_W + side) { _, _ -> 0 }
            assertEquals(0, e.stats.nearMisses, "passing straight, $side px apart")
            assertEquals(0, e.stats.coins)
            assertEquals(0, e.stats.crashes)
        }
    }

    @Test fun wigglingBesideACarIsNoNearMiss() {
        val e = engine()
        e.driveWith(gap = 150f, side = GC.P_W - 3f) { f, other -> if (e.player.y - other.y > GC.P_H + 60f) 0 else if (f % 4 < 3) -1 else 1 }
        assertEquals(0, e.stats.nearMisses, "never really in its way")
        assertEquals(0, e.stats.crashes)
    }

    @Test fun earlyLaneChangeIsNoNearMiss() {
        val e = engine()
        e.driveWith(gap = 220f) { f, _ -> if (f < 24) 1 else 0 }
        assertEquals(0, e.stats.nearMisses)
    }

    @Test fun aCarChangingLanesByItselfIsNoNearMiss() {
        val e = engine()
        e.driveWith(gap = 70f) { _, other -> other.x += 6f; other.targetX = other.x; 0 }
        assertEquals(0, e.stats.nearMisses)
        assertEquals(0, e.stats.crashes)
    }

    @Test fun quickNearMissesBuildAComboThatPaysCoins() {
        val e = engine()
        for (n in 1..GC.COMBO_MAX + 2) {
            val before = e.stats.coins
            e.cutPast()
            assertEquals(minOf(n, GC.COMBO_MAX), e.combo)
            assertEquals(minOf(n, GC.COMBO_MAX), e.stats.coins - before, "near miss $n")
        }
    }

    @Test fun comboEndsAfterAPause() {
        val e = engine()
        e.cutPast(); e.cutPast()
        repeat((GC.COMBO_S * 60).toInt() - 2) { e.traffic.clear(); e.coins.clear(); e.step(GameInput(), 1f, none) }
        assertEquals(2, e.combo)
        repeat(3) { e.traffic.clear(); e.step(GameInput(), 1f, none) }
        assertEquals(0, e.combo)
        e.cutPast()
        assertEquals(1, e.combo)
    }

    @Test fun crashEndsTheCombo() {
        val e = engine()
        e.cutPast(); e.cutPast()
        e.crashOnce(none)
        assertEquals(0, e.combo)
    }

    // --- Traffic ---

    @Test fun overlappingTrafficIsSeparatedAndSlowed() {
        val e = engine()
        val lane = e.laneCenter(1)
        val ahead = car(lane, 100f, 2f)
        val behind = car(lane, 120f, 6f)
        e.addTraffic(ahead); e.addTraffic(behind)
        e.step(GameInput(), 1f, none)
        assertEquals(GC.P_H + GC.MIN_CAR_GAP, behind.y - ahead.y, 0.001f)
        assertTrue(behind.speed <= 2f, "car behind slows to open the gap")
    }

    // --- Overtaking trucks ---

    private fun truck(lane: Int, y: Float, e: GameEngine) =
        TrafficCar(e.laneCenter(lane), y, lane, TrafficType.Truck, TrafficType.Truck.w, TrafficType.Truck.h, 2f, 0, 0f)

    /** A car just behind a truck, close enough that it wants to overtake. */
    private fun carBehind(t: TrafficCar, e: GameEngine, speed: Float = 5f) =
        car(e.laneCenter(t.lane), t.y + (TrafficType.Truck.h + GC.P_H) / 2 + 40f, speed, lane = t.lane)

    @Test fun carOvertakesTruckOnTheLeft() {
        val e = engine()
        val truck = truck(2, 200f, e); val car = carBehind(truck, e)
        e.addTraffic(truck); e.addTraffic(car)
        e.step(GameInput(), 1f, none)
        assertEquals(1, car.lane)
        assertEquals(5f, car.speed, "keeps its speed instead of queueing behind the truck")
    }

    @Test fun carOvertakesOnTheRightFromTheLeftLane() {
        val e = engine()
        val truck = truck(0, 200f, e); val car = carBehind(truck, e)
        e.addTraffic(truck); e.addTraffic(car)
        e.step(GameInput(), 1f, none)
        assertEquals(1, car.lane)
    }

    @Test fun carWaitsWhenTheOtherLaneIsBusy() {
        val e = engine()
        val truck = truck(2, 200f, e); val car = carBehind(truck, e)
        val beside = car(e.laneCenter(1), car.y, 5f, lane = 1)
        e.addTraffic(truck); e.addTraffic(car); e.addTraffic(beside)
        e.step(GameInput(), 1f, none)
        assertEquals(2, car.lane)
    }

    @Test fun carDoesNotCutIntoThePlayersLane() {
        val e = engine() // player is in lane 1
        val truck = truck(0, e.player.y - 120f, e)
        val car = car(e.laneCenter(0), e.player.y, 5f, lane = 0)
        e.addTraffic(truck); e.addTraffic(car)
        e.step(GameInput(), 1f, none)
        assertEquals(0, car.lane)
    }

    @Test fun carIgnoresDistantTruck() {
        val e = engine()
        val truck = truck(2, 100f, e)
        val car = car(e.laneCenter(2), 500f, 5f, lane = 2)
        e.addTraffic(truck); e.addTraffic(car)
        e.step(GameInput(), 1f, none)
        assertEquals(2, car.lane)
    }

    @Test fun carOvertakesEverySlowVehicle() {
        for (type in listOf(TrafficType.Truck, TrafficType.Bus, TrafficType.Tractor)) {
            val e = engine()
            val slow = TrafficCar(e.laneCenter(2), 200f, 2, type, type.w, type.h, 2f, 0, 0f)
            val car = car(e.laneCenter(2), 200f + (type.h + GC.P_H) / 2 + 40f, 5f, lane = 2)
            e.addTraffic(slow); e.addTraffic(car)
            e.step(GameInput(), 1f, none)
            assertEquals(1, car.lane, "$type")
        }
    }

    @Test fun trucksDoNotOvertake() {
        val e = engine()
        val slow = truck(2, 200f, e).apply { speed = 1f }
        val fast = truck(2, 200f + TrafficType.Truck.h + 30f, e)
        e.addTraffic(slow); e.addTraffic(fast)
        e.step(GameInput(), 1f, none)
        assertEquals(2, fast.lane)
    }

    @Test fun trafficLeavingTheScreenIsRemoved() {
        val e = engine()
        val leaving = car(e.laneCenter(0), 900f + GC.T_OFF_BOTTOM - 1f, 3f, lane = 0)
        e.addTraffic(leaving)
        e.step(GameInput(), 1f, none) // moves down ~7 px, past the bottom limit
        assertFalse(leaving in e.traffic)
    }

    @Test fun noTrafficForTheFirstFourSeconds() {
        val e = engine()
        repeat(179) { e.step(gas(), 1f, none) } // just under 3 s at 60fps
        assertTrue(e.traffic.isEmpty(), "road stays clear at the start")
        repeat(600) { e.step(gas(), 1f, none) }
        assertTrue(e.traffic.isNotEmpty() || e.stats.crashes > 0, "traffic arrives afterwards")
    }

    @Test fun difficultyGrowsWithDistance() {
        val e = engine()
        e.setDistance(500f)
        e.step(gas(), 1f, none)
        assertEquals(1f + 500f / GC.DIFF_DIVISOR, e.difficulty, 0.001f)
    }

    // --- Road narrowing ---

    @Test fun narrowAlertFiresOncePerNarrowing() {
        val e = engine()
        var alerts = 0
        val ev = object : GameEvents { override fun onNarrowAhead() { alerts++ } }
        e.setDistance(1150f) // 150 m before the first narrow stretch
        e.step(gas(), 1f, ev)
        e.step(gas(), 1f, ev)
        assertEquals(1, alerts)
        assertEquals(2, e.activeLanes, "right lane closes during the alert")

        e.setDistance(0f)
        e.step(gas(), 1f, ev)
        e.setDistance(1150f)
        e.step(gas(), 1f, ev)
        assertEquals(2, alerts, "alert re-arms after leaving the warning zone")
    }

    @Test fun threeLanesOutsideNarrowZones() {
        assertEquals(GC.LANES, engine().activeLanes)
    }

    // --- Resize ---

    @Test fun resizeKeepsPlayerOnTheRoad() {
        val e = engine()
        val x = e.player.x
        e.resize(600f, 1000f)
        assertEquals(x + 50f, e.player.x)
        assertEquals(1000f * GC.START_Y_RATIO, e.player.y)
        assertEquals((600f - GC.ROAD_W) / 2, e.roadLeft)
    }

    @Test fun touchingAFasterVehicleDoesNotSpeedThePlayerUp() {
        val e = GameEngine(571f, 1270f, Random(1))
        e.player.speed = 5f
        e.addTraffic(TrafficCar(e.player.x, e.player.y, 1, TrafficType.Weaver, GC.P_W, GC.P_H, 12f, 0, 100f))
        e.step(GameInput().apply { accelerate = true }, 1f, object : GameEvents {})
        assertEquals(1, e.stats.crashes)
        assertTrue(e.player.speed <= 5.2f, "speed ${e.player.speed}")
    }
}
