package com.rushhour.highway.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.ui.format.formatDistance
import com.rushhour.highway.ui.format.formatRunTime
import com.rushhour.highway.ui.components.PixelButton
import com.rushhour.highway.ui.components.PixelIcon
import com.rushhour.highway.ui.components.PixelPanel
import com.rushhour.highway.ui.components.PixelRow
import com.rushhour.highway.ui.components.PixelScreen
import com.rushhour.highway.ui.theme.Pixel

@Composable
fun GameOverScreen(
    distanceMeters: Double,
    elapsedSeconds: Double,
    nearMisses: Int,
    /** Collected in this run, and the wallet after adding them. */
    coinsEarned: Int,
    coinsTotal: Long,
    /** Earned with missions, on top of [coinsEarned]. */
    missionCoins: Int,
    bestMeters: Long,
    level: Difficulty,
    isNewBest: Boolean,
    /** Set when the run nearly beat the best. */
    metersToBest: Long?,
    unit: DistanceUnit,
    onPlayAgain: () -> Unit,
    onShop: () -> Unit,
    onHome: () -> Unit,
) {
    PixelScreen(title = "Game Over") {
        if (isNewBest) {
            Text("NEW BEST!", style = MaterialTheme.typography.titleLarge, color = Pixel.Good)
            Spacer(Modifier.height(16.dp))
        }
        if (metersToBest != null) {
            Text(
                "ONLY ${formatDistance(metersToBest.toDouble(), unit)}\nFROM YOUR BEST!",
                style = MaterialTheme.typography.titleMedium, color = Pixel.Accent, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
        }
        PixelPanel(Modifier.width(300.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PixelRow("Distance", formatDistance(distanceMeters, unit), valueColor = Pixel.Accent)
                PixelRow("Time", formatRunTime(elapsedSeconds))
                PixelRow("Near miss", nearMisses.toString())
                PixelRow("Coins", "+$coinsEarned", valueColor = Pixel.Accent)
                if (missionCoins > 0) PixelRow("Missions", "+$missionCoins", valueColor = Pixel.Good)
                PixelRow("Total coins", coinsTotal.toString())
                PixelRow("${level.label} best", formatDistance(bestMeters.toDouble(), unit))
            }
        }
        Spacer(Modifier.height(24.dp))
        PixelButton("Play Again", onPlayAgain, color = Pixel.Primary)
        Spacer(Modifier.height(14.dp))
        PixelButton("Shop", onShop, icon = PixelIcon.Coin)
        Spacer(Modifier.height(14.dp))
        PixelButton("Home", onHome)
    }
}
