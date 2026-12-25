package com.rushhour.highway.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.model.SeasonSetting
import com.rushhour.highway.domain.model.TimeSetting
import com.rushhour.highway.ui.components.PixelButton
import com.rushhour.highway.ui.components.PixelPanel
import com.rushhour.highway.ui.components.menuWidth
import com.rushhour.highway.ui.components.PixelScreen
import com.rushhour.highway.ui.theme.Pixel

@Composable
fun SettingsScreen(settings: GameSettings, onChange: (GameSettings) -> Unit, onBack: () -> Unit) {
    PixelScreen(title = "Settings") {
        // Shrinks and scrolls on small screens, so Back stays visible.
        PixelPanel(Modifier.weight(1f, fill = false).menuWidth()) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ToggleRow("Sound", settings.soundOn) { onChange(settings.copy(soundOn = it)) }
                ToggleRow("Vibration", settings.vibrationOn) { onChange(settings.copy(vibrationOn = it)) }
                ToggleRow("Less flashing", settings.reduceFlashing) { onChange(settings.copy(reduceFlashing = it)) }
                Spacer(Modifier.height(10.dp))
                ChoiceRow("Difficulty", Difficulty.entries, settings.difficulty, { it.label }) { onChange(settings.copy(difficulty = it)) }
                ChoiceRow("Season", SeasonSetting.entries, settings.season, { it.label }) { onChange(settings.copy(season = it)) }
                ChoiceRow("Time", TimeSetting.entries, settings.time, { it.label }) { onChange(settings.copy(time = it)) }
                ChoiceRow("Distance", DistanceUnit.entries, settings.distanceUnit, { it.label }) { onChange(settings.copy(distanceUnit = it)) }
            }
        }
        Spacer(Modifier.height(20.dp))
        PixelButton("Back", onBack)
    }
}

@Composable
private fun ToggleRow(label: String, on: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label.uppercase(), style = MaterialTheme.typography.titleMedium, color = Pixel.Text)
        Chip(if (on) "ON" else "OFF", selected = on) { onToggle(!on) }
    }
}

@Composable
private fun <T> ChoiceRow(label: String, options: List<T>, selected: T, name: (T) -> String, onSelect: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(label.uppercase(), style = MaterialTheme.typography.titleMedium, color = Pixel.Text)
        Spacer(Modifier.height(8.dp))
        // Wraps manually in rows of 3 to stay readable on narrow phones.
        options.chunked(3).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                rowItems.forEach { opt -> Chip(name(opt), selected = opt == selected) { onSelect(opt) } }
            }
        }
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.bodyMedium,
        color = if (selected) Pixel.Background else Pixel.Text,
        modifier = Modifier
            .background(if (selected) Pixel.Accent else Pixel.Background)
            .border(2.dp, if (selected) Pixel.Accent else Pixel.TextDim)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    )
}
