package com.rushhour.highway.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rushhour.highway.ui.format.formatDistance
import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.domain.model.SeasonSetting
import com.rushhour.highway.domain.model.TimeSetting
import com.rushhour.highway.game.Environment
import com.rushhour.highway.game.GC
import com.rushhour.highway.game.GameAudio
import com.rushhour.highway.game.GameInput
import com.rushhour.highway.game.Haptics
import com.rushhour.highway.game.HealKind
import com.rushhour.highway.presentation.GameViewModel
import com.rushhour.highway.presentation.Popup
import com.rushhour.highway.ui.components.PixelStatusBar
import com.rushhour.highway.ui.game.GameRenderer.drawWorld
import com.rushhour.highway.ui.theme.Pixel
import com.rushhour.highway.ui.theme.pixelFont
import kotlin.random.Random

/** Wording and colour of the heal popup. */
private fun Popup.label(): Pair<String, Color> = when (kind) {
    HealKind.Full -> "HEALTH FULL" to Color(0xFFFFEB3B)
    HealKind.Recovered -> "FULLY RECOVERED" to Color(0xFF00E676)
    HealKind.Partial -> "+$amount HP" to Color(0xFF00E676)
}

@Composable
fun GameScreen(
    session: GameViewModel,
    unit: DistanceUnit,
    seasonSetting: SeasonSetting,
    timeSetting: TimeSetting,
    paused: Boolean,
    audio: GameAudio,
    haptics: Haptics,
    onPause: () -> Unit,
    onGameOver: () -> Unit,
) {
    val gameOver by rememberUpdatedState(onGameOver)
    SideEffect {
        session.audio = audio
        session.haptics = haptics
        session.onGameOver = { gameOver() }
    }

    LaunchedEffect(paused, session) {
        if (paused) { session.releaseInput(); return@LaunchedEffect }
        session.resume()
        while (true) withFrameNanos(session::onFrame)
    }

    val environment = remember(seasonSetting, timeSetting, session) {
        Environment(seasonSetting, timeSetting, session.startSeason, session.startTime)
    }
    val measurer = rememberTextMeasurer()
    val popupFont = pixelFont()

    Box(Modifier.fillMaxSize().background(Pixel.Grass).onSizeChanged { session.ensureEngine(it.width, it.height) }) {
        Canvas(Modifier.fillMaxSize()) {
            session.frame // redraw every frame
            val engine = session.engine ?: return@Canvas
            val s = session.scale
            val shakeX = if (session.shakeFrames > 0) (Random.nextFloat() - 0.5f) * 2 * GC.SHAKE_INTENSITY else 0f
            val shakeY = if (session.shakeFrames > 0) (Random.nextFloat() - 0.5f) * 2 * GC.SHAKE_INTENSITY else 0f
            scale(s, s, pivot = Offset.Zero) {
                translate(shakeX, shakeY) {
                    // Season/time follow distance without the near-miss bonus, so bonuses don't cause jumps.
                    val env = environment.at(engine.distance - engine.stats.nearMissBonus)
                    drawWorld(engine, env, engine.stats.elapsedSeconds)
                    session.popup?.let { p ->
                        val (text, color) = p.label()
                        val progress = 1 - p.life / GC.POPUP_FRAMES
                        val alpha = minOf(1f, p.life / (GC.POPUP_FRAMES * 0.35f))
                        val layout = measurer.measure(
                            text,
                            androidx.compose.ui.text.TextStyle(
                                fontFamily = popupFont, fontSize = 11.sp, color = color,
                                shadow = Shadow(Color.Black, Offset(2f, 2f), 0f),
                            ),
                        )
                        // Text is measured in screen px; undo the world scale so it stays crisp-sized.
                        scale(1 / s, 1 / s, pivot = Offset(p.x, p.y + GC.POPUP_OFFSET_Y - progress * GC.POPUP_RISE)) {
                            drawText(
                                layout,
                                topLeft = Offset(
                                    p.x - layout.size.width / 2f,
                                    p.y + GC.POPUP_OFFSET_Y - progress * GC.POPUP_RISE - layout.size.height / 2f,
                                ),
                                alpha = alpha,
                            )
                        }
                    }
                }
            }
            if (session.flashAlpha > 0) drawRect(Color(0xFFFF1744).copy(alpha = session.flashAlpha))
        }

        Hud(session, unit, onPause)
        NarrowWarning(session, unit)
        TouchControls(session.input)
    }
}

@Composable
private fun Hud(session: GameViewModel, unit: DistanceUnit, onPause: () -> Unit) {
    session.frame
    val engine = session.engine ?: return
    Row(
        Modifier.fillMaxWidth().safeDrawingPadding().padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PixelStatusBar("HP", engine.player.health / GC.MAX_HEALTH, Pixel.Health)
            PixelStatusBar("NOS", engine.player.nitro / GC.MAX_NITRO, Pixel.Nitro)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(formatDistance(engine.distance.toDouble(), unit), style = MaterialTheme.typography.titleMedium, color = Pixel.Text)
            Box(
                Modifier.padding(top = 8.dp).size(44.dp).background(Pixel.Panel).border(2.dp, Pixel.Border)
                    .clickable(onClick = onPause),
                contentAlignment = Alignment.Center,
            ) { Text("II", style = MaterialTheme.typography.titleMedium, color = Pixel.Text) }
        }
    }
}

/** Blinking banner before the road narrows to two lanes (Jungle and Bridge). */
@Composable
private fun NarrowWarning(session: GameViewModel, unit: DistanceUnit) {
    session.frame
    val engine = session.engine ?: return
    val meters = engine.narrowAheadMeters
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(top = 96.dp), contentAlignment = Alignment.TopCenter) {
        if (meters == null) return@Box
        if ((session.frame / 20) % 4 == 3L) return@Box
        Row(
            Modifier.background(Color(0xFFFF8A3D)).border(3.dp, Color(0xFF111111)).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NarrowSign()
            Column {
                Text("ROAD NARROWS", style = MaterialTheme.typography.labelLarge, color = Color(0xFF111111))
                Text("2 LANES IN " + formatDistance(meters.toDouble(), unit), style = MaterialTheme.typography.bodyMedium, color = Color(0xFF3A1A00))
            }
        }
    }
}

/** Pixel "road narrows" sign: diamond with two lines converging. */
@Composable
private fun NarrowSign() {
    Canvas(Modifier.size(28.dp)) {
        val u = size.width / 14f
        fun px(x: Int, y: Int, w: Int = 1, h: Int = 1) =
            drawRect(Color(0xFF111111), Offset(x * u, y * u), androidx.compose.ui.geometry.Size(w * u, h * u))
        for (i in 0..6) { px(6 - i, i); px(7 + i, i); px(6 - i, 13 - i); px(7 + i, 13 - i) }
        px(4, 3, 1, 3); px(5, 6, 1, 2); px(6, 8, 1, 3)   // left edge bending in
        px(9, 3, 1, 3); px(8, 6, 1, 2); px(7, 8, 1, 3)   // right edge bending in
    }
}

/** Left side: steer. Right side: BRK and NOS. The car drives itself forward. */
@Composable
private fun TouchControls(input: GameInput) {
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(start = 16.dp, end = 16.dp, bottom = 40.dp)) {
        Row(Modifier.align(Alignment.BottomStart), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HoldButton("<") { input.left = it }
            HoldButton(">") { input.right = it }
        }
        Row(
            Modifier.align(Alignment.BottomEnd),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            HoldButton("BRK") { input.brake = it }
            HoldButton("NOS", color = Color(0xFF0B5560)) { input.nitro = it }
        }
    }
}

@Composable
private fun HoldButton(label: String, color: Color = Pixel.Panel, onHold: (Boolean) -> Unit) {
    Box(
        Modifier.size(72.dp).background(color).border(3.dp, Pixel.Border)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onHold(true)
                    waitForUpOrCancellation()
                    onHold(false)
                }
            },
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.titleLarge, color = Pixel.Text) }
}
