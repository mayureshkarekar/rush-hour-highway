package com.rushhour.highway.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rushhour.highway.ui.components.PixelButton
import com.rushhour.highway.ui.components.PixelPanel
import com.rushhour.highway.ui.components.menuWidth
import com.rushhour.highway.ui.components.PixelScreen
import com.rushhour.highway.ui.theme.Pixel

private val SECTIONS = listOf(
    "Goal" to listOf("Drive as far as you can.", "Crashing costs health. At 0 the run is over."),
    "Controls" to listOf(
        "The car drives forward by itself.",
        "Arrows (bottom corners) - steer",
        "BRK (left) - hold to slow down",
        "NOS (right) - hold for a boost",
        "Pause button (top right) - pause",
    ),
    "Tips" to listOf(
        "Repair kits appear every 1000 m (+50 health).",
        "Nitro empties fast and refills slowly.",
        "Car colour tells its speed: blue is slow, then green, yellow, purple.",
        "Orange cars change lanes without warning.",
        "Trucks and buses are slow and long; cars overtake them.",
        "Tractors crawl along the road edge.",
        "The road edge slows you down, then costs health.",
        "Watch for cones, barrels and barriers on the lane lines.",
        "The road is clear for the first few seconds.",
        "3 crashes in 5 s moves you to a clear lane.",
        "Pass close to cars for bonus distance.",
        "Traffic gets denser the farther you go.",
        "Seasons and time of day change as you drive.",
    ),
)

@Composable
fun HowToPlayScreen(onBack: () -> Unit) {
    PixelScreen(title = "How to Play") {
        PixelPanel(Modifier.menuWidth().weightless()) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SECTIONS.forEach { (heading, lines) ->
                    Text(heading.uppercase(), style = MaterialTheme.typography.titleMedium, color = Pixel.Accent)
                    Spacer(Modifier.height(8.dp))
                    lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = Pixel.Text, modifier = Modifier.padding(bottom = 6.dp)) }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        PixelButton("Back", onBack)
    }
}

private fun Modifier.weightless() = this.height(420.dp)
