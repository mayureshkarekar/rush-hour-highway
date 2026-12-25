package com.rushhour.highway.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.rushhour.highway.domain.engine.MenuConfig
import com.rushhour.highway.domain.model.Paint
import com.rushhour.highway.domain.model.Vehicle
import com.rushhour.highway.presentation.MenuDrive
import com.rushhour.highway.ui.game.GameRenderer.drawWorld
import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.ui.format.formatDistance
import com.rushhour.highway.ui.components.CoinCount
import com.rushhour.highway.ui.components.PixelButton
import com.rushhour.highway.ui.components.PixelIcon
import com.rushhour.highway.ui.components.PixelScreen
import com.rushhour.highway.ui.theme.Pixel

@Composable
fun HomeScreen(
    drive: MenuDrive,
    vehicle: Vehicle,
    paint: Paint,
    reduceFlashing: Boolean,
    canResume: Boolean,
    bestMeters: Long,
    coins: Long,
    unit: DistanceUnit,
    onResume: () -> Unit,
    onNewGame: () -> Unit,
    onShop: () -> Unit,
    onHowToPlay: () -> Unit,
    onSettings: () -> Unit,
    /** Shown only where the platform can close the app (Android). */
    onExit: (() -> Unit)? = null,
) {
    MenuRoad(drive, vehicle, paint, reduceFlashing)
    PixelScreen(title = "Rush Hour Highway", background = Color.Transparent) {
        Text("BEST ${formatDistance(bestMeters.toDouble(), unit)}", style = MaterialTheme.typography.bodyLarge, color = Pixel.Text)
        Spacer(Modifier.height(28.dp))
        if (canResume) {
            PixelButton("Resume", onResume, color = Pixel.Primary)
            Spacer(Modifier.height(14.dp))
        }
        PixelButton("New Game", onNewGame, color = if (canResume) Pixel.Panel else Pixel.Primary)
        Spacer(Modifier.height(14.dp))
        PixelButton("Shop", onShop, icon = PixelIcon.Coin)
        Spacer(Modifier.height(14.dp))
        PixelButton("How to Play", onHowToPlay)
        Spacer(Modifier.height(14.dp))
        PixelButton("Settings", onSettings)
    }
    // Wallet and Exit, top right.
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), contentAlignment = Alignment.TopEnd) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CoinCount(coins)
            if (onExit != null) PixelButton("Exit", onExit, Modifier.size(44.dp), icon = PixelIcon.Exit, iconOnly = true)
        }
    }
}

/** The game driving itself, dimmed so the menu stands out. */
@Composable
private fun MenuRoad(drive: MenuDrive, vehicle: Vehicle, paint: Paint, steady: Boolean) {
    LaunchedEffect(drive) { while (true) withFrameNanos(drive::onFrame) }
    Canvas(Modifier.fillMaxSize().background(Pixel.Background).clipToBounds().onSizeChanged { drive.resize(it.width, it.height) }) {
        drive.frame // redraw every frame
        val engine = drive.engine ?: return@Canvas
        scale(drive.scale, pivot = Offset.Zero) {
            drawWorld(engine, drive.environment, engine.stats.elapsedSeconds, vehicle, paint, steady)
        }
        drawRect(Pixel.Background.copy(alpha = MenuConfig.DIM))
    }
}
