package com.rushhour.highway.ui.screens

import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.domain.model.MissionBoard
import com.rushhour.highway.ui.components.PixelButton
import com.rushhour.highway.ui.components.PixelConfirmDialog
import com.rushhour.highway.ui.components.PixelPanel
import com.rushhour.highway.ui.components.menuWidth
import androidx.compose.foundation.layout.fillMaxWidth
import com.rushhour.highway.ui.theme.Pixel

/** Overlay drawn on top of the frozen game. */
@Composable
fun PauseOverlay(missions: MissionBoard, unit: DistanceUnit, onResume: () -> Unit, onRestart: () -> Unit, onHome: () -> Unit) {
    var confirmRestart by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
        // Overlay has no PixelScreen padding, so add the outer 24dp here to match the menus.
        PixelPanel(Modifier.safeDrawingPadding().padding(horizontal = 24.dp, vertical = 12.dp).menuWidth()) {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("PAUSED", style = MaterialTheme.typography.headlineMedium, color = Pixel.Accent)
                Spacer(Modifier.height(20.dp))
                MissionSummary(missions, unit)
                Spacer(Modifier.height(20.dp))
                PixelButton("Resume", onResume, Modifier.fillMaxWidth(), color = Pixel.Primary)
                Spacer(Modifier.height(14.dp))
                PixelButton("Restart", { confirmRestart = true }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                PixelButton("Home", onHome, Modifier.fillMaxWidth())
            }
        }
    }
    if (confirmRestart) {
        PixelConfirmDialog(
            message = "Restart?\nCurrent run will be lost.\nYou keep your coins.",
            onYes = { confirmRestart = false; onRestart() },
            onNo = { confirmRestart = false },
        )
    }
}
