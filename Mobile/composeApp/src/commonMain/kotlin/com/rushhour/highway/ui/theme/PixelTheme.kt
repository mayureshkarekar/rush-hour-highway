package com.rushhour.highway.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.rushhour.highway.resources.Res
import com.rushhour.highway.resources.press_start_2p
import org.jetbrains.compose.resources.Font

/** Limited retro palette. */
object Pixel {
    val Background = Color(0xFF14101E)
    val Panel = Color(0xFF241C35)
    val Border = Color(0xFFF4E9C8)
    val Shadow = Color(0xFF000000)
    val Text = Color(0xFFF4E9C8)
    val TextDim = Color(0xFF9C93B0)
    val Accent = Color(0xFFFFD23F)   // titles, highlights
    val Primary = Color(0xFFE63946)  // main buttons / player car red
    val Health = Color(0xFFE63946)
    val Nitro = Color(0xFF00E5FF)
    val Good = Color(0xFF3DDC84)
    val Grass = Color(0xFF2D5420)
    val Road = Color(0xFF3A3A3A)
}

/** Press Start 2P (SIL OFL 1.1), bundled in composeResources/font. */
@Composable
fun pixelFont(): FontFamily = FontFamily(Font(Res.font.press_start_2p))

// Press Start 2P is wide and has a single weight, so sizes are smaller than a normal font
// and weight stays Normal (no fake bold).
private fun style(font: FontFamily, size: Int, lineHeight: Int = size + 6) =
    TextStyle(fontFamily = font, fontWeight = FontWeight.Normal, fontSize = size.sp, lineHeight = lineHeight.sp)

@Composable
private fun pixelTypography(): Typography {
    val f = pixelFont()
    return Typography(
        displayLarge = style(f, 26),
        headlineMedium = style(f, 18),
        titleLarge = style(f, 15),
        titleMedium = style(f, 12),
        bodyLarge = style(f, 11, 18),
        bodyMedium = style(f, 9, 15),
        labelLarge = style(f, 11),
    )
}

@Composable
fun PixelTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Pixel.Background,
            surface = Pixel.Panel,
            primary = Pixel.Primary,
            onPrimary = Pixel.Text,
            onBackground = Pixel.Text,
            onSurface = Pixel.Text,
        ),
        typography = pixelTypography(),
        content = content,
    )
}
