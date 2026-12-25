package com.rushhour.highway.presentation

import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameMode
import com.rushhour.highway.domain.model.RunEnd
import com.rushhour.highway.domain.model.SeasonSetting
import com.rushhour.highway.domain.model.TimeSetting
import com.rushhour.highway.domain.engine.Coin
import com.rushhour.highway.domain.engine.DayTime
import com.rushhour.highway.domain.engine.GC
import com.rushhour.highway.domain.engine.ModeConfig
import com.rushhour.highway.domain.engine.Obstacle
import com.rushhour.highway.domain.engine.ObstacleType
import com.rushhour.highway.domain.port.GameAudio
import com.rushhour.highway.domain.port.HapticPattern
import com.rushhour.highway.domain.port.Haptics
import com.rushhour.highway.domain.engine.HealthPack
import com.rushhour.highway.domain.engine.Season
import com.rushhour.highway.domain.engine.Side
import com.rushhour.highway.domain.engine.TrafficCar
import com.rushhour.highway.domain.engine.TrafficType
import com.rushhour.highway.domain.engine.Zone
import com.rushhour.highway.domain.engine.ZoneConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val FRAME = 16_666_667L

private class FakeAudio : GameAudio {
    val calls = mutableListOf<String>()
    var lastEngineSpeed = -1f
    override fun setEngine(speed: Float, nitro: Boolean) { lastEngineSpeed = speed }
    override fun setMuted(muted: Boolean) {}
    override fun setEnabled(enabled: Boolean) {}
    override fun crash() { calls += "crash" }
    override fun heal() { calls += "heal" }
    override fun gameOver() { calls += "gameOver" }
    override fun alert() { calls += "alert" }
    override fun coin() { calls += "coin" }
    override fun nearMiss(combo: Int) { calls += "nearMiss$combo" }
}

private class FakeHaptics : Haptics {
    val played = mutableListOf<HapticPattern>()
    override fun play(pattern: HapticPattern) { played += pattern }
}

class GameViewModelTest {
    private val audio = FakeAudio()
    private val haptics = FakeHaptics()

    private fun vm(level: Difficulty = Difficulty.Normal) = GameViewModel(level = level).also {
        it.audio = audio
        it.haptics = haptics
        it.ensureEngine(700, 1400)
    }

    /** Runs [frames] 60fps frames, starting the clock on the first call. */
    private fun GameViewModel.run(frames: Int, start: Long = 1L) {
        for (i in 0..frames) onFrame(start + i * FRAME)
    }

    private fun GameViewModel.crashIntoCar(speed: Float = 3f) {
        val e = engine!!
        e.traffic += TrafficCar(e.player.x, e.player.y, 1, TrafficType.Car, GC.P_W, GC.P_H, speed, 0, 0f)
    }

    // --- Guided first run ---

    /** Frames while [hold] is pressed, continuing the clock. */
    private var clock = 1L
    private fun GameViewModel.frames(count: Int, hold: (Boolean) -> Unit = {}) {
        hold(true)
        repeat(count) { clock += FRAME; onFrame(clock) }
        hold(false)
    }

    private fun guided() = GameViewModel(guided = true).also { it.audio = audio; it.haptics = haptics; it.ensureEngine(700, 1400) }

    @Test fun theGuideGoesThroughTheControlsAndThenCountsDown() {
        val v = guided()
        assertEquals(GuideStep.Steer, v.guide!!.step)
        assertNull(v.hud!!.countdown)
        v.frames(100) { v.input.right = it }
        assertEquals(GuideStep.Brake, v.guide!!.step)
        v.frames(100) { v.input.brake = it }
        assertEquals(GuideStep.Boost, v.guide!!.step)
        assertNull(v.hud!!.countdown)
        var done = 0
        v.onGuideDone = { done++ }
        v.frames(92) { v.input.nitro = it }
        assertEquals(GuideStep.Dodge, v.guide!!.step)
        assertEquals(1, done)
        assertEquals(3, v.hud!!.countdown)
        assertTrue(v.engine!!.run { traffic.isEmpty() && obstacles.isEmpty() && coins.isEmpty() })
        v.frames(4 * 60)
        assertNull(v.guide)
        assertNull(v.hud!!.countdown)
        assertEquals(1, done)
    }

    @Test fun aStepCannotBeMissedOrGetStuck() {
        val v = guided()
        v.frames(60) { v.input.left = it }
        assertEquals(GuideStep.Steer, v.guide!!.step, "time to read it")
        val idle = guided()
        idle.frames((GC.GUIDE_STEP_MAX_S * 60).toInt() + 2)
        assertEquals(GuideStep.Brake, idle.guide!!.step, "moves on by itself")
        idle.frames((GC.GUIDE_STEP_MAX_S * 2 * 60).toInt() + 3)
        assertEquals(GuideStep.Dodge, idle.guide!!.step)
        assertTrue(idle.engine!!.distance < ZoneConfig.FIRST_NARROW_M - ZoneConfig.NARROW_WARN_M, "over before the first lane closure")
    }

    // --- Resume countdown ---

    @Test fun aResumedRunStandsStillFor321() {
        val v = vm()
        v.run(4 * 60)
        val before = v.engine!!.distance
        v.resume(); v.countDownToResume()
        val seen = mutableListOf(v.hud!!.countdown)
        for (i in 0..(5 * 60)) {
            v.onFrame(1L + i * FRAME)
            val now = v.hud!!.countdown
            if (now != seen.last()) seen += now
            if (now != null && now > 0) assertEquals(before, v.engine!!.distance, "frozen at $now")
        }
        assertEquals(listOf(3, 2, 1, 0, null), seen)
        assertTrue(v.engine!!.distance > before)
    }

    @Test fun pausingAgainRestartsTheResumeCountdown() {
        val v = vm()
        v.run(4 * 60)
        v.resume(); v.countDownToResume(); v.run(90)
        assertEquals(2, v.hud!!.countdown)
        v.resume(); v.countDownToResume()
        assertEquals(3, v.hud!!.countdown)
    }

    @Test fun crashEffectsFadeDuringTheResumeCountdown() {
        val v = vm()
        v.run(4 * 60)
        v.engine!!.traffic.clear()
        v.engine!!.player.invuln = 0f
        v.crashIntoCar()
        v.resume(); v.run(1)
        assertTrue(v.shakeFrames > 0 && v.flashAlpha > 0)
        v.resume(); v.countDownToResume(); v.run(60)
        assertEquals(0f, v.shakeFrames)
        assertEquals(0f, v.flashAlpha)
    }

    @Test fun theStartCountdownIsNotDoubled() {
        val v = vm()
        v.run(60)
        val before = v.engine!!.distance
        v.resume(); v.countDownToResume(); v.run(2)
        assertTrue(v.engine!!.distance > before)
    }

    // --- Engine setup ---

    @Test fun noEngineUntilSizeIsKnown() {
        val v = GameViewModel()
        v.ensureEngine(0, 1400)
        assertNull(v.engine)
    }

    @Test fun scaleFitsRoadToSeventyPercentOfWidth() {
        val v = vm()
        assertEquals(700 * 0.70f / GC.ROAD_W, v.scale, 0.0001f)
        assertEquals(700 / v.scale, v.engine!!.worldW, 0.01f)
    }

    @Test fun resizeKeepsTheSameEngine() {
        val v = vm()
        val engine = v.engine
        v.ensureEngine(800, 1400)
        assertSame(engine, v.engine)
    }

    @Test fun theCarStaysAboveTheControlsOnLowScreens() {
        val v = vm()
        val e = v.engine!!
        assertEquals(e.worldH * GC.START_Y_RATIO, e.player.y)
        v.ensureEngine(700, 1400, controlsPx = 500)
        assertEquals(1400 - 500f, (e.player.y + e.player.h / 2) * v.scale, 1f)
        v.ensureEngine(700, 1400, controlsPx = 100)
        assertEquals(e.worldH * GC.START_Y_RATIO, e.player.y)
    }

    @Test fun roadsideKeepsItsDistanceToTheRoadWhenTheScreenWidens() {
        val v = vm()
        val e = v.engine!!
        v.run(600)
        val item = e.scenery.first()
        val fromRoad = e.roadLeft - item.x
        v.ensureEngine(1400, 1400)
        assertEquals(fromRoad, e.roadLeft - item.x, 0.1f)
    }

    private fun modeVm(mode: GameMode) = GameViewModel(mode = mode).also { it.audio = audio; it.haptics = haptics; it.ensureEngine(700, 1400) }

    @Test fun hudShowsOnlyWhatTheModeNeeds() {
        assertEquals(listOf(null, null, null), vm().hud!!.let { listOf(it.secondsLeft, it.fuel, it.raceLead) })
        assertEquals(ModeConfig.TIME_START_S.toInt(), modeVm(GameMode.TimeAttack).hud!!.secondsLeft)
        assertEquals(1f, modeVm(GameMode.FuelRun).hud!!.fuel)
        val race = modeVm(GameMode.RivalRace).hud!!
        assertEquals(0f, race.raceLead)
        assertEquals(ModeConfig.RACE_M, race.metersToFinish)
    }

    @Test fun checkpointAndFinishLinesComeIntoSight() {
        assertNull(vm().roadMark)
        val time = modeVm(GameMode.TimeAttack)
        assertNull(time.roadMark, "still far away")
        time.engine!!.setDistance(ModeConfig.CHECKPOINT_EVERY_M - 10)
        assertEquals(ModeConfig.CHECKPOINT_S.toInt(), time.roadMark!!.seconds)
        val race = modeVm(GameMode.RivalRace)
        race.engine!!.setDistance(ModeConfig.RACE_M - 10)
        assertNotNull(race.roadMark)
        assertNull(race.roadMark!!.seconds)
    }

    @Test fun aCrashShowsWhatItCost() {
        for ((mode, kind) in listOf(GameMode.TimeAttack to PopupKind.TimeLost, GameMode.FuelRun to PopupKind.FuelLost, GameMode.Classic to null)) {
            val v = modeVm(mode)
            v.engine!!.apply { obstacles += Obstacle(player.x, player.y, ObstacleType.Cones) }
            v.run(1)
            assertEquals(1, v.engine!!.stats.crashes)
            assertEquals(kind, v.popup?.kind)
        }
    }

    @Test fun winningARaceEndsWithoutAWreck() {
        val v = modeVm(GameMode.RivalRace)
        var over = 0
        v.onGameOver = { over++ }
        v.engine!!.setDistance(ModeConfig.RACE_M - 1)
        v.run(30)
        assertEquals(RunEnd.Won, v.end)
        assertNotNull(v.endProgress)
        assertNull(v.crashProgress)
        assertTrue("gameOver" !in audio.calls && "heal" in audio.calls)
        v.run(60 * 3, start = 60 * FRAME)
        assertEquals(1, over)
    }

    @Test fun difficultyIsPassedToTheEngine() {
        assertEquals(Difficulty.Hard, vm(Difficulty.Hard).engine!!.level)
    }

    // --- Frame loop ---

    @Test fun firstFrameOnlyStartsTheClock() {
        val v = vm()
        v.onFrame(1L)
        assertEquals(0f, v.engine!!.distance)
        assertEquals(1L, v.frame)
    }

    @Test fun laterFramesStepTheEngine() {
        val v = vm()
        v.run(1)
        assertTrue(v.engine!!.distance > 0f)
        assertEquals(2L, v.frame)
    }

    @Test fun resumeRestartsTheClockSoPausesDoNotJump() {
        val v = vm()
        v.run(1)
        val distance = v.engine!!.distance
        v.resume()
        v.onFrame(10_000_000_000L) // 10 s later
        assertEquals(distance, v.engine!!.distance, "first frame after resume does not step")
    }

    @Test fun carDrivesForwardUnlessBraking() {
        val v = vm()
        v.run(1)
        assertTrue(v.input.accelerate)
        assertEquals(GC.START_SPEED + GC.ACC, v.engine!!.player.speed, 0.001f)

        v.input.brake = true
        v.onFrame(1L + 2 * FRAME)
        assertFalse(v.input.accelerate)
        assertEquals(GC.START_SPEED + GC.ACC - GC.ACC * GC.BRAKE_MULT, v.engine!!.player.speed, 0.001f)
    }

    @Test fun engineSoundFollowsSpeed() {
        val v = vm()
        v.run(1)
        assertEquals(v.engine!!.player.speed, audio.lastEngineSpeed)
    }

    @Test fun releaseInputClearsAllControls() {
        val v = vm()
        v.input.apply { accelerate = true; brake = true; left = true; right = true; nitro = true }
        v.releaseInput()
        with(v.input) { assertFalse(accelerate || brake || left || right || nitro) }
    }

    // --- Effects ---

    @Test fun crashShakesFlashesAndGivesFeedback() {
        val v = vm()
        v.crashIntoCar()
        v.run(1)
        // Effects start on the crash and already decay by one frame in the same update.
        assertEquals(GC.SHAKE_FRAMES - 1f, v.shakeFrames, 0.001f)
        assertEquals(GC.FLASH_ALPHA - GC.FLASH_DECAY, v.flashAlpha, 0.001f)
        assertTrue("crash" in audio.calls)
        assertTrue(HapticPattern.Crash in haptics.played)
    }

    @Test fun reduceFlashingDropsTheFlashButKeepsTheOtherFeedback() {
        val v = vm()
        v.reduceFlashing = true
        v.crashIntoCar()
        v.run(1)
        assertEquals(0f, v.flashAlpha)
        assertTrue(v.shakeFrames > 0f)
        assertTrue("crash" in audio.calls)
    }

    @Test fun crashEffectsFadeOut() {
        val v = vm()
        v.crashIntoCar()
        v.run(1)
        v.engine!!.traffic.clear()
        v.run(60, start = 1L + 2 * FRAME)
        assertEquals(0f, v.shakeFrames)
        assertEquals(0f, v.flashAlpha)
    }

    @Test fun healShowsPopupThatExpires() {
        val v = vm()
        val e = v.engine!!
        e.player.health = 30f
        e.packs += HealthPack(e.player.x, e.player.y)
        v.run(1)
        val popup = assertNotNull(v.popup)
        assertEquals(PopupKind.Partial, popup.kind)
        assertEquals(50, popup.amount)
        assertTrue("heal" in audio.calls)
        assertTrue(HapticPattern.Heal in haptics.played)

        v.run(GC.POPUP_FRAMES.toInt() + 1, start = 1L + 2 * FRAME)
        assertNull(v.popup)
    }

    @Test fun coinPlaysASoundAndCountsInTheHud() {
        val v = vm()
        val e = v.engine!!
        e.coins += Coin(e.player.x, e.player.y)
        v.run(1)
        assertTrue("coin" in audio.calls)
        assertEquals(1, v.hud!!.coins)
    }

    @Test fun nearMissShowsItsRewardAndPlaysARisingSound() {
        nearMissTwice(Difficulty.Normal, coins = 2)
        nearMissTwice(Difficulty.Hard, coins = 4)
    }

    private fun nearMissTwice(level: Difficulty, coins: Int) {
        val v = vm(level)
        val e = v.engine!!
        for (i in 0..60) { // twice: swerve out from right behind a car and past it
            if (i % 30 == 1) {
                e.traffic.clear()
                e.player.x = e.laneCenter(1)
                e.traffic += TrafficCar(e.player.x, e.player.y - GC.P_H - 70f, 1, TrafficType.Car, GC.P_W, GC.P_H, 3f, 0, 0f)
            }
            e.player.speed = 10f
            v.input.right = i % 30 in 1..8
            v.onFrame(1L + i * FRAME)
        }
        val popup = assertNotNull(v.popup)
        assertEquals(PopupKind.NearMiss, popup.kind)
        assertEquals(GC.NM_BONUS.toInt(), popup.amount)
        assertEquals(coins, popup.coins)
        assertEquals(2, v.hud!!.combo)
        assertTrue("nearMiss1" in audio.calls && "nearMiss2" in audio.calls)
        assertTrue(HapticPattern.NearMiss in haptics.played)
    }

    @Test fun healAtFullHealthIsSilent() {
        val v = vm()
        val e = v.engine!!
        e.packs += HealthPack(e.player.x, e.player.y)
        v.run(1)
        assertEquals(PopupKind.Full, v.popup!!.kind)
        assertFalse("heal" in audio.calls)
        assertFalse(HapticPattern.Heal in haptics.played)
    }

    @Test fun movingToAClearLaneIsExplained() {
        val v = vm()
        for (i in 0..5) {
            v.engine!!.player.invuln = 0f
            v.engine!!.traffic.clear()
            if (i in 1..3) v.crashIntoCar()
            v.onFrame(1L + i * FRAME)
        }
        assertEquals(PopupKind.ClearLane, v.popup?.kind)
        assertEquals(v.engine!!.player.x, v.popup!!.x)
    }

    /** Ends the run with a crash; returns the time of the last frame. */
    private fun GameViewModel.wreck(): Long {
        engine!!.player.health = 1f
        crashIntoCar()
        run(1)
        assertTrue(engine!!.isGameOver)
        return 1L + FRAME
    }

    @Test fun lastCrashPlaysASceneBeforeGameOver() {
        val v = vm()
        var ended = 0; var gameOvers = 0
        v.onRunEnded = { ended++ }
        v.onGameOver = { gameOvers++ }
        assertNull(v.crashProgress)
        val crashedAt = v.wreck()
        assertEquals(1, ended, "the result counts from the crash itself")
        assertEquals(0, gameOvers)
        assertTrue("gameOver" in audio.calls)
        assertTrue(HapticPattern.GameOver in haptics.played)

        val distance = v.engine!!.distance
        val half = (GC.CRASH_SCENE_S * 30).toInt()
        for (i in 1..half) v.onFrame(crashedAt + i * FRAME)
        assertEquals(0.5f, v.crashProgress!!, 0.05f)
        assertEquals(0, gameOvers)
        for (i in half..half * 3) v.onFrame(crashedAt + i * FRAME)
        assertEquals(1, gameOvers)
        assertEquals(1, ended)
        assertEquals(distance, v.engine!!.distance)
    }

    @Test fun tappingSkipsTheSceneButNotWithTheCrashItself() {
        val v = vm()
        var gameOvers = 0
        v.onGameOver = { gameOvers++ }
        v.skipEndScene()
        assertEquals(0, gameOvers, "nothing to skip while driving")
        val crashedAt = v.wreck()
        v.skipEndScene()
        assertEquals(0, gameOvers, "a thumb still steering doesn't skip it")
        for (i in 1..(GC.CRASH_SCENE_SKIP_AFTER_S * 60).toInt() + 1) v.onFrame(crashedAt + i * FRAME)
        v.skipEndScene(); v.skipEndScene()
        assertEquals(1, gameOvers)
    }

    // --- HUD ---

    @Test fun noHudBeforeEngine() {
        assertNull(GameViewModel().hud)
    }

    @Test fun hudShowsHealthAndNitroAsFractions() {
        val v = vm()
        v.engine!!.player.health = 50f
        v.engine!!.player.nitro = 25f
        val hud = assertNotNull(v.hud)
        assertEquals(0.5f, hud.health, 0.001f)
        assertEquals(0.25f, hud.nitro, 0.001f)
        assertEquals(0f, hud.distanceMeters)
        assertNull(hud.narrowAheadMeters)
    }

    @Test fun newRunCountsDownThreeSecondsThenGo() {
        val v = vm()
        val seen = mutableListOf(v.hud!!.countdown)
        for (i in 0..300) {
            v.onFrame(1L + i * FRAME)
            if (v.hud!!.countdown != seen.last()) seen += v.hud!!.countdown
            if (v.hud!!.countdown.let { it != null && it > 0 }) assertTrue(v.engine!!.traffic.isEmpty(), "no traffic during the countdown")
        }
        assertEquals(listOf(3, 2, 1, 0, null), seen, "3, 2, 1, GO, gone")
    }

    @Test fun hudShowsNarrowingWarning() {
        val v = vm()
        v.engine!!.setDistance(1150f) // 150 m before the first narrow stretch
        val hud = assertNotNull(v.hud)
        assertEquals(1150f, hud.distanceMeters)
        assertEquals(150f, hud.narrowAheadMeters!!, 0.01f)
        assertEquals(Side.Right, hud.narrowAheadSide)
        v.engine!!.setDistance(2900f) // 150 m before the next one
        assertEquals(Side.Left, v.hud!!.narrowAheadSide)
    }

    // --- Banners ---

    @Test fun newSceneShowsABannerForAWhile() {
        val v = vm()
        var earned = 0
        v.onCoinsEarned = { earned += v.takeNewCoins() }
        v.engine!!.setDistance(3499.9f)
        v.engine!!.player.speed = 10f
        v.run(1)
        assertEquals(Banner.Scene(Zone.Village, 3500, GC.SCENE_COINS), v.banner)
        assertEquals(GC.SCENE_COINS, earned, "paid right away")
        assertTrue("coin" in audio.calls)
        v.run((GC.BANNER_S * 60).toInt() + 5)
        assertNull(v.banner)
    }

    // --- Best-distance marker ---

    @Test fun bestMarkerComesTowardsTheCarAndPassesIt() {
        val v = vm().apply { bestMeters = 1000 }
        val e = v.engine!!
        assertNull(v.bestLineY, "far ahead")
        e.setDistance(990f)
        assertEquals(e.player.y - 10f / GC.DIST_MULT, v.bestLineY!!, 0.1f)
        e.setDistance(1000f)
        assertEquals(e.player.y, v.bestLineY!!, 0.1f)
        e.setDistance(1500f)
        assertNull(v.bestLineY, "far behind")
    }

    @Test fun noMarkerWithoutABest() {
        assertNull(vm().bestLineY)
    }

    @Test fun passingTheBestIsAnnouncedOnce() {
        val v = vm().apply { bestMeters = 1000 }
        v.engine!!.setDistance(999.9f)
        v.engine!!.player.speed = 10f
        v.run(1)
        assertEquals(PopupKind.NewBest, v.popup!!.kind)
        v.run(GC.POPUP_FRAMES.toInt() + 5)
        assertNull(v.popup)
    }

    // --- Environment (season / time of day) ---

    @Test fun automaticEnvironmentStartsFromTheGivenValues() {
        val v = GameViewModel(startSeason = Season.Winter, startTime = DayTime.Night)
        assertEquals(Season.Winter, v.environment.season.from)
        assertEquals(DayTime.Night, v.environment.time.from)
    }

    @Test fun fixedSettingsOverrideTheClock() {
        val v = GameViewModel(startSeason = Season.Winter, startTime = DayTime.Night)
        v.setEnvironmentSettings(SeasonSetting.Summer, TimeSetting.Morning)
        assertEquals(Season.Summer, v.environment.season.from)
        assertEquals(DayTime.Morning, v.environment.time.from)
    }

    @Test fun seasonAndTimeChangeOnTheDistanceShownInTheHud() {
        val v = GameViewModel(startSeason = Season.Summer, startTime = DayTime.Morning).apply { ensureEngine(700, 1400) }
        v.engine!!.stats.nearMissBonus = 900f // already part of the shown distance
        v.engine!!.setDistance(10_000f)
        assertEquals(10_000f, v.hud!!.distanceMeters)
        assertEquals(Season.Rainy, v.environment.season.from)
        assertEquals(DayTime.Night, v.environment.time.from)
    }
}
