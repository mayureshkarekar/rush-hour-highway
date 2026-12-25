package com.rushhour.highway.presentation

import com.rushhour.highway.data.InMemoryKeyValueStore
import com.rushhour.highway.data.KeyValueGameRepository
import com.rushhour.highway.domain.engine.Coin
import com.rushhour.highway.domain.engine.GC
import com.rushhour.highway.domain.engine.Obstacle
import com.rushhour.highway.domain.engine.ObstacleType
import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameMode
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.model.Goal
import com.rushhour.highway.domain.model.Mission
import com.rushhour.highway.domain.model.MissionBoard
import com.rushhour.highway.domain.model.Scene
import com.rushhour.highway.domain.model.Vehicle
import com.rushhour.highway.domain.port.GameAudio
import com.rushhour.highway.domain.port.HapticPattern
import com.rushhour.highway.domain.port.Haptics
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

private class RecordingAudio : GameAudio {
    var soundOn = true
    var tonesMuted = false
    override fun setEngine(speed: Float, nitro: Boolean) {}
    var musicPlays = false
    override fun setMuted(muted: Boolean) { tonesMuted = muted }
    override fun setMusic(on: Boolean) { musicPlays = on }
    override fun setEnabled(enabled: Boolean) { soundOn = enabled }
    override fun crash() {}
    override fun heal() {}
    override fun gameOver() {}
}

private class CountingHaptics : Haptics {
    var count = 0
    override fun play(pattern: HapticPattern) { count++ }
}

class AppViewModelTest {
    private val store = InMemoryKeyValueStore()
    private val repo = KeyValueGameRepository(store)
    private val audio = RecordingAudio()
    private val haptics = CountingHaptics()
    private var exits = 0
    private var day = 100L
    private fun vm() = AppViewModel(repo, today = { day }, audio, haptics, exitApp = { exits++ })

    /** Out of reach, so random missions don't add coins to the other tests. */
    @BeforeTest fun hardMissions() {
        coinMission(target = 9_999)
        repo.markGuideSeen()
    }

    /** Starts a run with an engine, as the game screen would. */
    private fun AppViewModel.playing() = apply {
        onSplashFinished()
        newGame()
        run.ensureEngine(700, 1400)
    }

    // --- Navigation ---

    @Test fun startsOnSplashThenHome() {
        val v = vm()
        assertEquals(Screen.Splash, v.screen)
        v.onSplashFinished()
        assertEquals(Screen.Home, v.screen)
    }

    @Test fun howToPlayAndSettingsReturnHome() {
        val v = vm().apply { onSplashFinished() }
        v.openHowToPlay(); assertEquals(Screen.HowToPlay, v.screen)
        v.backToHome(); assertEquals(Screen.Home, v.screen)
        v.openSettings(); assertEquals(Screen.Settings, v.screen)
        v.backToHome(); assertEquals(Screen.Home, v.screen)
    }

    @Test fun theScreenStaysOnOnlyWhileDriving() {
        val v = vm()
        assertFalse(v.keepScreenOn)
        v.playing()
        assertTrue(v.keepScreenOn)
        v.pause(); assertFalse(v.keepScreenOn, "a forgotten phone may lock")
        v.resumeFromPause(); assertTrue(v.keepScreenOn)
        v.onGameOver(); assertFalse(v.keepScreenOn)
    }

    // --- Modes ---

    @Test fun newGameAsksForTheModeAndBackReturns() {
        val v = vm().apply { onSplashFinished(); openModes() }
        assertEquals(Screen.Modes, v.screen)
        v.onBack()
        assertEquals(Screen.Home, v.screen)
    }

    @Test fun restartPlayAgainAndResumeKeepTheMode() {
        val v = vm().apply { onSplashFinished(); newGame(GameMode.FuelRun); run.ensureEngine(700, 1400) }
        v.pause(); v.homeFromPause()
        val later = reopened().apply { resumeSavedRun(); run.ensureEngine(700, 1400) }
        assertEquals(GameMode.FuelRun, later.run.mode)
        assertTrue(later.run.hud!!.fuel != null)
        later.pause(); later.restart()
        assertEquals(GameMode.FuelRun, later.run.mode)
        later.onGameOver(); later.playAgain()
        assertEquals(GameMode.FuelRun, later.run.mode)
    }

    @Test fun aModeHasItsOwnBestAndLeavesTheClassicOneAlone() {
        repo.submitScore(500)
        val v = vm().apply { onSplashFinished(); newGame(GameMode.TimeAttack); run.ensureEngine(700, 1400) }
        assertEquals(0L, v.run.bestMeters, "no line on the road yet")
        v.run.engine!!.setDistance(321f)
        v.onGameOver()
        assertTrue(v.isNewBest)
        assertEquals(500L, v.bestScore)
        assertEquals(321L, v.bests[GameMode.TimeAttack])
        assertEquals(null, v.metersToBest)
    }

    @Test fun onlyClassicIsGuided() {
        store.remove("guide.seen")
        val v = vm().apply { onSplashFinished(); newGame(GameMode.RivalRace) }
        assertEquals(null, v.run.guide)
        v.newGame()
        assertTrue(v.run.guide != null)
    }

    // --- Sound and vibration of the run ---

    @Test fun aRunGetsSoundAndTheVibrationSetting() {
        val v = vm().playing()
        assertSame(audio, v.run.audio)
        v.run.haptics.play(HapticPattern.Crash)
        assertEquals(1, haptics.count)
        v.updateSettings(v.settings.copy(vibrationOn = false))
        v.run.haptics.play(HapticPattern.Crash)
        assertEquals(1, haptics.count, "off applies at once, also during a run")
        v.pause(); v.homeFromPause()
        assertSame<Any>(audio, reopened().apply { resumeSavedRun() }.run.audio, "also after an app restart")
    }

    // --- Music ---

    @Test fun musicPlaysInTheMenusButNotDuringARun() {
        val v = vm()
        fun playing(): Boolean { v.syncAudio(); return audio.musicPlays }
        assertFalse(playing(), "splash")
        v.onSplashFinished(); assertTrue(playing())
        v.playing(); assertFalse(playing())
        v.pause(); assertFalse(playing())
        v.homeFromPause(); assertTrue(playing())
        v.resumeSavedRun(); assertFalse(playing())
        v.run.onRunEnded(); assertFalse(playing(), "crash scene")
        v.onGameOver(); assertTrue(playing())
        v.updateSettings(v.settings.copy(soundOn = false)); assertTrue(playing(), "its own switch")
        v.updateSettings(v.settings.copy(musicOn = false)); assertFalse(playing())
    }

    // --- Guided first run ---

    @Test fun theVeryFirstRunIsGuidedUntilTheControlsWereTried() {
        store.remove("guide.seen")
        val v = vm().playing()
        assertEquals(GuideStep.Steer, v.run.guide?.step)
        v.restart(); v.run.ensureEngine(700, 1400)
        assertEquals(GuideStep.Steer, v.run.guide?.step, "again, it was not finished")
        v.drive(20)
        assertTrue(repo.guideSeen())
        v.restart()
        assertEquals(null, v.run.guide)
    }

    @Test fun playersWithABestAreNotGuidedUnlessTheyAsk() {
        store.remove("guide.seen")
        repo.submitScore(500)
        val v = vm().playing()
        assertEquals(null, v.run.guide)
        v.guidedRun()
        assertEquals(Screen.Game, v.screen)
        assertEquals(GuideStep.Steer, v.run.guide?.step)
    }

    // --- Missions ---

    private fun coinMission(target: Int) = repo.saveMissions(
        MissionBoard(
            listOf(Mission(Goal.Coins, target, 20), Mission(Goal.Combo, 5, 20), Mission(Goal.DriveTotal, 9000, 20)),
            Mission(Goal.NearMisses, 15, 100), day,
        ),
    )

    @Test fun aMissionDoneWhileDrivingPaysRightAwayAndIsReplacedAfterTheRun() {
        coinMission(target = 2)
        val v = vm().playing()
        v.collectCoin(0)
        assertEquals(1, v.missions.active.first().progress)
        assertEquals(1L, v.coins)
        v.collectCoin(2)
        assertEquals(22L, v.coins)
        assertEquals(22L, repo.coins())
        assertEquals(Banner.MissionDone(Mission(Goal.Coins, 2, 20, 2)), v.run.banner)
        v.pause(); v.homeFromPause()
        assertTrue(v.missions.active.first().done, "ticked while the run can go on")
        v.resumeSavedRun()
        v.onGameOver()
        assertEquals(20, v.missionCoins)
        assertEquals(22L, repo.coins(), "paid once")
        v.backToHome()
        assertFalse(v.missions.active.first().done)
        v.newGame()
        assertEquals(0, v.missionCoins)
    }

    @Test fun missionProgressSurvivesAnAppRestartWithoutCountingTwice() {
        coinMission(target = 5)
        vm().playing().apply { collectCoin(0); pause() }
        val v = vm().apply { onSplashFinished(); resumeSavedRun(); run.ensureEngine(700, 1400) }
        for (i in 0..5) v.run.onFrame(1L + i * 16_666_667L)
        assertEquals(1, v.missions.active.first().progress)
        v.collectCoin(6)
        assertEquals(2, v.missions.active.first().progress)
    }

    @Test fun aNewDayShowsWhenReturningToTheMenu() {
        val v = vm().apply { onSplashFinished() }
        v.openMissions()
        assertEquals(Screen.Missions, v.screen)
        day++
        v.onBack()
        assertEquals(Screen.Home, v.screen)
        assertEquals(day, v.missions.day)
    }

    // --- Shop ---

    @Test fun shopBuysOnlyAfterConfirming() {
        repo.addCoins(Vehicle.Pickup.price)
        val v = vm().apply { onSplashFinished(); openShop() }
        assertEquals(Screen.Shop, v.screen)
        v.onShopItem(Vehicle.Pickup)
        assertEquals(Vehicle.Pickup, v.pendingPurchase)
        v.cancelPurchase()
        assertEquals(null, v.pendingPurchase)
        assertEquals(Vehicle.Pickup.price.toLong(), v.coins)

        v.onShopItem(Vehicle.Pickup)
        v.confirmPurchase()
        assertEquals(null, v.pendingPurchase)
        assertEquals(0L, v.coins)
        assertEquals(Vehicle.Pickup, v.garage.vehicle)
        assertEquals(Vehicle.Pickup, vm().garage.vehicle, "kept after a restart")
        v.confirmPurchase()
        assertEquals(0L, v.coins)
    }

    @Test fun shopShowsWhatEachItemOffers() {
        repo.addCoins(Vehicle.Pickup.price)
        val v = vm().apply { onSplashFinished(); openShop() }
        assertEquals(ShopStatus.InUse, v.shopStatus(Vehicle.Classic))
        assertEquals(ShopStatus.Affordable, v.shopStatus(Vehicle.Pickup))
        assertEquals(ShopStatus.TooExpensive, v.shopStatus(Vehicle.Racer))
        v.onShopItem(Vehicle.Racer)
        assertEquals(null, v.pendingPurchase, "can't afford it")
        v.onShopItem(Vehicle.Pickup); v.confirmPurchase()
        assertEquals(ShopStatus.Owned, v.shopStatus(Vehicle.Classic))
        v.onShopItem(Vehicle.Classic)
        assertEquals(Vehicle.Classic, v.garage.vehicle)
        assertEquals(Vehicle.Classic, vm().garage.vehicle)
    }

    @Test fun backLeavesTheQuestionThenTheShop() {
        repo.addCoins(Vehicle.Pickup.price)
        val v = vm().apply { onSplashFinished(); openShop(); onShopItem(Vehicle.Pickup) }
        v.onBack()
        assertEquals(null, v.pendingPurchase)
        assertEquals(Screen.Shop, v.screen)
        v.onBack()
        assertEquals(Screen.Home, v.screen)
    }

    @Test fun newRunUsesBoughtScenes() {
        repo.saveGarage(repo.garage().adding(Scene.Desert))
        assertEquals(Scene.Desert.zone, vm().playing().run.engine!!.zone)
    }

    // --- New game and resume ---

    @Test fun newGameStartsFreshRunFromClockAndSettings() {
        repo.saveSettings(GameSettings(difficulty = Difficulty.Easy))
        val v = vm().playing()
        assertEquals(Screen.Game, v.screen)
        assertFalse(v.paused)
        assertTrue(v.canResume)
        assertEquals(Difficulty.Easy, v.run.level)
    }

    /** Drives for [seconds] at 60 fps. */
    private fun AppViewModel.drive(seconds: Int) {
        for (i in 0..seconds * 60) { run.engine!!.player.health = 70f; run.onFrame(1L + i * 16_666_667L) }
    }

    /** The app is closed by the system and opened again. */
    private fun reopened() = AppViewModel(repo, { day }, audio, haptics).apply { onSplashFinished() }

    @Test fun resumeAfterAppRestartContinuesTheSameRun() {
        repo.saveSettings(GameSettings(difficulty = Difficulty.Hard))
        val v = vm().playing()
        v.drive(8)
        v.appWentToBackground()
        val before = v.run.engine!!.snapshot()

        val again = reopened()
        assertTrue(again.canResume)
        again.updateSettings(GameSettings(difficulty = Difficulty.Easy)) // applies from the next run only
        again.resumeSavedRun()
        again.run.ensureEngine(700, 1400)
        assertEquals(Screen.Game, again.screen)
        assertEquals(before, again.run.engine!!.snapshot())
        assertEquals(Difficulty.Hard, again.run.level)
        assertEquals(v.run.startSeason to v.run.startTime, again.run.startSeason to again.run.startTime)
        assertEquals(3, again.run.hud!!.countdown, "time to get ready")
    }

    @Test fun runIsSavedRegularlyWhileDriving() {
        val v = vm().playing()
        v.drive(12) // killed without a pause
        val saved = repo.loadRun()!!.engine.stats.elapsedSeconds
        assertTrue(saved > 12 - GC.AUTOSAVE_EVERY_S - 0.5f, "saved at $saved s")
    }

    @Test fun finishedRunIsNeverSavedAgain() {
        val v = vm().playing()
        v.drive(6)
        v.onGameOver()
        v.appWentToBackground()
        assertFalse(repo.hasSavedRun())
        assertFalse(reopened().canResume)
    }

    @Test fun newGameReplacesTheSavedRun() {
        val v = vm().playing()
        v.drive(6)
        v.pause(); v.homeFromPause()
        assertTrue(repo.hasSavedRun())
        v.newGame()
        assertFalse(repo.hasSavedRun())
    }

    @Test fun unreadableRunFromAnOlderVersionIsNotOffered() {
        store.putString("run.saved", "in-progress")
        assertFalse(vm().canResume)
    }

    @Test fun resumeGoesStraightBackToDriving() {
        val v = vm().playing()
        v.pause(); v.homeFromPause()
        assertEquals(Screen.Home, v.screen)
        assertTrue(v.canResume)
        v.resumeSavedRun()
        assertEquals(Screen.Game, v.screen)
        assertFalse(v.paused)
    }

    // --- Pause ---

    @Test fun pauseAndResume() {
        val v = vm().playing()
        v.pause(); assertTrue(v.paused)
        v.resumeFromPause(); assertFalse(v.paused)
        assertEquals(3, v.run.hud!!.countdown)
    }

    @Test fun restartReplacesTheRun() {
        val v = vm().playing()
        val first = v.run
        v.pause(); v.restart()
        assertNotSame(first, v.run)
        assertFalse(v.paused)
        assertEquals(Screen.Game, v.screen)
    }

    @Test fun backgroundPausesOnlyDuringAGame() {
        val v = vm().apply { onSplashFinished() }
        v.appWentToBackground()
        assertFalse(v.paused, "no pause on the home screen")
        v.newGame()
        v.appWentToBackground()
        assertTrue(v.paused)
    }

    // --- Game over ---

    @Test fun gameOverRecordsBestAndClearsResume() {
        val v = vm().playing()
        v.run.engine!!.setDistance(321f)
        v.onGameOver()
        assertEquals(Screen.GameOver, v.screen)
        assertTrue(v.isNewBest)
        assertEquals(321L, v.bestScore)
        assertFalse(v.canResume)
        assertFalse(repo.hasSavedRun())
    }

    /** Drives over a coin, as in the game. */
    private fun AppViewModel.collectCoin(at: Int) {
        run.engine!!.apply { coins += Coin(player.x, player.y) }
        for (i in 0..1) run.onFrame(1L + (at + i) * 16_666_667L)
    }

    @Test fun coinsReachTheWalletTheMomentTheyAreCollected() {
        val v = vm().playing()
        v.collectCoin(0)
        assertEquals(1L, v.coins)
        assertEquals(1L, repo.coins(), "saved while still driving")
        v.collectCoin(2)
        assertEquals(2L, repo.coins())
        v.pause()
        v.onGameOver()
        assertEquals(2L, repo.coins(), "not added again at the end")
        v.newGame()
        assertEquals(2L, repo.coins())
    }

    @Test fun resumedRunDoesNotAddItsCoinsAgain() {
        vm().playing().apply { collectCoin(0); pause() }
        val v = vm().apply { onSplashFinished(); resumeSavedRun(); run.ensureEngine(700, 1400) }
        assertEquals(1, v.run.engine!!.stats.coins)
        assertEquals(1L, v.coins)
        v.collectCoin(0)
        assertEquals(2L, repo.coins())
    }

    @Test fun coinsFromARunSavedByAnOlderVersionAreAddedOnce() {
        val old = vm().playing().apply { collectCoin(0); pause() }
        repo.saveRun(old.run.save()!!.copy(coinsBanked = 0))
        repo.spendCoins(1)
        for (again in 1..2) { // also when the app closes right after resuming
            vm().apply { onSplashFinished(); resumeSavedRun() }
            assertEquals(1L, repo.coins())
        }
    }

    @Test fun allLevelsShareOneBest() {
        repo.submitScore(500)
        val v = vm().apply { updateSettings(settings.copy(difficulty = Difficulty.Hard)) }.playing()
        assertEquals(500L, v.run.bestMeters, "the line on the road")
        v.run.engine!!.setDistance(321f)
        v.onGameOver()
        assertFalse(v.isNewBest)
        v.updateSettings(v.settings.copy(difficulty = Difficulty.Easy))
        assertEquals(500L, v.bestScore)
    }

    @Test fun coinsOfARunGoToTheWallet() {
        val v = vm().playing()
        v.run.engine!!.stats.coins = 25
        v.onGameOver()
        assertEquals(25L, v.coins)
        v.playAgain(); v.run.ensureEngine(700, 1400)
        v.run.engine!!.stats.coins = 5
        v.pause(); v.restart()
        assertEquals(30L, v.coins, "restarting keeps the coins")
        assertEquals(30L, reopened().coins)
    }

    /** A fatal crash, as the engine reports it. */
    private fun AppViewModel.wreck() {
        run.onFrame(1L)
        run.engine!!.apply { player.health = 1f; obstacles += Obstacle(player.x, player.y, ObstacleType.Barrier) }
        run.onFrame(1L + 16_666_667L)
    }

    @Test fun resultIsSafeAsSoonAsTheCrashSceneStarts() {
        val v = vm().playing()
        v.run.engine!!.setDistance(321f)
        v.run.engine!!.stats.coins = 7
        v.wreck()
        assertEquals(Screen.Game, v.screen, "the scene plays first")
        assertFalse(v.inGame, "engine sound stops")
        assertFalse(repo.hasSavedRun())
        assertEquals(321L, repo.bestScore())
        assertEquals(7L, repo.coins())
        v.onGameOver()
        assertEquals(Screen.GameOver, v.screen)
        assertTrue(v.isNewBest)
        assertEquals(7L, repo.coins(), "counted once")
    }

    @Test fun leavingDuringTheCrashSceneShowsTheResult() {
        for (leave in listOf<(AppViewModel) -> Unit>({ it.appWentToBackground() }, { it.onBack() }, { it.pause() })) {
            val v = vm().playing()
            v.wreck()
            leave(v)
            assertEquals(Screen.GameOver, v.screen)
            assertFalse(v.paused)
        }
    }

    @Test fun nearBestIsShownOnlyWhenItWasClose() {
        repo.submitScore(1000)
        fun missedBy(meters: Float): Long? {
            val v = vm().playing()
            v.run.engine!!.setDistance(meters)
            v.onGameOver()
            return v.metersToBest
        }
        assertEquals(100L, missedBy(900f))
        assertEquals(null, missedBy(300f), "far off: no salt in the wound")
        assertEquals(null, missedBy(1200f), "a new best")
    }

    @Test fun shorterRunIsNotANewBest() {
        repo.submitScore(1000)
        val v = vm().playing()
        v.run.engine!!.setDistance(10f)
        v.onGameOver()
        assertFalse(v.isNewBest)
        assertEquals(1000L, v.bestScore)
    }

    @Test fun playAgainStartsANewRun() {
        val v = vm().playing()
        val first = v.run
        v.onGameOver()
        v.playAgain()
        assertEquals(Screen.Game, v.screen)
        assertNotSame(first, v.run)
    }

    @Test fun fullScreenOnlyOnTheGameScreen() {
        val v = vm()
        assertFalse(v.fullScreen)
        v.playing(); assertTrue(v.fullScreen)
        v.pause(); assertTrue(v.fullScreen, "no jumping bars when pausing")
        v.homeFromPause(); assertFalse(v.fullScreen)
    }

    // --- Settings, sound and vibration ---

    @Test fun settingsAreSaved() {
        val v = vm()
        val s = GameSettings(soundOn = false, difficulty = Difficulty.Hard)
        v.updateSettings(s)
        assertEquals(s, v.settings)
        assertEquals(s, repo.loadSettings())
    }

    @Test fun vibrationSettingGatesHaptics() {
        val v = vm()
        v.haptics.play(HapticPattern.Crash)
        assertEquals(1, haptics.count)
        v.updateSettings(GameSettings(vibrationOn = false))
        v.haptics.play(HapticPattern.Crash)
        assertEquals(1, haptics.count)
    }

    @Test fun engineSoundOnlyWhileDriving() {
        val v = vm().apply { onSplashFinished() }
        v.syncAudio(); assertTrue(audio.tonesMuted, "muted on the home screen")
        v.playing()
        v.syncAudio(); assertFalse(audio.tonesMuted)
        v.pause()
        v.syncAudio(); assertTrue(audio.tonesMuted)
    }

    @Test fun soundSettingEnablesAudio() {
        val v = vm()
        v.updateSettings(GameSettings(soundOn = false))
        v.syncAudio()
        assertFalse(audio.soundOn)
    }

    // --- Back button and exit ---

    @Test fun backOnHomeAsksBeforeExiting() {
        val v = vm().apply { onSplashFinished() }
        v.onBack()
        assertTrue(v.showExitConfirm)
        assertEquals(0, exits, "nothing exits until confirmed")
        v.cancelExit()
        assertFalse(v.showExitConfirm)
        assertEquals(Screen.Home, v.screen)
    }

    @Test fun backAgainWhileAskingDismissesTheQuestion() {
        val v = vm().apply { onSplashFinished() }
        v.onBack(); v.onBack()
        assertFalse(v.showExitConfirm)
        assertEquals(0, exits)
    }

    @Test fun exitButtonAsksAndYesExits() {
        val v = vm().apply { onSplashFinished() }
        v.requestExit()
        assertTrue(v.showExitConfirm)
        v.confirmExit()
        assertFalse(v.showExitConfirm)
        assertEquals(1, exits)
    }

    @Test fun backFromMenusGoesHome() {
        val v = vm().apply { onSplashFinished() }
        v.openSettings(); v.onBack(); assertEquals(Screen.Home, v.screen)
        v.openHowToPlay(); v.onBack(); assertEquals(Screen.Home, v.screen)
        assertFalse(v.showExitConfirm)
    }

    @Test fun backInGamePausesThenResumes() {
        val v = vm().playing()
        v.onBack(); assertTrue(v.paused)
        v.onBack(); assertFalse(v.paused)
        assertEquals(Screen.Game, v.screen)
    }

    @Test fun backOnGameOverGoesHome() {
        val v = vm().playing()
        v.onGameOver()
        v.onBack()
        assertEquals(Screen.Home, v.screen)
    }
}
