package com.rushhour.highway.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rushhour.highway.ui.theme.Pixel

/** Menu icons as [SIZE] x [SIZE] pixels: # takes the text colour, o and x are the gold and rim of the coin. */
enum class PixelIcon(drawing: String) {
    Play(
        """
        ............
        ..##........
        ..####......
        ..######....
        ..########..
        ..#########.
        ..#########.
        ..########..
        ..######....
        ..####......
        ..##........
        ............
        """,
    ),
    Car(
        """
        ............
        ...######...
        ..########..
        ###......###
        ###......###
        ..########..
        ..########..
        ..########..
        ###......###
        ############
        ..########..
        ............
        """,
    ),
    Coin(
        """
        ............
        ...xxxxxx...
        ..xoooooox..
        .xoooxxooox.
        .xoooxxooox.
        .xoooxxooox.
        .xoooxxooox.
        .xoooxxooox.
        .xoooxxooox.
        ..xoooooox..
        ...xxxxxx...
        ............
        """,
    ),
    Help(
        """
        ............
        ...######...
        ..########..
        ..##....##..
        ........##..
        ......####..
        .....###....
        .....##.....
        ............
        .....##.....
        .....##.....
        ............
        """,
    ),
    Gear(
        """
        .....##.....
        .##.####.##.
        .##########.
        ..########..
        .####..####.
        ####....####
        ####....####
        .####..####.
        ..########..
        .##########.
        .##.####.##.
        .....##.....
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
    ),
    Home(
        """
        .....##.....
        ....####....
        ...######...
        ..########..
        .##########.
        ############
        .##########.
        .###....###.
        .###....###.
        .###....###.
        .###....###.
        ............
        """,
    ),
    Restart(
        """
        ............
        ...#####..#.
        ..#######.#.
        .###...####.
        .##.....###.
        .##....####.
        .##.........
        .##......##.
        .###....###.
        ..########..
        ...######...
        ............
        """,
    ),
    Back(
        """
        ............
        .....##.....
        ....###.....
        ...###......
        ..#########.
        .##########.
        .##########.
        ..#########.
        ...###......
        ....###.....
        .....##.....
        ............
        """,
    );

    val rows: List<String> = drawing.trimIndent().trim().lines()

    companion object { const val SIZE = 12 }
}

@Composable
fun PixelIconImage(icon: PixelIcon, modifier: Modifier = Modifier, size: Dp = 24.dp, color: Color = Pixel.Text) {
    Canvas(modifier.size(size)) {
        // Whole screen pixels per icon pixel, so no gaps show between them.
        val px = (this.size.width / PixelIcon.SIZE).toInt().coerceAtLeast(1).toFloat()
        icon.rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, c ->
                val fill = when (c) { '#' -> color; 'o' -> Color(0xFFFFC928); 'x' -> Color(0xFF7A4B00); else -> null }
                if (fill != null) drawRect(fill, Offset(x * px, y * px), Size(px, px))
            }
        }
    }
}
