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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.data.formatDistance
import com.rushhour.highway.game.GC
import com.rushhour.highway.game.DayTime
import com.rushhour.highway.game.Environment
import com.rushhour.highway.game.Season
import com.rushhour.highway.domain.model.SeasonSetting
import com.rushhour.highway.domain.model.TimeSetting
import androidx.compose.runtime.remember
import com.rushhour.highway.game.GameAudio
import com.rushhour.highway.game.GameEngine
import com.rushhour.highway.game.GameEvents
import com.rushhour.highway.game.GameInput
import com.rushhour.highway.ui.game.GameRenderer.drawWorld
import com.rushhour.highway.game.HapticPattern
import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.game.Haptics
import com.rushhour.highway.game.HealKind
import com.rushhour.highway.ui.components.PixelStatusBar
import com.rushhour.highway.ui.theme.Pixel
import com.rushhour.highway.ui.theme.pixelFont
import kotlin.random.Random

/** 10 seconds at 60fps. */
const val IDLE_PAUSE_FRAMES = 600f

/** Floating text shown on heal (GAME_SPEC §8). Positions in spec px. */
class Popup(val text: String, val color: Color, val x: Float, val y: Float) {
    var life = GC.POPUP_FRAMES
}

/** One run: engine plus presentation-only effects. Lives across Pause and Game Over. */
class GameSession(
    /** Automatic season/time starting points, taken from the device clock when the run starts. */
    val startSeason: Season = Season.Summer,
    val startTime: DayTime = DayTime.Morning,
    val level: Difficulty = Difficulty.Normal,
) {
    var engine: GameEngine? = null
    val input = GameInput()
    var shakeFrames = 0f
    var flashAlpha = 0f
    var popup: Popup? = null
    /** Bumped every frame so Compose redraws. */
    var frame by mutableLongStateOf(0L)

    /** Frames (60fps units) with no control held; the game auto-pauses at [IDLE_PAUSE_FRAMES]. */
    var idleFrames = 0f

    /** Screen px per spec px. Road takes ~70% of the width on phones, leaving room for roadside scenery. */
    var scale = 1f

    fun ensureEngine(widthPx: Int, heightPx: Int) {
        if (widthPx == 0 || heightPx == 0) return
        scale = minOf(widthPx * 0.70f / GC.ROAD_W, heightPx / 700f)
        val w = widthPx / scale
        val h = heightPx / scale
        engine?.resize(w, h) ?: run { engine = GameEngine(w, h, level = level) }
    }

    val anyControlHeld get() = input.brake || input.left || input.right || input.nitro

    fun releaseInput() {
        input.accelerate = false; input.brake = false; input.left = false; input.right = false; input.nitro = false
    }
}

@Composable
fun GameScreen(
    session: GameSession,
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
    val pause by rememberUpdatedState(onPause)

    LaunchedEffect(paused, session) {
        if (paused) { session.releaseInput(); return@LaunchedEffect }
        val events = object : GameEvents {
            override fun onCrash() {
                audio.crash()
                haptics.play(HapticPattern.Crash)
                session.shakeFrames = GC.SHAKE_FRAMES
                session.flashAlpha = GC.FLASH_ALPHA
            }
            override fun onHeal(amount: Int, kind: HealKind) {
                val p = session.engine?.player ?: return
                session.popup = when (kind) {
                    HealKind.Full -> Popup("HEALTH FULL", Color(0xFFFFEB3B), p.x, p.y)
                    HealKind.Recovered -> Popup("FULLY RECOVERED", Color(0xFF00E676), p.x, p.y)
                    HealKind.Partial -> Popup("+$amount HP", Color(0xFF00E676), p.x, p.y)
                }
                if (kind != HealKind.Full) { audio.heal(); haptics.play(HapticPattern.Heal) }
            }
            override fun onNearMiss(bonus: Float) = haptics.play(HapticPattern.NearMiss)
            override fun onNarrowAhead() {
                audio.alert()
                haptics.play(HapticPattern.NearMiss)
            }

            override fun onGameOver() {
                haptics.play(HapticPattern.GameOver)
                audio.gameOver()
                gameOver()
            }
        }
        session.idleFrames = 0f
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val engine = session.engine
                if (last != 0L && engine != null && !engine.isGameOver) {
                    val dt = ((now - last) / 16_666_667f).coerceAtMost(GC.MAX_DT) // 60fps frames, GAME_SPEC §2
                    // Road Fighter style: the car always drives forward unless braking.
                    session.input.accelerate = !session.input.brake
                    engine.step(session.input, dt, events)
                    if (session.shakeFrames > 0) session.shakeFrames = maxOf(0f, session.shakeFrames - dt)
                    if (session.flashAlpha > 0) session.flashAlpha = maxOf(0f, session.flashAlpha - GC.FLASH_DECAY * dt)
                    session.popup?.let { it.life -= dt; if (it.life <= 0) session.popup = null }
                    // Auto-pause after 10 s without touching any control.
                    if (!engine.isGameOver) audio.setEngine(engine.player.speed, engine.player.usingNitro)
                }
                last = now
                session.frame++
            }
        }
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
                        val progress = 1 - p.life / GC.POPUP_FRAMES
                        val alpha = minOf(1f, p.life / (GC.POPUP_FRAMES * 0.35f))
                        val layout = measurer.measure(
                            p.text,
                            androidx.compose.ui.text.TextStyle(
                                fontFamily = popupFont, fontSize = 11.sp, color = p.color,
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
private fun Hud(session: GameSession, unit: DistanceUnit, onPause: () -> Unit) {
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
private fun NarrowWarning(session: GameSession, unit: DistanceUnit) {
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
