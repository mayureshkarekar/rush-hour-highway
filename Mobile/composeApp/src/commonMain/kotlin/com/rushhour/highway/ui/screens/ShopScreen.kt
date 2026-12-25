package com.rushhour.highway.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import com.rushhour.highway.domain.model.Garage
import com.rushhour.highway.domain.model.Paint
import com.rushhour.highway.domain.model.Scene
import com.rushhour.highway.domain.model.ShopItem
import com.rushhour.highway.domain.model.Vehicle
import com.rushhour.highway.presentation.ShopStatus
import com.rushhour.highway.ui.components.CoinCount
import com.rushhour.highway.ui.components.PixelButton
import com.rushhour.highway.ui.components.PixelIcon
import com.rushhour.highway.ui.components.PixelChip
import com.rushhour.highway.ui.components.PixelScreen
import com.rushhour.highway.ui.components.menuWidth
import com.rushhour.highway.ui.game.GameRenderer.drawPlayerCar
import com.rushhour.highway.ui.game.GameRenderer.drawScenePreview
import com.rushhour.highway.ui.theme.Pixel

private enum class ShopTab(val label: String, val items: List<ShopItem>) {
    Vehicles("Cars", Vehicle.entries), Colours("Colours", Paint.entries), Scenes("Scenes", Scene.entries)
}

@Composable
fun ShopScreen(
    coins: Long,
    garage: Garage,
    status: (ShopItem) -> ShopStatus,
    onItem: (ShopItem) -> Unit,
    onBack: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(ShopTab.Vehicles) }
    PixelScreen(title = "Shop") {
        CoinCount(coins)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShopTab.entries.forEach { t -> PixelChip(t.label, selected = t == tab) { tab = t } }
        }
        Spacer(Modifier.height(16.dp))
        // Shrinks and scrolls on small screens, so Back stays visible. Each tab starts at the top.
        key(tab) {
            Column(
                Modifier.weight(1f, fill = false).menuWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                tab.items.forEach { ShopRow(it, garage, status(it)) { onItem(it) } }
                if (tab == ShopTab.Scenes) {
                    Text(
                        "Your next new game starts in a scene that is on.",
                        style = MaterialTheme.typography.bodyMedium, color = Pixel.TextDim,
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        PixelButton("Back", onBack, icon = PixelIcon.Back)
    }
}

@Composable
private fun ShopRow(item: ShopItem, garage: Garage, status: ShopStatus, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(Pixel.Panel)
            .border(3.dp, if (status == ShopStatus.InUse) Pixel.Good else Pixel.Border)
            .clickable(enabled = status != ShopStatus.TooExpensive, onClick = onClick)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Preview(item, garage)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(item.label.uppercase(), style = MaterialTheme.typography.titleMedium, color = Pixel.Text)
            when (status) {
                ShopStatus.InUse -> StatusText(if (item is Scene) "On" else "In use", Pixel.Good)
                ShopStatus.Owned -> StatusText(if (item is Scene) "Off - tap for on" else "Tap to use", Pixel.TextDim)
                ShopStatus.Affordable -> CoinCount(item.price.toLong())
                ShopStatus.TooExpensive -> CoinCount(item.price.toLong(), color = Pixel.TextDim)
            }
        }
    }
}

@Composable
private fun StatusText(text: String, color: Color) =
    Text(text.uppercase(), style = MaterialTheme.typography.bodyMedium, color = color)

/** Cars show in the chosen colour, colours on the chosen car. */
@Composable
private fun Preview(item: ShopItem, garage: Garage) {
    Canvas(Modifier.size(width = 72.dp, height = 64.dp).background(Pixel.Road).clipToBounds()) {
        val s = size.height / 64f
        scale(s, pivot = Offset.Zero) {
            when (item) {
                is Vehicle -> drawPlayerCar(36f, 32f, item, Color(garage.paint.argb), nitro = false)
                is Paint -> drawPlayerCar(36f, 32f, garage.vehicle, Color(item.argb), nitro = false)
                is Scene -> drawScenePreview(item.zone, 72f, 64f)
            }
        }
    }
}
