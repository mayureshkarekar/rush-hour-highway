package com.rushhour.highway.ui.screens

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
    onHowToPlay: () -> Unit,
    onSettings: () -> Unit,
    /** Shown only where the platform can close the app (Android). */
    onExit: (() -> Unit)? = null,
) {
    MenuStreetArt(Color(paint.argb), Modifier.fillMaxSize().background(Pixel.Background))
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
