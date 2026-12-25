package com.rushhour.highway.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rushhour.highway.ui.format.formatDistance
import com.rushhour.highway.ui.format.missionText
import com.rushhour.highway.domain.model.DistanceUnit
import com.rushhour.highway.domain.model.GameMode
import com.rushhour.highway.domain.model.RunEnd
import com.rushhour.highway.domain.engine.Side
import com.rushhour.highway.domain.model.SeasonSetting
import com.rushhour.highway.domain.model.TimeSetting
import com.rushhour.highway.domain.engine.GC
import com.rushhour.highway.presentation.Banner
import com.rushhour.highway.presentation.Control
import com.rushhour.highway.presentation.GuideStep
import com.rushhour.highway.presentation.HeldControls
import com.rushhour.highway.presentation.PopupKind
import com.rushhour.highway.presentation.GameViewModel
import com.rushhour.highway.presentation.Popup
import com.rushhour.highway.domain.model.Paint
import com.rushhour.highway.domain.model.Vehicle
import com.rushhour.highway.ui.components.CoinCount
import com.rushhour.highway.ui.components.PixelStatusBar
import com.rushhour.highway.ui.game.GameRenderer.drawCrashGlow
import com.rushhour.highway.ui.game.GameRenderer.drawWorld
import com.rushhour.highway.ui.theme.Pixel
import com.rushhour.highway.ui.theme.pixelFont
import kotlin.math.abs
import kotlin.random.Random

/** Wording and colour of the popup over the car. */
private fun Popup.label(): Pair<String, Color> = when (kind) {
    PopupKind.Full -> "HEALTH FULL" to Color(0xFFFFEB3B)
    PopupKind.Recovered -> "FULLY RECOVERED" to Color(0xFF00E676)
    PopupKind.Partial -> "+$amount HP" to Color(0xFF00E676)
    PopupKind.NearMiss -> "+$amount m" + (if (coins == 1) " +1 coin" else " +$coins coins") to Color(0xFFFFD23F)
    PopupKind.NearMissTime -> "+$amount s" + (if (coins == 1) " +1 coin" else " +$coins coins") to Color(0xFFFFD23F)
    PopupKind.NearMissNitro -> "+NOS" + (if (coins == 1) " +1 coin" else " +$coins coins") to Color(0xFFFFD23F)
    PopupKind.Checkpoint -> "CHECKPOINT +$amount s" to Color(0xFF00E676)
    PopupKind.Fuel -> "+FUEL" to Color(0xFF00E676)
    PopupKind.TimeLost -> "-$amount s" to Color(0xFFFF5252)
    PopupKind.FuelLost -> "-$amount FUEL" to Color(0xFFFF5252)
    PopupKind.NewBest -> "NEW BEST!" to Color(0xFF00E676)
    PopupKind.ClearLane -> "CLEAR LANE!" to Color(0xFFFFEB3B)
}

@Composable
fun GameScreen(
    session: GameViewModel,
    unit: DistanceUnit,
    seasonSetting: SeasonSetting,
    timeSetting: TimeSetting,
    vehicle: Vehicle,
    paint: Paint,
    reduceFlashing: Boolean,
    paused: Boolean,
    onPause: () -> Unit,
    onGameOver: () -> Unit,
) {
    val gameOver by rememberUpdatedState(onGameOver)
    SideEffect {
        session.setEnvironmentSettings(seasonSetting, timeSetting)
        session.reduceFlashing = reduceFlashing
        session.onGameOver = { gameOver() }
    }

    LaunchedEffect(paused, session) {
        if (paused) { session.releaseInput(); return@LaunchedEffect }
        session.resume()
        while (true) withFrameNanos(session::onFrame)
    }

    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val controlsPx = WindowInsets.safeDrawing.getBottom(density) + with(density) { (ControlsBottom + ControlSize + 12.dp).roundToPx() }
    LaunchedEffect(session, size, controlsPx) { session.ensureEngine(size.width, size.height, controlsPx) }

    val measurer = rememberTextMeasurer()
    val popupFont = pixelFont()

    Box(Modifier.fillMaxSize().background(Pixel.Grass).onSizeChanged { size = it }) {
        Canvas(Modifier.fillMaxSize()) {
            session.frame // redraw every frame
            val engine = session.engine ?: return@Canvas
            val s = session.scale
            val shakeX = if (session.shakeFrames > 0) (Random.nextFloat() - 0.5f) * 2 * GC.SHAKE_INTENSITY else 0f
            val shakeY = if (session.shakeFrames > 0) (Random.nextFloat() - 0.5f) * 2 * GC.SHAKE_INTENSITY else 0f
            val crash = session.crashProgress
            val bestY = session.bestLineY
            val mark = session.roadMark
            val zoom = 1 + GC.CRASH_SCENE_ZOOM * easeOut(crash ?: 0f)
            scale(s * zoom, s * zoom, pivot = zoomPivot(engine.player.x * s, engine.player.y * s, s, zoom)) {
                translate(shakeX, shakeY) {
                    drawWorld(engine, session.environment, engine.stats.elapsedSeconds, vehicle, paint, steady = reduceFlashing, crash = crash, bestLineY = bestY, markY = mark?.y)
                    session.popup?.let { p ->
                        val (text, color) = p.label()
                        val progress = 1 - p.life / GC.POPUP_FRAMES
                        val alpha = minOf(1f, p.life / (GC.POPUP_FRAMES * 0.35f))
                        drawLabel(measurer, popupFont, s, text, color, p.x, p.y + GC.POPUP_OFFSET_Y - progress * GC.POPUP_RISE, alpha)
                    }
                    if (mark != null && mark.y < engine.player.y - engine.player.h * 2) {
                        val middle = (engine.roadLeftAt(mark.y) + engine.roadRightAt(mark.y)) / 2
                        drawLabel(measurer, popupFont, s, mark.seconds?.let { "CHECKPOINT +$it s" } ?: "FINISH", Pixel.Text, middle, mark.y - GC.BEST_LINE_H * 1.3f)
                    }
                    engine.rival?.let { r -> drawLabel(measurer, popupFont, s, "RIVAL", Pixel.Text, r.x, r.y - r.h * 0.75f) }
                    // Gone before the line reaches the car, where "NEW BEST!" pops up.
                    if (bestY != null && bestY < engine.player.y - engine.player.h * 2) {
                        val middle = (engine.roadLeftAt(bestY) + engine.roadRightAt(bestY)) / 2 // of the open lanes
                        drawLabel(measurer, popupFont, s, "YOUR BEST", Pixel.Accent, middle, bestY - GC.BEST_LINE_H * 2.4f)
                        drawLabel(measurer, popupFont, s, formatDistance(session.bestMeters.toDouble(), unit), Pixel.Text, middle, bestY - GC.BEST_LINE_H * 1.3f)
                    }
                }
            }
            if (session.flashAlpha > 0) drawCrashGlow(session.flashAlpha)
        }

        if (session.frame >= 0 && session.endProgress != null) {
            EndScene(session.end, onTap = session::skipEndScene)
        } else {
            Hud(session, unit, onPause)
            NarrowWarning(session, unit)
            val guide = (if (session.frame >= 0) session.guide else null)?.step
            if (guide != null) GuideText(guide) else NewsBanner(session, unit)
            Countdown(session)
            TouchControls(session.controls, highlighted = guide?.controls ?: emptyArray())
        }
    }
}

/** Text centred on ([x], [y]) in the world. It is measured in screen px, so the world [scale] is undone to keep it crisp. */
private fun DrawScope.drawLabel(measurer: TextMeasurer, font: FontFamily, scale: Float, text: String, color: Color, x: Float, y: Float, alpha: Float = 1f) {
    val layout = measurer.measure(
        text,
        TextStyle(fontFamily = font, fontSize = 11.sp, color = color, shadow = Shadow(Color.Black, Offset(2f, 2f), 0f)),
    )
    scale(1 / scale, 1 / scale, pivot = Offset(x, y)) {
        drawText(layout, topLeft = Offset(x - layout.size.width / 2f, y - layout.size.height / 2f), alpha = alpha)
    }
}

/** Dark backing that keeps the HUD readable over any scene. */
private fun Modifier.hudPanel() = background(Pixel.Panel.copy(alpha = 0.85f)).border(2.dp, Pixel.Border).padding(8.dp)

@Composable
private fun Hud(session: GameViewModel, unit: DistanceUnit, onPause: () -> Unit) {
    session.frame
    val hud = session.hud ?: return
    Row(
        Modifier.fillMaxWidth().safeDrawingPadding().padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.hudPanel(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PixelStatusBar("HP", hud.health, Pixel.Health)
            PixelStatusBar("NOS", hud.nitro, Pixel.Nitro)
            hud.fuel?.let { PixelStatusBar("FUEL", it, if (hud.runningOut) Pixel.Primary else Pixel.Accent) }
            hud.secondsLeft?.let { Text("TIME $it", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleLarge, color = if (hud.runningOut) Pixel.Primary else Pixel.Good) }
            hud.raceLead?.let { lead ->
                Text(
                    (if (lead >= 0) "1ST +" else "2ND -") + formatDistance(abs(lead).toDouble(), DistanceUnit.Meters),
                    style = MaterialTheme.typography.titleMedium, color = if (lead >= 0) Pixel.Good else Pixel.Primary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CoinCount(hud.coins.toLong())
                if (hud.combo > 1) Text("COMBO x${hud.combo}", style = MaterialTheme.typography.bodyMedium, color = Pixel.Good)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Column(Modifier.hudPanel(), Arrangement.spacedBy(6.dp), Alignment.End) {
                Text(formatDistance((hud.metersToFinish ?: hud.distanceMeters).toDouble(), unit), style = MaterialTheme.typography.titleMedium, color = Pixel.Text)
                if (hud.metersToFinish != null) Text("TO FINISH", style = MaterialTheme.typography.bodyMedium, color = Pixel.TextDim)
            }
            Box(
                Modifier.padding(top = 8.dp).size(44.dp).background(Pixel.Panel).border(2.dp, Pixel.Border)
                    .clickable(onClick = onPause),
                contentAlignment = Alignment.Center,
            ) { PauseIcon() }
        }
    }
}

/** The other modes have one more line in the HUD, which moves the messages below it down. */
private fun GameViewModel.extraHud() = if (mode == GameMode.Classic) 0.dp else 24.dp

private fun easeOut(t: Float) = 1 - (1 - t) * (1 - t)

/**
 * Pivot for scaling by [s] and [zoom] at once: with it the world still starts at the top left corner,
 * and zooming keeps the point ([x], [y]) (screen px) in place.
 */
private fun zoomPivot(x: Float, y: Float, s: Float, zoom: Float): Offset {
    val total = s * zoom
    if (total == 1f) return Offset.Zero
    return Offset(x * (1 - zoom) / (1 - total), y * (1 - zoom) / (1 - total))
}

/** Replaces the HUD and controls at the end of a run, e.g. while the wreck burns; the game canvas below draws the scene itself. */
@Composable
private fun EndScene(end: RunEnd?, onTap: () -> Unit) {
    val text = when (end) {
        RunEnd.TimeUp -> "TIME UP!"
        RunEnd.OutOfFuel -> "OUT OF FUEL!"
        RunEnd.Won -> "YOU WIN!"
        RunEnd.Lost -> "YOU LOSE!"
        RunEnd.Wrecked, null -> "WRECKED!"
    }
    Box(
        Modifier.fillMaxSize().pointerInput(onTap) { detectTapGestures { onTap() } }.padding(top = 200.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Text(
            text,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.displayLarge.copy(shadow = Shadow(Color.Black, Offset(8f, 8f), 0f)),
            color = if (end == RunEnd.Won) Pixel.Good else Pixel.Primary,
        )
    }
}

/** Big 3, 2, 1, GO! at the start of a run; traffic starts on GO. */
@Composable
private fun Countdown(session: GameViewModel) {
    session.frame
    val count = session.hud?.countdown ?: return
    Box(Modifier.fillMaxSize().padding(bottom = 160.dp), contentAlignment = Alignment.Center) {
        Text(
            if (count > 0) count.toString() else "GO!",
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 64.sp, lineHeight = 72.sp, shadow = Shadow(Color.Black, Offset(8f, 8f), 0f),
            ),
            color = if (count > 0) Pixel.Accent else Pixel.Good,
        )
    }
}

/** Blinking banner before a lane ends, saying which one. */
@Composable
private fun NarrowWarning(session: GameViewModel, unit: DistanceUnit) {
    session.frame
    val hud = session.hud
    val meters = hud?.narrowAheadMeters
    val side = hud?.narrowAheadSide
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(top = 96.dp + session.extraHud()), contentAlignment = Alignment.TopCenter) {
        if (meters == null || side == null) return@Box
        if ((session.frame / 20) % 4 == 3L) return@Box
        Row(
            Modifier.background(Color(0xFFFF8A3D)).border(3.dp, Color(0xFF111111)).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NarrowSign(side)
            Column {
                Text(if (side == Side.Left) "LEFT LANE ENDS" else "RIGHT LANE ENDS", style = MaterialTheme.typography.labelLarge, color = Color(0xFF111111))
                Text("KEEP ${if (side == Side.Left) "RIGHT" else "LEFT"} - " + formatDistance(meters.toDouble(), unit), style = MaterialTheme.typography.bodyMedium, color = Color(0xFF3A1A00))
            }
        }
    }
}

/** New scene and other good news, below the place of the lane warning. */
@Composable
private fun NewsBanner(session: GameViewModel, unit: DistanceUnit) {
    session.frame
    val banner = session.banner ?: return
    val title: String
    val detail: String?
    val coins: Int
    when (banner) {
        is Banner.Scene -> {
            title = "${banner.zone.name.uppercase()} - ${formatDistance(banner.meters.toDouble(), unit)}"
            detail = null
            coins = banner.coins
        }
        is Banner.MissionDone -> {
            title = "MISSION COMPLETED"
            detail = missionText(banner.mission, unit)
            coins = banner.mission.reward
        }
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(top = 164.dp + session.extraHud()), contentAlignment = Alignment.TopCenter) {
        Row(
            Modifier.widthIn(max = 320.dp).hudPanel(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f, fill = false), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = Pixel.Good, textAlign = TextAlign.Center)
                if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = Pixel.Text, textAlign = TextAlign.Center)
            }
            CoinCount(coins.toLong(), prefix = "+")
        }
    }
}

/** The current step of the guided first run, in the place of the news. */
@Composable
private fun GuideText(step: GuideStep) {
    val (title, detail) = when (step) {
        GuideStep.Steer -> "STEER" to "Hold the arrows"
        GuideStep.Brake -> "SLOW DOWN" to "Hold BRK"
        GuideStep.Boost -> "BOOST" to "Hold NOS"
        GuideStep.Dodge -> "GET READY" to "Dodge the traffic!"
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(top = 164.dp), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.hudPanel().padding(8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Pixel.Accent)
            Text(detail, style = MaterialTheme.typography.titleMedium, color = Pixel.Text)
        }
    }
}

/** Two solid bars, the standard pause symbol (text "II" read like a Roman numeral). */
@Composable
private fun PauseIcon() {
    Canvas(Modifier.size(18.dp)) {
        val bar = size.width * 0.32f
        drawRect(Pixel.Text, Offset.Zero, Size(bar, size.height))
        drawRect(Pixel.Text, Offset(size.width - bar, 0f), Size(bar, size.height))
    }
}

/** Pixel "lane ends" sign: diamond with one straight road edge and the ending lane's edge bending in. */
@Composable
private fun NarrowSign(side: Side) {
    Canvas(Modifier.size(28.dp)) {
        val u = size.width / 14f
        fun px(x: Int, y: Int, w: Int = 1, h: Int = 1) =
            drawRect(Color(0xFF111111), Offset(x * u, y * u), Size(w * u, h * u))
        for (i in 0..6) { px(6 - i, i); px(7 + i, i); px(6 - i, 13 - i); px(7 + i, 13 - i) }
        // The sign is read bottom to top, like the road ahead.
        if (side == Side.Left) { px(4, 8, 1, 3); px(5, 6, 1, 2); px(6, 3, 1, 3); px(9, 3, 1, 8) }
        else { px(9, 8, 1, 3); px(8, 6, 1, 2); px(7, 3, 1, 3); px(4, 3, 1, 8) }
    }
}

/** Bottom row: steer on the outer corners (◀ far left, ▶ far right), BRK and NOS just inside them. */
@Composable
private fun TouchControls(controls: HeldControls, highlighted: Array<out Control>) {
    val buttons = remember { mutableMapOf<Control, Rect>() }
    fun at(p: Offset) = buttons.entries.firstOrNull { p in it.value }?.key
    fun Modifier.button(c: Control) = onGloballyPositioned { buttons[c] = it.boundsInParent() }
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(start = 12.dp, end = 12.dp, bottom = ControlsBottom), contentAlignment = Alignment.BottomCenter) {
        Row(
            // The whole row tracks fingers, so a press survives the thumb slipping off its button.
            Modifier.fillMaxWidth().pointerInput(controls) {
                awaitPointerEventScope {
                    while (true) {
                        for (c in awaitPointerEvent().changes) {
                            when {
                                c.pressed && !c.previousPressed -> controls.down(c.id.value, at(c.position))
                                c.pressed -> controls.move(c.id.value, at(c.position))
                                else -> controls.up(c.id.value)
                            }
                            c.consume()
                        }
                    }
                }
            },
        ) {
            ControlButton(Modifier.button(Control.Left), Control.Left in highlighted) { ArrowIcon(pointsLeft = true) }
            Spacer(Modifier.width(ControlGap))
            ControlButton(Modifier.button(Control.Brake), Control.Brake in highlighted) { ControlLabel("BRK") }
            Spacer(Modifier.weight(1f))
            ControlButton(Modifier.button(Control.Nitro), Control.Nitro in highlighted, Color(0xFF0B5560)) { ControlLabel("NOS") }
            Spacer(Modifier.width(ControlGap))
            ControlButton(Modifier.button(Control.Right), Control.Right in highlighted) { ArrowIcon(pointsLeft = false) }
        }
    }
}

/** Fill of the buttons the guide points at. */
private val GuideColor = Color(0xFF8A5A00)

private val ControlSize = 72.dp
/** From the controls to the bottom of the screen. */
private val ControlsBottom = 32.dp
/** Space between neighbouring controls, so a thumb doesn't press two at once. */
private val ControlGap = 20.dp

@Composable
private fun ControlLabel(text: String) = Text(text, style = MaterialTheme.typography.titleLarge, color = Pixel.Text)

@Composable
private fun ControlButton(modifier: Modifier, highlighted: Boolean, color: Color = Pixel.Panel, content: @Composable () -> Unit) {
    Box(modifier.size(ControlSize).background(if (highlighted) GuideColor else color).border(if (highlighted) 5.dp else 3.dp, if (highlighted) Pixel.Accent else Pixel.Border), contentAlignment = Alignment.Center) { content() }
}

/** Blocky pixel arrow; the font's ◀ ▶ glyphs are too small. */
@Composable
private fun ArrowIcon(pointsLeft: Boolean) {
    Canvas(Modifier.size(30.dp)) {
        val u = size.width / 8f // 8x8 pixel grid
        for (col in 0 until 6) {
            val half = if (col < 3) col + 1 else 3 // widening head, then the shaft
            val top = if (col < 3) 4 - half else 3
            val h = if (col < 3) half * 2 else 2
            val x = if (pointsLeft) 1 + col else 6 - col
            drawRect(Pixel.Text, Offset(x * u, top * u), Size(u, h * u))
        }
    }
}
