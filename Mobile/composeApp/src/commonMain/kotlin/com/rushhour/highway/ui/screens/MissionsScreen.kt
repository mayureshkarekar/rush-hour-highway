package com.rushhour.highway.ui.screens

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.domain.model.Mission
import com.rushhour.highway.domain.model.MissionBoard
import com.rushhour.highway.ui.components.CoinCount
import com.rushhour.highway.ui.components.PixelButton
import com.rushhour.highway.ui.components.PixelPanel
import com.rushhour.highway.ui.components.PixelProgressBar
import com.rushhour.highway.ui.components.PixelScreen
import com.rushhour.highway.ui.components.menuWidth
import com.rushhour.highway.ui.format.missionProgress
import com.rushhour.highway.ui.format.missionText
import com.rushhour.highway.ui.theme.Pixel

@Composable
fun MissionsScreen(board: MissionBoard, unit: DistanceUnit, onBack: () -> Unit) {
    PixelScreen(title = "Missions") {
        // Shrinks and scrolls on small screens, so Back stays visible.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) {
            MissionPanel("Daily challenge", listOf(board.daily), unit)
            MissionPanel("Missions", board.active, unit)
        }
        Spacer(Modifier.height(16.dp))
        Text("Done missions are replaced after the run.", style = MaterialTheme.typography.bodyMedium, color = Pixel.TextDim, modifier = Modifier.menuWidth())
        Spacer(Modifier.height(20.dp))
        PixelButton("Back", onBack)
    }
}

@Composable
private fun MissionPanel(title: String, missions: List<Mission>, unit: DistanceUnit) {
    PixelPanel(Modifier.menuWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Text(title.uppercase(), style = MaterialTheme.typography.titleMedium, color = Pixel.Accent)
            missions.forEach { MissionItem(it, unit) }
        }
    }
}

@Composable
private fun MissionItem(m: Mission, unit: DistanceUnit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(missionText(m, unit), style = MaterialTheme.typography.bodyLarge, color = if (m.done) Pixel.TextDim else Pixel.Text)
        PixelProgressBar(m.progress.toFloat() / m.target)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (m.done) Text("DONE", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Pixel.Good)
            else Text(missionProgress(m, unit), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Pixel.TextDim)
            CoinCount(m.reward.toLong(), prefix = "+")
        }
    }
}

/** Short list for the pause panel. */
@Composable
fun MissionSummary(board: MissionBoard, unit: DistanceUnit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        for (m in board.all) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(missionText(m, unit), style = MaterialTheme.typography.bodyMedium, color = Pixel.Text)
            Text(if (m.done) "DONE" else missionProgress(m, unit), style = MaterialTheme.typography.bodyMedium, color = if (m.done) Pixel.Good else Pixel.TextDim)
        }
    }
}
