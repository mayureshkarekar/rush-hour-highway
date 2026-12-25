package com.rushhour.highway

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.rushhour.highway.data.KeyValueGameRepository
import com.rushhour.highway.data.KeyValueStore
import com.rushhour.highway.domain.port.Calendar
import com.rushhour.highway.domain.port.GameAudio
import com.rushhour.highway.domain.port.Haptics
import com.rushhour.highway.domain.port.NoAudio
import com.rushhour.highway.domain.port.NoHaptics
import com.rushhour.highway.presentation.AppViewModel
import com.rushhour.highway.presentation.Screen
import com.rushhour.highway.ui.components.PixelConfirmDialog
import com.rushhour.highway.ui.screens.GameOverScreen
import com.rushhour.highway.ui.screens.GameScreen
import com.rushhour.highway.ui.screens.HomeScreen
import com.rushhour.highway.ui.screens.HowToPlayScreen
import com.rushhour.highway.ui.screens.MissionsScreen
import com.rushhour.highway.ui.screens.PauseOverlay
import com.rushhour.highway.ui.screens.SettingsScreen
import com.rushhour.highway.ui.screens.ShopScreen
import com.rushhour.highway.ui.screens.SplashScreen
import com.rushhour.highway.ui.theme.MAX_FONT_SCALE
import com.rushhour.highway.ui.theme.PixelTheme
import com.rushhour.highway.ui.theme.uiScale

/** Connects platform events (background, back button) and the platform's exit to the app. */
class AppController(
    /** Closes the app; null where the platform has no exit (iOS), which also hides the Exit button. */
    val exitApp: (() -> Unit)? = null,
    /** Hides (true) or shows the status bar. */
    val setFullScreen: (Boolean) -> Unit = {},
    /** Keeps the screen from dimming and locking (true), or leaves that to the phone. */
    val setKeepScreenOn: (Boolean) -> Unit = {},
) {
    internal var onBackground: () -> Unit = {}
    internal var onBack: () -> Unit = {}
    fun appWentToBackground() = onBackground()
    fun backPressed() = onBack()
}

/** Draws the content smaller on small phones and bigger on tablets; see [uiScale]. */
@Composable
private fun ScaledToScreen(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val d = LocalDensity.current
        val scaled = Density(d.density * uiScale(maxWidth.value, maxHeight.value), minOf(d.fontScale, MAX_FONT_SCALE))
        CompositionLocalProvider(LocalDensity provides scaled, content = content)
    }
}

/** Composition root: wires platform services into [AppViewModel] and shows the current screen. */
@Composable
fun App(
    store: KeyValueStore,
    calendar: Calendar,
    controller: AppController = remember { AppController() },
    audio: GameAudio = NoAudio,
    deviceHaptics: Haptics = NoHaptics,
) {
    val vm = remember {
        AppViewModel(KeyValueGameRepository(store), calendar, audio, deviceHaptics, exitApp = { controller.exitApp?.invoke() })
    }
    // Re-sync sound whenever the Sound or Music setting or the driving state changes. snapshotFlow tracks the
    // state that syncAudio reads; a plain SideEffect here would not rerun when the screen changes.
    LaunchedEffect(vm) {
        snapshotFlow { Triple(vm.settings.soundOn, vm.inGame, vm.musicPlaying) }.collect { vm.syncAudio() }
    }
    LaunchedEffect(vm, controller) { snapshotFlow { vm.fullScreen }.collect { controller.setFullScreen(it) } }
    LaunchedEffect(vm, controller) { snapshotFlow { vm.keepScreenOn }.collect { controller.setKeepScreenOn(it) } }
    controller.onBackground = vm::appWentToBackground
    controller.onBack = vm::onBack

    PixelTheme {
        ScaledToScreen {
            when (vm.screen) {
                Screen.Splash -> SplashScreen(onFinished = vm::onSplashFinished)

                Screen.Home -> HomeScreen(
                    paint = vm.garage.paint,
                    canResume = vm.canResume,
                    bestMeters = vm.bestScore,
                    coins = vm.coins,
                    unit = vm.settings.distanceUnit,
                    onResume = vm::resumeSavedRun,
                    onNewGame = vm::newGame,
                    onShop = vm::openShop,
                    onMissions = vm::openMissions,
                    onHowToPlay = vm::openHowToPlay,
                    onSettings = vm::openSettings,
                    onExit = if (controller.exitApp != null) vm::requestExit else null,
                )

                Screen.HowToPlay -> HowToPlayScreen(vm.garage, onGuidedRun = vm::guidedRun, onBack = vm::backToHome)

                Screen.Settings -> SettingsScreen(
                    settings = vm.settings,
                    onChange = vm::updateSettings,
                    onBack = vm::backToHome,
                )

                Screen.Missions -> MissionsScreen(vm.missions, vm.settings.distanceUnit, onBack = vm::backToHome)

                Screen.Shop -> ShopScreen(
                    coins = vm.coins,
                    garage = vm.garage,
                    status = vm::shopStatus,
                    onItem = vm::onShopItem,
                    onBack = vm::backToHome,
                )

                Screen.Game -> {
                    GameScreen(
                        session = vm.run,
                        unit = vm.settings.distanceUnit,
                        seasonSetting = vm.settings.season,
                        timeSetting = vm.settings.time,
                        vehicle = vm.garage.vehicle,
                        paint = vm.garage.paint,
                        reduceFlashing = vm.settings.reduceFlashing,
                        paused = vm.paused,
                        audio = audio,
                        haptics = vm.haptics,
                        onPause = vm::pause,
                        onGameOver = vm::onGameOver,
                    )
                    if (vm.paused) {
                        PauseOverlay(
                            missions = vm.missions,
                            unit = vm.settings.distanceUnit,
                            onResume = vm::resumeFromPause,
                            onRestart = vm::restart,
                            onHome = vm::homeFromPause,
                        )
                    }
                }

                Screen.GameOver -> {
                    val engine = vm.run.engine
                    GameOverScreen(
                        distanceMeters = (engine?.distance ?: 0f).toDouble(),
                        elapsedSeconds = (engine?.stats?.elapsedSeconds ?: 0f).toDouble(),
                        nearMisses = engine?.stats?.nearMisses ?: 0,
                        coinsEarned = engine?.stats?.coins ?: 0,
                        coinsTotal = vm.coins,
                        missionCoins = vm.missionCoins,
                        bestMeters = vm.bestScore,
                        isNewBest = vm.isNewBest,
                        metersToBest = vm.metersToBest,
                        unit = vm.settings.distanceUnit,
                        onPlayAgain = vm::playAgain,
                        onShop = vm::openShop,
                        onHome = vm::backToHome,
                    )
                }
            }
            vm.pendingPurchase?.let { item ->
                PixelConfirmDialog(
                    message = "Buy ${item.label}\nfor ${item.price} coins?",
                    onYes = vm::confirmPurchase,
                    onNo = vm::cancelPurchase,
                )
            }
            if (vm.showExitConfirm) {
                PixelConfirmDialog(
                    message = "Exit the game?",
                    onYes = vm::confirmExit,
                    onNo = vm::cancelExit,
                )
            }
        }
    }
}
