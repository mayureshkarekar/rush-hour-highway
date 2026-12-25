package com.rushhour.highway.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import com.rushhour.highway.domain.engine.CarModel
import com.rushhour.highway.domain.engine.HealthPack
import com.rushhour.highway.domain.engine.Obstacle
import com.rushhour.highway.domain.engine.ObstacleType
import com.rushhour.highway.domain.engine.TrafficType
import com.rushhour.highway.domain.model.Garage
import com.rushhour.highway.ui.components.PixelButton
import com.rushhour.highway.ui.components.PixelIcon
import com.rushhour.highway.ui.components.PixelPanel
import com.rushhour.highway.ui.components.PixelScreen
import com.rushhour.highway.ui.components.drawPixelIcon
import com.rushhour.highway.ui.components.menuWidth
import com.rushhour.highway.ui.game.GameRenderer.drawObstacle
import com.rushhour.highway.ui.game.GameRenderer.drawPack
import com.rushhour.highway.ui.game.GameRenderer.drawPlayerCar
import com.rushhour.highway.ui.game.GameRenderer.drawVehicle
import com.rushhour.highway.ui.theme.Pixel

/** Width and height of a picture, in the game's own pixels. */
private const val PICTURE = 76f

/** What is on the road, in pictures. The controls are explained while driving, in the guided run. */
@Composable
fun HowToPlayScreen(garage: Garage, onGuidedRun: () -> Unit, onBack: () -> Unit) {
    PixelScreen(title = "How to Play") {
        // Shrinks and scrolls on small screens, so the buttons stay visible.
        PixelPanel(Modifier.weight(1f, fill = false).menuWidth()) {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
                Tip("Drive as far as you can. Crashes cost health.") { drawPlayerCar(38f, 38f, garage.vehicle, Color(garage.paint.argb), nitro = false) }
                Tip("Repair kit: +50 health. One every 1000 m.") { drawPack(HealthPack(38f, 38f)) }
                Tip("Collect coins and spend them in the shop.") { drawPixelIcon(PixelIcon.Coin, Offset(22f, 22f), Size(32f, 32f)) }
                Tip("Blue cars are slow, purple cars are fast.") { car(20f, CarModel.Blue.color); car(56f, CarModel.Purple.color) }
                Tip("Orange cars change lanes without warning.") { car(38f, TrafficType.Weaver.color, TrafficType.Weaver) }
                Tip("Close cut past a car: +15 m and coins. Keep going for more, up to x5.") {
                    car(24f, TrafficType.Taxi.color, TrafficType.Taxi)
                    drawPlayerCar(56f, 46f, garage.vehicle, Color(garage.paint.argb), nitro = false)
                }
                Tip("Cones, barrels and barriers stand between the lanes.") { drawObstacle(Obstacle(38f, 38f, ObstacleType.Barrier)) }
            }
        }
        Spacer(Modifier.height(20.dp))
        PixelButton("Guided run", onGuidedRun, color = Pixel.Primary)
        Spacer(Modifier.height(14.dp))
        PixelButton("Back", onBack)
    }
}

private fun DrawScope.car(x: Float, color: Long, type: TrafficType = TrafficType.Car) =
    drawVehicle(x, 38f, type.w, type.h, Color(color), type, nitro = false)

@Composable
private fun Tip(text: String, picture: DrawScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Canvas(Modifier.size(60.dp).background(Pixel.Road).clipToBounds()) {
            scale(size.width / PICTURE, pivot = Offset.Zero) { picture() }
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Pixel.Text)
    }
}
