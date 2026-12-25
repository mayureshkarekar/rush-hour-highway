package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.GameMode
import com.rushhour.highway.domain.model.RunEnd
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModesTest {
    private class Events : GameEvents {
        val seconds = mutableListOf<Int>()
        var fuel = 0; var low = 0; var over = 0
        override fun onCheckpoint(seconds: Int) { this.seconds += seconds }
        override fun onFuel() { fuel++ }
        override fun onFuelLow() { low++ }
        override fun onGameOver() { over++ }
    }
    private val events = Events()

    private fun engine(mode: GameMode, seed: Int = 1) = GameEngine(571f, 1270f, Random(seed), mode = mode)

    /** Drives [seconds] without traffic or obstacles in the way. */
    private fun GameEngine.drive(seconds: Float, nitro: Boolean = false) {
        val input = GameInput().apply { accelerate = true; this.nitro = nitro }
        repeat((seconds * 60).toInt()) { traffic.clear(); obstacles.clear(); step(input, 1f, events) }
    }

    @Test fun classicHasNoClockFuelOrRival() {
        val e = engine(GameMode.Classic)
        assertNull(e.clock); assertNull(e.tank); assertNull(e.rival)
    }

    // --- Time Attack ---

    @Test fun theClockWaitsForTheCountdownThenEndsTheRun() {
        val e = engine(GameMode.TimeAttack)
        e.drive(GC.TRAFFIC_START_DELAY_S - 0.1f)
        assertEquals(ModeConfig.TIME_START_S, e.clock!!.secondsLeft)
        val brake = GameInput().apply { brake = true }
        repeat(60 * 60) { e.traffic.clear(); e.step(brake, 1f, events) }
        assertEquals(RunEnd.TimeUp, e.end)
        assertEquals(1, events.over)
    }

    @Test fun checkpointsAddLessAndLessTime() {
        val clock = TimeAttackClock(10f)
        assertNull(clock.step(1f, ModeConfig.CHECKPOINT_EVERY_M - 1))
        assertEquals(ModeConfig.CHECKPOINT_S, clock.step(1f, ModeConfig.CHECKPOINT_EVERY_M))
        assertEquals(8f + ModeConfig.CHECKPOINT_S, clock.secondsLeft)
        assertEquals(ModeConfig.CHECKPOINT_S - ModeConfig.CHECKPOINT_LESS_S, clock.nextBonus)
        assertNull(clock.step(1f, ModeConfig.CHECKPOINT_EVERY_M + 1), "only once")
        assertEquals(ModeConfig.CHECKPOINT_MIN_S, TimeAttackClock(1f, 100).nextBonus)
    }

    @Test fun aRunPassesCheckpoints() {
        val e = engine(GameMode.TimeAttack)
        e.drive(35f)
        assertEquals(listOf(16, 15), events.seconds)
    }

    // --- Fuel Run ---

    @Test fun nitroBurnsMoreFuelAndLowFuelWarnsOnce() {
        val plain = FuelTank(); val boosted = FuelTank()
        plain.burn(5f, nitro = false); boosted.burn(5f, nitro = true)
        assertTrue(boosted.level < plain.level)
        val warnings = List(100) { plain.burn(0.5f, nitro = false) }.count { it }
        assertEquals(1, warnings)
        assertTrue(plain.isEmpty)
    }

    @Test fun anEmptyTankEndsTheRun() {
        val e = engine(GameMode.FuelRun)
        repeat(60 * 50) { e.tank!!.cans.clear(); e.traffic.clear(); e.obstacles.clear(); e.step(GameInput().apply { accelerate = true }, 1f, events) }
        assertEquals(RunEnd.OutOfFuel, e.end)
        assertEquals(1, events.low)
    }

    @Test fun drivingOverACanRefills() {
        val e = engine(GameMode.FuelRun)
        e.drive(8f)
        e.tank!!.cans.clear()
        e.tank!!.burn(10f, nitro = false)
        val before = e.tank!!.level
        val picked = events.fuel
        e.tank!!.cans += FuelCan(e.player.x, e.player.y)
        e.drive(1 / 60f)
        assertEquals(picked + 1, events.fuel)
        assertTrue(e.tank!!.level > before + ModeConfig.CAN_FUEL * 0.5f)
        assertTrue(e.tank!!.cans.isEmpty())
    }

    @Test fun everyCrashCostsTimeOrFuel() {
        for (mode in GameMode.entries) {
            val e = engine(mode)
            e.drive(4f)
            val time = e.clock?.secondsLeft; val fuel = e.tank?.level
            e.obstacles += Obstacle(e.player.x, e.player.y, ObstacleType.Cones)
            e.step(GameInput(), 1f, events)
            assertEquals(1, e.stats.crashes, mode.name)
            assertTrue(e.player.health < GC.MAX_HEALTH, "health goes down as well")
            time?.let { assertEquals(it - ModeConfig.CRASH_S, e.clock!!.secondsLeft, 0.05f) }
            fuel?.let { assertEquals(it - ModeConfig.CRASH_FUEL, e.tank!!.level, 0.1f) }
        }
    }

    @Test fun aCrashCanUseUpTheLastSecondsOrFuel() {
        for ((mode, end) in listOf(GameMode.TimeAttack to RunEnd.TimeUp, GameMode.FuelRun to RunEnd.OutOfFuel)) {
            val e = engine(mode)
            e.drive(4f)
            e.clock?.let { it.lose(it.secondsLeft - 1) }
            e.tank?.let { it.lose(it.level - 1) }
            e.obstacles += Obstacle(e.player.x, e.player.y, ObstacleType.Cones)
            e.step(GameInput(), 1f, events)
            assertEquals(end, e.end)
        }
    }

    // --- Rival Race ---

    @Test fun theFirstToTheFinishWins() {
        val won = engine(GameMode.RivalRace)
        won.setDistance(ModeConfig.RACE_M - 5); won.drive(2f)
        assertEquals(RunEnd.Won, won.end)
        assertEquals(ModeConfig.WIN_COINS, won.stats.coins)
        val lost = engine(GameMode.RivalRace)
        lost.rival!!.position = ModeConfig.RACE_M - 5; lost.drive(2f)
        assertEquals(RunEnd.Lost, lost.end)
    }

    @Test fun theRivalKeepsClearOfTrafficAndRoadEdges() {
        var inSight = 0
        for (seed in 1..12) {
            val e = engine(GameMode.RivalRace, seed)
            val input = GameInput(); val bot = CarefulBot(e)
            var frame = 0
            while (!e.isGameOver) {
                if (frame++ % 15 == 0) bot.decide()
                bot.steer(input)
                e.player.health = GC.MAX_HEALTH
                e.step(input, 1f, events)
                val r = e.rival!!
                if (r.y < 0 || r.y > e.worldH) continue
                inSight++
                assertTrue(r.x - r.w / 2 >= e.roadLeftAt(r.y) - 25 && r.x + r.w / 2 <= e.roadRightAt(r.y) + 25, "seed $seed: off the road at ${e.roadPosition}")
                if (e.traffic.any { overlaps(it, r) }) through++
            }
        }
        println("RIVAL in sight $inSight frames, in traffic $through")
        assertTrue(through < inSight * 0.02f, "$through of $inSight")
    }
    private var through = 0

    @Test fun bumpingCostsNoHealthAndTheCarsNeverStayInsideEachOther() {
        val e = engine(GameMode.RivalRace)
        e.drive(4f)
        val r = assertNotNull(e.rival)
        for (side in listOf(-1, 1)) {
            r.position = e.roadPosition; r.x = e.player.x + side * 20; e.drive(0.5f)
            assertTrue(!overlaps(e.player, r) || abs(e.player.x - r.x) > 25, "side $side")
        }
        r.position = e.roadPosition + 2f; r.x = e.player.x; r.speed = 3f; r.lane = 1
        e.drive(0.1f)
        assertTrue(e.player.speed < 8f, "slowed behind it: ${e.player.speed}")
        assertEquals(GC.MAX_HEALTH, e.player.health)
        assertEquals(0, e.stats.crashes)
    }

    // --- Near misses pay what counts in the mode ---

    @Test fun nearMissPaysSecondsInTimeAttackAndNitroInARace() {
        for (mode in GameMode.entries) {
            val e = engine(mode)
            e.drive(4f)
            e.player.nitro = 50f; e.player.x = e.laneCenter(1)
            e.rival?.position = 2_000f
            val time = e.clock?.secondsLeft ?: 0f
            e.traffic += TrafficCar(e.player.x, e.player.y - GC.P_H - 70f, 1, TrafficType.Car, GC.P_W, GC.P_H, 3f, 0, 0f)
            repeat(30) { e.player.speed = 10f; e.step(GameInput().apply { right = it < 8 }, 1f, events) }
            assertEquals(1, e.stats.nearMisses, mode.name)
            assertEquals(if (mode == GameMode.Classic || mode == GameMode.FuelRun) GC.NM_BONUS else 0f, e.stats.nearMissBonus, mode.name)
            if (mode == GameMode.TimeAttack) assertEquals(time - 0.5f + ModeConfig.NEAR_MISS_S, e.clock!!.secondsLeft, 0.05f)
            if (mode == GameMode.RivalRace) assertTrue(e.player.nitro > 65f)
        }
    }
}
