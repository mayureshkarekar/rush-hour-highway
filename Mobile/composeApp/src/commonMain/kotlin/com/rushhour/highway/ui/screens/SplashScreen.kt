package com.rushhour.highway.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.FilterQuality
import com.rushhour.highway.resources.Res
import com.rushhour.highway.resources.logo
import org.jetbrains.compose.resources.imageResource
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rushhour.highway.ui.components.PixelProgressBar
import com.rushhour.highway.ui.components.PixelScreen
import com.rushhour.highway.ui.theme.Pixel
import kotlinx.coroutines.delay

private const val SEGMENTS = 12

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        // Data loading is synchronous and fast; the bar fills block by block for the retro feel.
        for (i in 1..SEGMENTS) {
            delay(90)
            progress = i / SEGMENTS.toFloat()
        }
        delay(200)
        onFinished()
    }
    PixelScreen(title = null) {
        Image(
            bitmap = imageResource(Res.drawable.logo),
            contentDescription = "Rush Hour Highway logo",
            filterQuality = FilterQuality.None, // keep pixels sharp when scaled up
            modifier = Modifier.size(144.dp),
        )
        Spacer(Modifier.height(28.dp))
        Text("RUSH HOUR", style = MaterialTheme.typography.displayLarge, color = Pixel.Primary, textAlign = TextAlign.Center)
        Text("HIGHWAY", style = MaterialTheme.typography.headlineMedium, color = Pixel.Accent, textAlign = TextAlign.Center)
        Spacer(Modifier.height(40.dp))
        PixelProgressBar(progress, segments = SEGMENTS)
    }
}
