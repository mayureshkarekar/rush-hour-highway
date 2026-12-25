package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ZoneTest {
    @Test fun sceneChangesEveryThreeAndAHalfKilometres() {
        val order = listOf(Zone.City, Zone.Village, Zone.Jungle, Zone.Bridge, Zone.Hills)
        for (i in 0..9) {
            assertEquals(order[i % 5], ZoneMap.zoneAt(i * 3_500f), "start of scene $i")
            assertEquals(order[i % 5], ZoneMap.zoneAt(i * 3_500f + 3_499f), "end of scene $i")
        }
    }

    @Test fun aRouteCanHaveOtherScenes() {
        val route = listOf(Zone.Desert) + ZoneMap.ORDER
        assertEquals(Zone.Desert, ZoneMap.zoneAt(100f, route))
        assertEquals(Zone.City, ZoneMap.zoneAt(3_600f, route))
        assertEquals(Zone.Hills, ZoneMap.zoneAt(17_600f, route))
        assertEquals(Zone.Desert, ZoneMap.zoneAt(21_100f, route), "starts over")
        assertEquals(Phase(Zone.Desert, Zone.City, 0.5f), ZoneMap.phaseAt(3_470f, route))
        val e = GameEngine(571f, 1270f, Random(1), route = route)
        assertEquals(Zone.Desert, e.zone)
        for (n in ZoneMap.NARROWINGS) assertEquals(ZoneMap.phaseAt(n.start, route), ZoneMap.phaseAt(n.end, route), "$n")
    }

    @Test fun roadNarrowsSmoothly() {
        assertEquals(0f, ZoneMap.narrowAt(1000f))
        val mid = ZoneMap.narrowAt(1315f)
        assertTrue(mid > 0f && mid < 1f, "ramping: $mid")
        assertEquals(1f, ZoneMap.narrowAt(1500f))
        assertEquals(0f, ZoneMap.narrowAt(1800f), "wide again")
        // No jumps: consecutive samples stay close.
        var prev = 0f
        var d = 1200f
        while (d < 4000f) { val n = ZoneMap.narrowAt(d); assertTrue(kotlin.math.abs(n - prev) < 0.05f); prev = n; d += 0.5f }
    }

    @Test fun narrowStretchesKeepClearOfSceneChanges() {
        for (n in ZoneMap.NARROWINGS) assertEquals(ZoneMap.phaseAt(n.start), ZoneMap.phaseAt(n.end), "$n")
    }

    @Test fun narrowingAlternatesBetweenTheSides() {
        val sides = mutableListOf<Side>()
        var last: Narrowing? = null
        for (d in 0..(ZoneMap.CYCLE_M * 3).toInt()) {
            val n = ZoneMap.narrowingAt(d.toFloat())
            if (n != null && n != last) sides += n.side
            last = n
        }
        assertTrue(sides.size >= 25, "stretches keep coming: ${sides.size}")
        assertEquals(List(sides.size) { if (it % 2 == 0) Side.Right else Side.Left }, sides)
    }

    @Test fun aMiddleLaneIsNeverSqueezedFromBothSides() {
        // While one lane is closed, the alert for the next one must not be showing yet.
        for (d in 0..ZoneMap.CYCLE_M.toInt()) {
            if (ZoneMap.narrowingAt(d.toFloat()) != null) assertNull(ZoneMap.narrowAheadMeters(d.toFloat()), "at $d m")
        }
    }

    @Test fun leftLaneClosesOnEverySecondStretch() {
        val e = GameEngine(500f, 900f, Random(2))
        val car = TrafficCar(e.laneCenter(0), 100f, 0, TrafficType.Car, GC.P_W, GC.P_H, 3f, 0, 0f)
        e.addTraffic(car)
        e.setDistance(3150f)
        repeat(60) { e.step(GameInput().apply { accelerate = true; left = true }, 1f, object : GameEvents {}) }
        assertEquals(1, car.lane, "traffic merges to the right")
        assertEquals(e.laneCenter(1) - GC.LANE_W / 2, e.roadLeft, 0.01f)
        assertEquals(e.laneCenter(2) + GC.LANE_W / 2, e.roadRight, 0.01f)
        assertTrue(e.player.x - e.player.w / 2 >= e.roadLeft - 0.01f)
        assertTrue(e.traffic.all { it.lane in 1..2 })
    }

    @Test fun nearMissBonusDoesNotMoveTheRoad() {
        val e = GameEngine(500f, 900f, Random(2))
        e.setDistance(3490f)
        val before = e.zone
        e.stats.nearMissBonus += GC.NM_BONUS
        e.setDistance(3490f + GC.NM_BONUS)
        assertEquals(before, e.zone)
        assertEquals(3490f, e.roadPosition, 0.01f)
    }

    @Test fun reachingAScenePaysOnce() {
        val e = GameEngine(500f, 900f, Random(2))
        val reached = mutableListOf<Zone>()
        val ev = object : GameEvents { override fun onSceneReached(zone: Zone) { reached += zone } }
        e.setDistance(3499f)
        e.player.speed = 10f
        val before = e.stats.coins
        repeat(20) { e.coins.clear(); e.step(GameInput().apply { accelerate = true }, 1f, ev) }
        assertEquals(listOf(Zone.Village), reached)
        assertEquals(GC.SCENE_COINS, e.stats.coins - before)
    }

    @Test fun theFirstSceneIsNotAnnounced() {
        val e = GameEngine(500f, 900f, Random(2))
        var reached = 0
        repeat(60) { e.step(GameInput().apply { accelerate = true }, 1f, object : GameEvents { override fun onSceneReached(zone: Zone) { reached++ } }) }
        assertEquals(0, reached)
    }

    @Test fun alertBeforeNarrowing() {
        assertNull(ZoneMap.narrowAheadMeters(1000f))
        assertNotNull(ZoneMap.narrowAheadMeters(1200f))
        var fired = 0
        val e = GameEngine(500f, 900f, Random(1))
        e.setDistance(1050f)
        val ev = object : GameEvents { override fun onNarrowAhead() { fired++ } }
        repeat(600) { e.step(GameInput().apply { accelerate = true }, 1f, ev) }
        assertEquals(1, fired)
    }

    @Test fun trafficMergesAndPlayerStaysOnNarrowRoad() {
        val e = GameEngine(500f, 900f, Random(2))
        e.addTraffic(TrafficCar(e.laneCenter(2), 100f, 2, TrafficType.Car, GC.P_W, GC.P_H, 3f, 0, 0f))
        e.setDistance(1400f)
        repeat(120) { e.step(GameInput().apply { accelerate = true; right = true }, 1f, object : GameEvents {}) }
        assertEquals(2, e.activeLanes)
        e.traffic.forEach { assertTrue(it.lane < 2) }
        assertTrue(e.player.x + e.player.w / 2 <= e.roadRight + 0.01f)
        assertTrue(e.roadW < GC.ROAD_W)
    }

}

class DifficultyTest {
    @Test fun topSpeedFollowsDifficulty() {
        for (lvl in Difficulty.entries) {
            val e = GameEngine(500f, 900f, Random(4), lvl)
            repeat(1200) { e.traffic.clear(); e.step(GameInput().apply { accelerate = true }, 1f, object : GameEvents {}) }
            assertEquals(e.player.maxSpeed, e.player.speed, 0.3f)
            assertTrue(e.player.speed in lvl.maxSpeed..lvl.maxSpeed * 1.1f, "$lvl: ${e.player.speed}")
        }
    }
}
