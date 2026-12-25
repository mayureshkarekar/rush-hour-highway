package com.rushhour.highway.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rushhour.highway.domain.engine.MenuConfig
import com.rushhour.highway.presentation.MenuCar
import com.rushhour.highway.presentation.MenuStreet
import com.rushhour.highway.presentation.Signal
import com.rushhour.highway.ui.theme.Pixel

private class House(val w: Int, val h: Int, val color: Color)

private val Houses = listOf(
    House(22, 34, Color(0xFF4A5A86)), House(18, 48, Color(0xFF7A4B5E)), House(26, 28, Color(0xFF4F6B5A)),
    House(20, 54, Color(0xFF5B4A86)), House(24, 38, Color(0xFF8A6A4A)), House(18, 30, Color(0xFF3F6A80)),
    House(24, 46, Color(0xFF6E4A70)),
)
private val OtherCars = listOf(Color(0xFF2F80ED), Color(0xFFF2C230), Color(0xFF3DAA5C))
private const val LANE_H = 14f

/** Buildings, a traffic signal and passing cars along the bottom, as pixel icons. One car has the player's colour. */
@Composable
fun MenuStreetArt(playerColor: Color, modifier: Modifier = Modifier) {
    val street = remember { MenuStreet() }
    LaunchedEffect(street) { while (true) withFrameNanos(street::onFrame) }
    Canvas(modifier.navigationBarsPadding().clipToBounds()) {
        street.frame // redraw every frame
        val px = 2.5.dp.toPx().toInt().coerceAtLeast(1).toFloat() // whole screen pixels, so edges stay sharp
        street.resize(size.width / px)
        fun r(c: Color, x: Float, y: Float, w: Float, h: Float) = drawRect(c, Offset(x.toInt() * px, y.toInt() * px), Size(w * px, h * px))
        val ground = size.height / px - LANE_H * 2 - 4
        drawBuildings(street.width, ground, ::r)
        drawSignal(street, ground, ::r)
        street.cars.forEachIndexed { i, car -> drawCar(car, street.width, ground, if (i == 0) playerColor else OtherCars[(i - 1) % OtherCars.size], ::r) }
    }
}

private typealias Block = (Color, Float, Float, Float, Float) -> Unit

private fun drawBuildings(width: Float, ground: Float, r: Block) {
    var x = 2f
    var i = 0
    while (x < width) {
        val b = Houses[i % Houses.size]
        val top = ground - b.h
        r(b.color, x, top, b.w.toFloat(), b.h.toFloat())
        r(Pixel.Border.copy(alpha = 0.5f), x - 1, top - 2, b.w + 2f, 2f) // roof ledge
        for (wy in 4 until b.h - 8 step 7) for (wx in 3 until b.w - 4 step 5) {
            val lit = (wx * 7 + wy * 3 + i * 5) % 4 != 0
            r(if (lit) Color(0xFFFFD98A) else Color(0xFF2A2440), x + wx, top + wy, 3f, 4f)
        }
        r(Color(0xFF2A2440), x + b.w / 2 - 2, ground - 6, 4f, 6f) // door
        x += b.w + if (i == 0) 16 else 3 // room for the signal after the first one
        i++
    }
}

private fun drawSignal(street: MenuStreet, ground: Float, r: Block) {
    val x = MenuConfig.SIGNAL_X - 4
    val top = ground - 34
    r(Color(0xFF8A84A0), x + 3, top + 20, 2f, 16f) // post
    r(Color(0xFF8A84A0), x + 1, ground + 1, 6f, 2f)
    r(Pixel.Border, x - 1, top - 1, 10f, 22f)
    r(Color(0xFF15111F), x, top, 8f, 20f)
    listOf(Signal.Red to Color(0xFFFF4040), Signal.Yellow to Color(0xFFFFC928), Signal.Green to Color(0xFF3DDC84)).forEachIndexed { i, (s, c) ->
        r(if (street.signal == s) c else c.copy(alpha = 0.18f), x + 2, top + 2 + i * 6, 4f, 4f)
    }
}

/** Seen from the side, facing its driving direction. */
private fun drawCar(car: MenuCar, width: Float, ground: Float, body: Color, r: Block) {
    val top = ground + 4 + (1 - car.lane) * LANE_H
    val right = car.lane == 0
    // Part at [at] pixels behind the front bumper.
    fun part(c: Color, at: Float, y: Float, w: Float, h: Float) =
        r(c, if (right) car.front - at - w else width - car.front + at, top + y, w, h)
    val glass = Color(0xFF99DDFF)
    part(body, 0f, 4f, MenuConfig.CAR_W, 4f)
    part(body, 6f, 0f, 11f, 4f)
    part(glass, 7f, 1f, 4f, 3f); part(glass, 12f, 1f, 4f, 3f)
    part(Color(0xFFFFFFCC), 0f, 4f, 2f, 2f)
    part(Color(0xFFFF3333), MenuConfig.CAR_W - 1, 4f, 1f, 2f)
    for (wheel in listOf(3f, 14f)) { part(Color.Black, wheel, 6f, 5f, 5f); part(Color(0xFFB8B8C8), wheel + 2, 8f, 1f, 1f) }
}
