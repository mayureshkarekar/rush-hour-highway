package com.rushhour.highway.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rushhour.highway.ui.theme.Pixel
import kotlin.math.roundToInt

/** Menu icons as [SIZE] x [SIZE] pixels: # takes the text colour; x, o, h and s are the rim, gold, highlight and shade of the coin. */
enum class PixelIcon(drawing: String) {
    Coin(
        """
        ....xxxx....
        ..xxhhooxx..
        .xhhooooosx.
        .xhooxxooox.
        xhoooxxoooox
        xhoooxxoooox
        xooooxxoooox
        xooooxxooosx
        .xoooxxoosx.
        .xooooosssx.
        ..xxoossxx..
        ....xxxx....
        """,
    ),
    Exit(
        """
        .######.....
        .#....#.....
        .#....#.#...
        .#......##..
        .#..#######.
        .#..########
        .#..########
        .#..#######.
        .#......##..
        .#....#.#...
        .#....#.....
        .######.....
        """,
    );

    val rows: List<String> = drawing.trimIndent().trim().lines()

    companion object { const val SIZE = 12 }
}

private val CoinColors = mapOf(
    'x' to Color(0xFFD97E00), 'o' to Color(0xFFFFC928), 'h' to Color(0xFFFFF0A0), 's' to Color(0xFFF2A60C),
)

/** Draws [icon] into the given area. The coin on the road, in the counters and on the Shop button all come from here. */
fun DrawScope.drawPixelIcon(icon: PixelIcon, topLeft: Offset, size: Size, color: Color = Pixel.Text, alpha: Float = 1f) {
    val w = size.width / PixelIcon.SIZE
    val h = size.height / PixelIcon.SIZE
    icon.rows.forEachIndexed { y, row ->
        row.forEachIndexed { x, c ->
            val fill = if (c == '#') color else CoinColors[c]
            if (fill != null) drawRect(fill, topLeft + Offset(x * w, y * h), Size(w, h), alpha = alpha)
        }
    }
}

@Composable
fun PixelIconImage(icon: PixelIcon, modifier: Modifier = Modifier, size: Dp = 16.dp, color: Color = Pixel.Text) {
    Canvas(modifier.size(size)) {
        // Whole screen pixels per icon pixel, so edges stay sharp.
        val side = (this.size.width / PixelIcon.SIZE).roundToInt().coerceAtLeast(1) * PixelIcon.SIZE.toFloat()
        drawPixelIcon(icon, Offset((this.size.width - side) / 2, (this.size.height - side) / 2), Size(side, side), color)
    }
}
