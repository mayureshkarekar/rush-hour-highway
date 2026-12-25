package com.rushhour.highway.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rushhour.highway.domain.model.Paint
import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.ui.format.formatDistance
import com.rushhour.highway.ui.components.CoinCount
import com.rushhour.highway.ui.components.MenuStreetArt
import com.rushhour.highway.ui.components.PixelButton
import com.rushhour.highway.ui.components.PixelChip
import com.rushhour.highway.ui.components.PixelIcon
import com.rushhour.highway.ui.components.PixelScreen
import com.rushhour.highway.ui.theme.Pixel

@Composable
fun HomeScreen(
    paint: Paint,
    canResume: Boolean,
    bestMeters: Long,
    coins: Long,
    unit: DistanceUnit,
    onResume: () -> Unit,
    onNewGame: () -> Unit,
    onShop: () -> Unit,
    onMissions: () -> Unit,
    onHowToPlay: () -> Unit,
    onSettings: () -> Unit,
    /** Shown only where the platform can close the app (Android). */
    onExit: (() -> Unit)? = null,
) {
    MenuStreetArt(Color(paint.argb), Modifier.fillMaxSize().background(Pixel.Background))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Too low to centre the menu between the top corners and the street: start right below the corners.
        val low = maxHeight < 830.dp
        val button = if (low) 48.dp else 56.dp
        PixelScreen(
            title = "Rush Hour Highway", background = Color.Transparent, scrolls = true,
            modifier = if (low) Modifier.padding(top = 36.dp) else Modifier,
            verticalArrangement = if (low) Arrangement.Top else Arrangement.Center,
        ) {
            Text("BEST ${formatDistance(bestMeters.toDouble(), unit)}", style = MaterialTheme.typography.bodyLarge, color = Pixel.Text)
            Spacer(Modifier.height(20.dp))
            if (canResume) {
                PixelButton("Resume", onResume, color = Pixel.Primary, height = button)
                Spacer(Modifier.height(10.dp))
            }
            PixelButton("New Game", onNewGame, color = if (canResume) Pixel.Panel else Pixel.Primary, height = button)
            Spacer(Modifier.height(10.dp))
            PixelButton("Shop", onShop, icon = PixelIcon.Coin, height = button)
            Spacer(Modifier.height(10.dp))
            PixelButton("How to Play", onHowToPlay, height = button)
            Spacer(Modifier.height(10.dp))
            PixelButton("Settings", onSettings, height = button)
            if (onExit != null) {
                Spacer(Modifier.height(10.dp))
                PixelButton("Exit", onExit, icon = PixelIcon.Exit, height = button)
            }
            if (!low) Spacer(Modifier.height(112.dp)) // lifts the centered menu clear of the buildings below
        }
    }
    // Missions top left, wallet top right.
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        PixelChip("Missions", selected = false, onMissions)
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), contentAlignment = Alignment.TopEnd) {
        CoinCount(coins)
    }
}
