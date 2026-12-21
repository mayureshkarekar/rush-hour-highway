package com.rushhour.highway

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.rushhour.highway.data.GameRepository
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.data.KeyValueStore
import com.rushhour.highway.game.GameAudio
import com.rushhour.highway.game.DeviceClock
import com.rushhour.highway.game.FixedClock
import com.rushhour.highway.game.seasonForMonth
import com.rushhour.highway.game.timeForHour
import com.rushhour.highway.game.HapticPattern
import com.rushhour.highway.game.Haptics
import com.rushhour.highway.game.NoAudio
import com.rushhour.highway.game.NoHaptics
import com.rushhour.highway.presentation.GameViewModel
import androidx.compose.runtime.SideEffect
import com.rushhour.highway.ui.screens.GameOverScreen
import com.rushhour.highway.ui.screens.GameScreen
import com.rushhour.highway.ui.screens.HomeScreen
import com.rushhour.highway.ui.screens.HowToPlayScreen
import com.rushhour.highway.ui.screens.PauseOverlay
import com.rushhour.highway.ui.screens.SettingsScreen
import com.rushhour.highway.ui.screens.SplashScreen
import com.rushhour.highway.ui.theme.PixelTheme

/** Screens from Mobile/APP_FLOW.md. */
enum class Screen { Splash, Home, HowToPlay, Settings, Game, GameOver }

/** Lets the platform pause the game when the app goes to the background. */
class AppController {
    internal var onBackground: () -> Unit = {}
    fun appWentToBackground() = onBackground()
}

@Composable
fun App(
    store: KeyValueStore,
    controller: AppController = remember { AppController() },
    audio: GameAudio = NoAudio,
    deviceHaptics: Haptics = NoHaptics,
    clock: DeviceClock = FixedClock,
) {
    val repo = remember { GameRepository(store) }
    var settings by remember { mutableStateOf<GameSettings>(repo.loadSettings()) }
    var screen by remember { mutableStateOf(Screen.Splash) }
    var paused by remember { mutableStateOf(false) }
    var run by remember { mutableStateOf(GameViewModel()) }
    var lastNewBest by remember { mutableStateOf(false) }
    // Placeholder: the saved run only records that one exists. Full snapshot comes with the engine.
    var canResume by remember { mutableStateOf(repo.hasSavedRun()) }

    fun startNewRun() {
        run = GameViewModel(seasonForMonth(clock.month()), timeForHour(clock.hour()), settings.difficulty)
        paused = false
        repo.saveRun("in-progress")
        canResume = true
        screen = Screen.Game
    }

    // Settings gate sound and vibration.
    val haptics = remember(settings.vibrationOn) {
        object : Haptics { override fun play(pattern: HapticPattern) { if (settings.vibrationOn) deviceHaptics.play(pattern) } }
    }
    val inGame = screen == Screen.Game && !paused && run.engine?.isGameOver != true
    SideEffect {
        audio.setEnabled(settings.soundOn)
        audio.setMuted(!inGame)
    }

    controller.onBackground = {
        if (screen == Screen.Game) paused = true
    }

    PixelTheme {
        Box(Modifier.fillMaxSize()) {
            when (screen) {
                Screen.Splash -> SplashScreen(onFinished = { screen = Screen.Home })

                Screen.Home -> HomeScreen(
                    canResume = canResume,
                    bestMeters = repo.bestScore(),
                    unit = settings.distanceUnit,
                    onResume = { paused = false; screen = Screen.Game }, // resumes straight into driving
                    onNewGame = ::startNewRun,
                    onHowToPlay = { screen = Screen.HowToPlay },
                    onSettings = { screen = Screen.Settings },
                )

                Screen.HowToPlay -> HowToPlayScreen(onBack = { screen = Screen.Home })

                Screen.Settings -> SettingsScreen(
                    settings = settings,
                    onChange = { settings = it; repo.saveSettings(it) },
                    onBack = { screen = Screen.Home },
                )

                Screen.Game -> {
                    GameScreen(
                        session = run,
                        unit = settings.distanceUnit,
                        seasonSetting = settings.season,
                        timeSetting = settings.time,
                        paused = paused,
                        audio = audio,
                        haptics = haptics,
                        onPause = { paused = true },
                        onGameOver = {
                            lastNewBest = repo.submitScore((run.engine?.distance ?: 0f).toLong())
                            repo.clearRun()
                            canResume = false
                            paused = false
                            screen = Screen.GameOver
                        },
                    )
                    if (paused) {
                        PauseOverlay(
                            onResume = { paused = false },
                            onRestart = ::startNewRun,
                            onHome = { paused = false; screen = Screen.Home },
                        )
                    }
                }

                Screen.GameOver -> GameOverScreen(
                    distanceMeters = (run.engine?.distance ?: 0f).toDouble(),
                    elapsedSeconds = (run.engine?.stats?.elapsedSeconds ?: 0f).toDouble(),
                    nearMisses = run.engine?.stats?.nearMisses ?: 0,
                    bestMeters = repo.bestScore(),
                    isNewBest = lastNewBest,
                    unit = settings.distanceUnit,
                    onPlayAgain = ::startNewRun,
                    onHome = { screen = Screen.Home },
                )
            }
        }
    }
}
