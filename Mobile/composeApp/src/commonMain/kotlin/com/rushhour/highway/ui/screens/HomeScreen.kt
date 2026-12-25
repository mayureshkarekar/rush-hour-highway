package com.rushhour.highway.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.ui.format.formatDistance
import com.rushhour.highway.ui.components.CoinCount
import com.rushhour.highway.ui.components.PixelButton
import com.rushhour.highway.ui.components.PixelScreen
import com.rushhour.highway.ui.theme.Pixel

@Composable
fun HomeScreen(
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
    PixelScreen(title = "Rush Hour Highway") {
        Text("BEST ${formatDistance(bestMeters.toDouble(), unit)}", style = MaterialTheme.typography.bodyLarge, color = Pixel.TextDim)
        Spacer(Modifier.height(12.dp))
        CoinCount(coins)
        Spacer(Modifier.height(28.dp))
        if (canResume) {
            PixelButton("Resume", onResume, color = Pixel.Primary)
            Spacer(Modifier.height(14.dp))
        }
        PixelButton("New Game", onNewGame, color = if (canResume) Pixel.Panel else Pixel.Primary)
        Spacer(Modifier.height(14.dp))
        PixelButton("Shop", onShop)
        Spacer(Modifier.height(14.dp))
        PixelButton("How to Play", onHowToPlay)
        Spacer(Modifier.height(14.dp))
        PixelButton("Settings", onSettings)
        if (onExit != null) {
            Spacer(Modifier.height(14.dp))
            PixelButton("Exit", onExit)
        }
    }
}
