package com.rushhour.highway.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.domain.model.GameMode
import com.rushhour.highway.ui.components.PixelButton
import com.rushhour.highway.ui.components.PixelScreen
import com.rushhour.highway.ui.components.menuWidth
import com.rushhour.highway.ui.format.formatBest
import com.rushhour.highway.ui.theme.Pixel

private fun GameMode.description() = when (this) {
    GameMode.Classic -> "Drive as far as you can."
    GameMode.TimeAttack -> "Beat the clock. Checkpoints and near misses add time."
    GameMode.FuelRun -> "Pick up fuel cans. NOS burns more."
    GameMode.RivalRace -> "Be first at the finish. Near misses refill NOS."
}

/** Asks which mode to play, after New Game. */
@Composable
fun ModesScreen(bests: Map<GameMode, Long>, unit: DistanceUnit, onMode: (GameMode) -> Unit, onBack: () -> Unit) {
    PixelScreen(title = "Choose Mode") {
        // Shrinks and scrolls on small screens, so Back stays visible.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
            GameMode.entries.forEach { mode ->
                Column(
                    Modifier.menuWidth().background(Pixel.Panel).border(3.dp, Pixel.Border).clickable { onMode(mode) }.padding(16.dp),
                    Arrangement.spacedBy(8.dp),
                ) {
                    Text(mode.label.uppercase(), style = MaterialTheme.typography.titleMedium, color = Pixel.Accent)
                    Text(mode.description(), style = MaterialTheme.typography.bodyMedium, color = Pixel.Text)
                    Text("BEST ${formatBest(bests[mode] ?: 0, mode, unit)}", style = MaterialTheme.typography.bodyMedium, color = Pixel.TextDim)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        PixelButton("Back", onBack)
    }
}
