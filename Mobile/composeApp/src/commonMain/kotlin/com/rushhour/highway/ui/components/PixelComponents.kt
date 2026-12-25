package com.rushhour.highway.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rushhour.highway.ui.theme.Pixel

/**
 * Shared width for menu content (buttons, panels, dialogs): 24dp side margin, max 300dp.
 * Inside [PixelScreen] (which adds its own 24dp) this gives the same 48dp margin everywhere.
 */
fun Modifier.menuWidth(): Modifier = this.padding(horizontal = 24.dp).widthIn(max = 300.dp).fillMaxWidth()

/** Blocky button with a hard drop shadow that "presses in" on touch. */
@Composable
fun PixelButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.menuWidth(),
    color: Color = Pixel.Panel,
    /** Shown just before the text. */
    icon: PixelIcon? = null,
    height: Dp = 56.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shift = if (pressed) 4.dp else 0.dp
    Box(modifier.height(height)) {
        Box(Modifier.matchParentSizeOffset(4.dp).background(Pixel.Shadow, RectangleShape))
        Box(
            Modifier
                .fillMaxSize()
                .padding(end = 4.dp, bottom = 4.dp)
                .offset(shift, shift)
                .background(color, RectangleShape)
                .border(3.dp, Pixel.Border, RectangleShape)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) PixelIconImage(icon)
                Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, color = Pixel.Text)
            }
        }
    }
}

private fun Modifier.matchParentSizeOffset(o: Dp) = this.fillMaxSize().padding(start = o, top = o)

/** Retro panel with a thick pixel border. */
@Composable
fun PixelPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .background(Pixel.Panel, RectangleShape)
            .border(3.dp, Pixel.Border, RectangleShape)
            .padding(20.dp),
    ) { content() }
}

/** Small segmented 8-bit progress bar. [progress] is 0..1. */
@Composable
fun PixelProgressBar(progress: Float, modifier: Modifier = Modifier, segments: Int = 12) {
    val filled = (progress.coerceIn(0f, 1f) * segments).toInt()
    Row(
        modifier.border(2.dp, Pixel.Border, RectangleShape).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(segments) { i ->
            Box(
                Modifier.size(width = 10.dp, height = 10.dp)
                    .background(if (i < filled) Pixel.Accent else Color.Transparent, RectangleShape),
            )
        }
    }
}

/** Segmented status bar for health / nitro. [value] is 0..1. */
@Composable
fun PixelStatusBar(label: String, value: Float, color: Color, modifier: Modifier = Modifier, segments: Int = 10) {
    val filled = kotlin.math.ceil(value.coerceIn(0f, 1f) * segments).toInt()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Pixel.Text, modifier = Modifier.width(44.dp))
        Row(
            Modifier.background(Pixel.Shadow.copy(alpha = 0.6f)).border(2.dp, Pixel.Border).padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            repeat(segments) { i ->
                Box(Modifier.size(9.dp, 12.dp).background(if (i < filled) color else Color.Transparent))
            }
        }
    }
}

/**
 * Full-screen scaffold with a title and a column of content, centred and clear of the system bars.
 * With [scrolls] the whole column scrolls when it is too tall; other screens let one part of it shrink (weight).
 */
@Composable
fun PixelScreen(
    title: String?,
    modifier: Modifier = Modifier,
    background: Color = Pixel.Background,
    scrolls: Boolean = false,
    verticalArrangement: Arrangement.Vertical = Arrangement.Center,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxSize().background(background).safeDrawingPadding()
            .then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = verticalArrangement,
    ) {
        if (title != null) {
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.headlineMedium.copy(shadow = Shadow(Color.Black, Offset(6f, 6f), 0f)),
                color = Pixel.Accent,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
        }
        content()
    }
}

/** Label/value row used in stats and settings. */
@Composable
fun PixelRow(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Pixel.Text) {
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label.uppercase(), style = MaterialTheme.typography.bodyMedium, color = Pixel.TextDim)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = valueColor)
    }
}

/** Small selectable label, for settings and tabs. */
@Composable
fun PixelChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text.uppercase(),
        maxLines = 1,
        softWrap = false,
        style = MaterialTheme.typography.bodyMedium,
        color = if (selected) Pixel.Background else Pixel.Text,
        modifier = Modifier
            .background(if (selected) Pixel.Accent else Pixel.Background)
            .border(2.dp, if (selected) Pixel.Accent else Pixel.TextDim)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    )
}

/** Small pixel coin followed by a number. */
@Composable
fun CoinCount(count: Long, modifier: Modifier = Modifier, color: Color = Pixel.Accent, prefix: String = "") {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PixelIconImage(PixelIcon.Coin)
        Text("$prefix$count", maxLines = 1, softWrap = false, style = MaterialTheme.typography.titleMedium, color = color)
    }
}

/** Modal yes/no dialog in pixel style. */
@Composable
fun PixelConfirmDialog(message: String, onYes: () -> Unit, onNo: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)).clickable(enabled = true, onClick = {}),
        contentAlignment = Alignment.Center,
    ) {
        PixelPanel(Modifier.padding(24.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(message, style = MaterialTheme.typography.bodyLarge, color = Pixel.Text, textAlign = TextAlign.Center)
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PixelButton("Yes", onYes, Modifier.width(120.dp), color = Pixel.Primary)
                    PixelButton("No", onNo, Modifier.width(120.dp))
                }
            }
        }
    }
}
