package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ZoneTest {
    @Test fun zonesComeInOrder() {
        assertEquals(Zone.City, ZoneMap.zoneAt(0f))
        assertEquals(Zone.Village, ZoneMap.zoneAt(700f))
        assertEquals(Zone.Jungle, ZoneMap.zoneAt(1400f))
        assertEquals(Zone.Bridge, ZoneMap.zoneAt(2000f))
        assertEquals(Zone.Hills, ZoneMap.zoneAt(2300f))
        assertEquals(Zone.City, ZoneMap.zoneAt(ZoneMap.CYCLE_M + 10f))
    }

    @Test fun roadNarrowsSmoothly() {
        assertEquals(0f, ZoneMap.narrowAt(1000f))
        val mid = ZoneMap.narrowAt(1315f)
        assertTrue(mid > 0f && mid < 1f, "ramping: $mid")
        assertEquals(1f, ZoneMap.narrowAt(1500f))
        assertEquals(0f, ZoneMap.narrowAt(1800f), "wide again before the bridge")
        assertEquals(1f, ZoneMap.narrowAt(2000f))
        assertEquals(0f, ZoneMap.narrowAt(2300f))
        // No jumps: consecutive samples stay close.
        var prev = 0f
        var d = 1200f
        while (d < 2300f) { val n = ZoneMap.narrowAt(d); assertTrue(kotlin.math.abs(n - prev) < 0.05f); prev = n; d += 0.5f }
    }

    @Test fun narrowingAlternatesBetweenTheSides() {
        val sides = mutableListOf<Side>()
        var last: Narrowing? = null
        for (d in 0..(ZoneMap.CYCLE_M * 3).toInt()) {
            val n = ZoneMap.narrowingAt(d.toFloat())
            if (n != null && n != last) sides += n.side
            last = n
        }
        assertEquals(List(3) { listOf(Side.Right, Side.Left) }.flatten(), sides)
    }

    @Test fun aMiddleLaneIsNeverSqueezedFromBothSides() {
        // While one lane is closed, the alert for the next one must not be showing yet.
        for (d in 0..ZoneMap.CYCLE_M.toInt()) {
            if (ZoneMap.narrowingAt(d.toFloat()) != null) assertNull(ZoneMap.narrowAheadMeters(d.toFloat()), "at $d m")
        }
    }

    @Test fun leftLaneClosesOnTheBridge() {
        val e = GameEngine(500f, 900f, Random(2))
        val car = TrafficCar(e.laneCenter(0), 100f, 0, TrafficType.Car, GC.P_W, GC.P_H, 3f, 0, 0f)
        e.addTraffic(car)
        e.setDistance(2000f)
        repeat(60) { e.step(GameInput().apply { accelerate = true; left = true }, 1f, object : GameEvents {}) }
        assertEquals(1, car.lane, "traffic merges to the right")
        assertEquals(e.laneCenter(1) - GC.LANE_W / 2, e.roadLeft, 0.01f)
        assertEquals(e.laneCenter(2) + GC.LANE_W / 2, e.roadRight, 0.01f)
        assertTrue(e.player.x - e.player.w / 2 >= e.roadLeft - 0.01f)
        assertTrue(e.traffic.all { it.lane in 1..2 })
    }

    @Test fun nearMissBonusDoesNotMoveTheRoad() {
        val e = GameEngine(500f, 900f, Random(2))
        e.setDistance(1290f)
        val before = e.zone
        e.stats.nearMissBonus += GC.NM_BONUS
        e.setDistance(1290f + GC.NM_BONUS)
        assertEquals(before, e.zone)
        assertEquals(1290f, e.roadPosition, 0.01f)
    }

    @Test fun zoneBordersScrollDownTheScreen() {
        val e = GameEngine(500f, 900f, Random(2))
        e.setDistance(1890f) // 10 m before the bridge
        val border = ZoneMap.bordersBetween(1890f, 1950f).single()
        assertEquals(ZoneBorder(1900f, Zone.Jungle, Zone.Bridge), border)
        val y = e.yAtDistance(border.at)
        assertTrue(y < e.player.y, "the bridge starts ahead of the player")
        assertEquals(Zone.Bridge, e.zoneAtY(y - 10)); assertEquals(Zone.Jungle, e.zoneAtY(y + 10))
        e.setDistance(1895f)
        assertEquals(y + 5f / GC.DIST_MULT, e.yAtDistance(border.at), 0.1f, "moves with the road")
    }

    @Test fun bordersContinueIntoTheNextCycle() {
        assertEquals(listOf(ZoneBorder(ZoneMap.CYCLE_M, Zone.Hills, Zone.City)), ZoneMap.bordersBetween(ZoneMap.CYCLE_M - 5, ZoneMap.CYCLE_M + 5))
        assertEquals(Zone.City, GameEngine(500f, 900f).zoneAtY(900f), "road behind the start line")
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
            assertEquals(lvl.maxSpeed, e.player.speed, 0.3f)
        }
    }
}
