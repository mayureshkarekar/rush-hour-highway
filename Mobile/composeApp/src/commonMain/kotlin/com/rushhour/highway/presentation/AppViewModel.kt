package com.rushhour.highway.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rushhour.highway.domain.engine.GC
import com.rushhour.highway.domain.model.GameMode
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.model.ShopItem
import com.rushhour.highway.domain.repository.GameRepository
import com.rushhour.highway.domain.model.RunProgress
import com.rushhour.highway.domain.usecase.AdvanceMissions
import com.rushhour.highway.domain.usecase.BuyItem
import com.rushhour.highway.domain.usecase.FinishRun
import com.rushhour.highway.domain.usecase.RefreshMissions
import com.rushhour.highway.domain.usecase.StartRun
import com.rushhour.highway.domain.port.Calendar
import com.rushhour.highway.domain.port.GameAudio
import com.rushhour.highway.domain.port.HapticPattern
import com.rushhour.highway.domain.port.Haptics
import com.rushhour.highway.domain.port.NoAudio
import com.rushhour.highway.domain.port.NoHaptics

/** Screens from Mobile/APP_FLOW.md. */
enum class Screen { Splash, Home, Modes, HowToPlay, Settings, Shop, Missions, Game, GameOver }

/** What tapping a shop item can do right now. */
enum class ShopStatus { TooExpensive, Affordable, Owned, InUse }

/**
 * App-level state and rules from APP_FLOW: navigation, starting and ending runs, pause, resume,
 * settings, and when sound and vibration apply. The UI only renders this state and calls these actions.
 */
class AppViewModel(
    private val repo: GameRepository,
    today: Calendar,
    private val audio: GameAudio = NoAudio,
    private val deviceHaptics: Haptics = NoHaptics,
    /** Closes the app. Platforms without an exit (iOS) leave it as a no-op. */
    private val exitApp: () -> Unit = {},
) {
    private val startRun = StartRun(repo)
    private val finishRun = FinishRun(repo)
    private val buyItem = BuyItem(repo)
    private val refreshMissions = RefreshMissions(repo, today)
    private val advanceMissions = AdvanceMissions(repo)

    var screen by mutableStateOf(Screen.Splash); private set
    var settings by mutableStateOf(repo.loadSettings()); private set
    var paused by mutableStateOf(false); private set
    var run by mutableStateOf(GameViewModel()); private set
    var isNewBest by mutableStateOf(false); private set
    var canResume by mutableStateOf(repo.hasSavedRun()); private set
    /** The best of every mode; see [GameMode.fastestWins] for its unit. */
    var bests by mutableStateOf(loadBests()); private set
    /** Best distance of Classic. */
    val bestScore get() = bests.getValue(GameMode.Classic)
    private fun loadBests() = GameMode.entries.associateWith { repo.bestScore(it) }
    /** How far the last run fell short of the best, when it was close; otherwise null. */
    var metersToBest by mutableStateOf<Long?>(null); private set
    /** Coins in the wallet, including those earned so far in the current run. */
    var coins by mutableStateOf(repo.coins()); private set
    /** Missions and the daily challenge. */
    var missions by mutableStateOf(refreshMissions(repo.loadMissions(), replaceDone = !canResume)); private set
    /** Coins earned with missions in the current run. */
    var missionCoins by mutableStateOf(0); private set
    /** How much of the current run the missions have counted. */
    private var counted = RunProgress()
    /** Unlocked shop items and the ones in use. */
    var garage by mutableStateOf(repo.garage()); private set
    /** The shop item the "Buy?" question is about, or null. */
    var pendingPurchase by mutableStateOf<ShopItem?>(null); private set
    /** "Exit the game?" question on Home. */
    var showExitConfirm by mutableStateOf(false); private set

    /** Device haptics, silenced when Vibration is off in settings. */
    val haptics: Haptics = object : Haptics {
        override fun play(pattern: HapticPattern) { if (settings.vibrationOn) deviceHaptics.play(pattern) }
    }

    /** True while the car is actually driving. */
    val inGame get() = screen == Screen.Game && !paused && !runEnded
    /** The current run is over and recorded; the crash scene or Game Over is showing. */
    private var runEnded by mutableStateOf(false)

    /** The game screen hides the phone's status bar. */
    val fullScreen get() = screen == Screen.Game
    /** The phone must not dim or lock while driving; a paused game may. */
    val keepScreenOn get() = screen == Screen.Game && !paused

    /** Music plays in the menus only, never during a run (also not while it is paused). */
    val musicPlaying get() = settings.musicOn && screen != Screen.Splash && screen != Screen.Game

    /** Applies the Sound and Music settings and mutes continuous tones outside driving. Call after state changes. */
    fun syncAudio() {
        audio.setEnabled(settings.soundOn)
        audio.setMuted(!inGame)
        audio.setMusic(musicPlaying)
    }

    // --- Navigation ---

    fun onSplashFinished() { screen = Screen.Home }
    /** New Game: asks which mode to play. */
    fun openModes() { screen = Screen.Modes }
    fun openHowToPlay() { screen = Screen.HowToPlay }
    fun openSettings() { screen = Screen.Settings }
    fun openShop() { screen = Screen.Shop }
    fun openMissions() { screen = Screen.Missions }
    fun backToHome() {
        updateMissions()
        screen = Screen.Home
    }

    /** Done missions make room for new ones once the run is over. */
    private fun updateMissions() { missions = refreshMissions(missions, replaceDone = !canResume) }

    // --- Runs ---

    /** A fresh run; any saved run is replaced. */
    fun newGame(mode: GameMode = GameMode.Classic) = start(mode, guided = false)
    /** A new run that explains the controls first, also for players who have seen it. */
    fun guidedRun() = start(GameMode.Classic, guided = true)

    private fun start(mode: GameMode, guided: Boolean) {
        bankCoins()
        val setup = startRun(settings, mode)
        coins = repo.coins()
        missions = refreshMissions(missions, replaceDone = true)
        missionCoins = 0
        drive(GameViewModel(setup.season, setup.time, setup.difficulty, setup.route, guided = guided || setup.guided, mode = mode))
    }

    private fun drive(session: GameViewModel) {
        session.audio = audio
        session.haptics = haptics
        session.onAutosave = ::saveRun
        session.onRunEnded = ::recordRun
        session.onCoinsEarned = ::bankCoins
        session.onProgress = ::countMissions
        session.onGuideDone = repo::markGuideSeen
        counted = session.progress
        session.bestMeters = if (session.mode.fastestWins) 0 else bests.getValue(session.mode)
        runEnded = false
        run = session
        paused = false
        canResume = true
        screen = Screen.Game
    }

    private fun saveRun() {
        bankCoins()
        countMissions()
        repo.saveMissions(missions)
        run.save()?.let(repo::saveRun)
    }

    private fun countMissions() {
        val now = run.progress
        val (board, done) = advanceMissions(missions, counted, now)
        counted = now
        missions = board
        if (done.isEmpty()) return
        missionCoins += done.sumOf { it.reward }
        coins = repo.coins()
        done.forEach { run.show(Banner.MissionDone(it)) }
        audio.heal()
    }

    /** Puts newly earned coins in the wallet right away. */
    private fun bankCoins() {
        val new = run.takeNewCoins()
        if (new <= 0) return
        repo.addCoins(new)
        coins = repo.coins()
    }

    /** The same mode again. */
    fun restart() = newGame(run.mode)
    fun playAgain() = newGame(run.mode)

    /** Resume from Home: no pause dialog, just the countdown. */
    fun resumeSavedRun() {
        // After an app restart there is no run in memory: continue the saved one.
        if (run.engine != null) {
            drive(run)
            return run.countDownToResume()
        }
        val saved = repo.loadRun() ?: return newGame()
        drive(GameViewModel(saved))
        run.countDownToResume()
        if (saved.coinsToBank > 0) { // saved by an older version
            bankCoins()
            repo.saveRun(saved.copy(coinsBanked = saved.engine.stats.coins))
        }
    }

    /** Records the result right at the crash, so nothing is lost if the app is closed during the crash scene. */
    private fun recordRun() {
        if (runEnded) return
        runEnded = true
        val missedBy = run.bestMeters - run.result.meters.toLong()
        metersToBest = missedBy.takeIf { it > 0 && it <= run.bestMeters * GC.NEAR_BEST_SHARE }
        bankCoins()
        countMissions()
        repo.saveMissions(missions)
        isNewBest = finishRun(run.result)
        bests = loadBests()
        canResume = false
    }

    fun onGameOver() {
        recordRun()
        paused = false
        screen = Screen.GameOver
    }

    // --- Pause ---

    fun pause() {
        if (runEnded) return onGameOver() // during the crash scene
        paused = true
        saveRun()
    }
    fun resumeFromPause() {
        paused = false
        run.countDownToResume()
    }

    /** Home from Pause keeps the run, so Home offers Resume. */
    fun homeFromPause() {
        paused = false
        backToHome()
    }

    fun appWentToBackground() {
        if (screen == Screen.Game) pause()
    }

    // --- Back button and exit ---

    /** System back: asks before exiting from Home; elsewhere steps back instead of leaving the app. */
    fun onBack() {
        when (screen) {
            Screen.Splash -> Unit
            Screen.Home -> showExitConfirm = !showExitConfirm
            Screen.Shop -> if (pendingPurchase != null) cancelPurchase() else backToHome()
            Screen.Modes, Screen.HowToPlay, Screen.Settings, Screen.Missions, Screen.GameOver -> backToHome()
            Screen.Game -> if (paused) resumeFromPause() else pause()
        }
    }

    fun requestExit() { showExitConfirm = true }
    fun cancelExit() { showExitConfirm = false }

    fun confirmExit() {
        showExitConfirm = false
        exitApp()
    }

    // --- Shop ---

    fun shopStatus(item: ShopItem): ShopStatus = when {
        garage.isUsing(item) -> ShopStatus.InUse
        garage.owns(item) -> ShopStatus.Owned
        item.price <= coins -> ShopStatus.Affordable
        else -> ShopStatus.TooExpensive
    }

    /** Asks before buying; uses an owned item (or switches a scene on or off) right away. */
    fun onShopItem(item: ShopItem) {
        when (shopStatus(item)) {
            ShopStatus.Affordable -> pendingPurchase = item
            ShopStatus.TooExpensive -> Unit
            ShopStatus.InUse, ShopStatus.Owned -> {
                garage = garage.using(item)
                repo.saveGarage(garage)
            }
        }
    }

    fun confirmPurchase() {
        val item = pendingPurchase ?: return
        pendingPurchase = null
        if (!buyItem(item)) return
        coins = repo.coins()
        garage = repo.garage()
        audio.coin()
    }

    fun cancelPurchase() { pendingPurchase = null }

    // --- Settings ---

    fun updateSettings(s: GameSettings) {
        settings = s
        repo.saveSettings(s)
    }
}
