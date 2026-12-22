package com.rushhour.highway.ui.game

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import com.rushhour.highway.domain.engine.DayTime
import com.rushhour.highway.domain.engine.EnvState
import com.rushhour.highway.domain.engine.GC
import com.rushhour.highway.domain.engine.GameEngine
import com.rushhour.highway.domain.engine.HealthPack
import com.rushhour.highway.domain.engine.Phase
import com.rushhour.highway.domain.engine.SceneryItem
import com.rushhour.highway.domain.engine.SceneryType
import com.rushhour.highway.domain.engine.Season
import com.rushhour.highway.domain.engine.Side
import com.rushhour.highway.domain.engine.TrafficType
import com.rushhour.highway.domain.engine.Zone
import com.rushhour.highway.domain.engine.ZoneBorder
import com.rushhour.highway.domain.engine.ZoneMap
import kotlin.math.floor
import kotlin.random.Random

/** Draws the world in spec px, mirroring web Renderer.ts (GAME_SPEC §8). Caller applies the scale. */
object GameRenderer {
    private val CurbRed = Color(0xFFCC3333)
    private val Glass = Color(0xFF99DDFF)
    private val HeadLight = Color(0xFFFFFFCC)
    private val TailLight = Color(0xFFFF3333)
    private val PackRed = Color(0xFFFF1744)

    fun DrawScope.drawWorld(e: GameEngine, env: EnvState, timeSec: Float) {
        val pal = palette(env.season)
        drawEnvironment(e, pal, timeSec)
        val snow = env.season.weight(Season.Winter)
        e.scenery.forEach { drawScenery(it, pal, snow) }
        e.packs.forEach { drawPack(it) }
        e.traffic.forEach { drawVehicle(it.x, it.y, it.w, it.h, Color(it.color), it.type, nitro = false) }
        val p = e.player
        val blinkHidden = p.invuln > 0 && floor(p.invuln / 4).toInt() % 2 == 0
        if (!blinkHidden) drawVehicle(p.x, p.y, p.w, p.h, Color(GC.PLAYER_COLOR), TrafficType.Car, p.usingNitro)

        drawWeather(e, env.season, timeSec)
        drawLighting(e, env.time, blinkHidden)
    }

    // --- Seasons (GAME_SPEC §16.3) ---

    private class Palette(val grass: Color, val bush: Color, val road: Color)

    private val seasonPalettes = mapOf(
        Season.Summer to Palette(Color(0xFF2D5420), Color(0xFF3A5F25), Color(0xFF3A3A3A)),
        Season.Autumn to Palette(Color(0xFF6B5A2A), Color(0xFFC0642A), Color(0xFF3C3A38)),
        Season.Winter to Palette(Color(0xFFD9E0E8), Color(0xFF9DB0B5), Color(0xFF45474C)),
        Season.Rainy to Palette(Color(0xFF1E3A1A), Color(0xFF2B4A22), Color(0xFF2B2C30)),
    )

    private fun mix(a: Color, b: Color, t: Float) = Color(
        a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f,
    )

    private fun palette(p: Phase<Season>): Palette {
        val a = seasonPalettes.getValue(p.from); val b = seasonPalettes.getValue(p.to)
        return Palette(mix(a.grass, b.grass, p.blend), mix(a.bush, b.bush, p.blend), mix(a.road, b.road, p.blend))
    }

    private fun hash(i: Int, salt: Int): Float {
        var x = i * 374761393 + salt * 668265263
        x = (x xor (x ushr 13)) * 1274126177
        return ((x xor (x ushr 16)) and 0xFFFFFF) / 16777215f
    }

    private fun DrawScope.drawWeather(e: GameEngine, p: Phase<Season>, t: Float) {
        val w = e.worldW; val h = e.worldH
        val snow = p.weight(Season.Winter)
        val rain = p.weight(Season.Rainy)
        val leaves = p.weight(Season.Autumn)
        if (snow > 0.01f) for (i in 0 until 70) {
            val y = (hash(i, 1) * h + t * (40 + hash(i, 2) * 50)) % (h + 20) - 10
            val x = (hash(i, 3) * w + kotlin.math.sin(t * 1.5f + i) * 12) % w
            drawCircle(Color.White.copy(alpha = 0.85f * snow), 1.5f + hash(i, 4) * 2f, androidx.compose.ui.geometry.Offset(x, y))
        }
        if (rain > 0.01f) for (i in 0 until 90) {
            val y = (hash(i, 5) * h + t * (520 + hash(i, 6) * 200)) % (h + 40) - 20
            val x = (hash(i, 7) * w + y * 0.12f) % w
            drawLine(Color(0xFFAFC8E8).copy(alpha = 0.55f * rain), Offset(x, y), Offset(x - 3, y - 16), strokeWidth = 1.5f)
        }
        if (leaves > 0.01f) for (i in 0 until 22) {
            val y = (hash(i, 8) * h + t * (60 + hash(i, 9) * 40)) % (h + 20) - 10
            val x = (hash(i, 10) * w + kotlin.math.sin(t * 2f + i * 1.7f) * 25) % w
            val c = if (i % 2 == 0) Color(0xFFE07B24) else Color(0xFFB8432A)
            rotate(t * 90 + i * 40, Offset(x, y)) { r(c.copy(alpha = leaves), x - 3, y - 2, 6f, 4f) }
        }
    }

    // --- Time of day (GAME_SPEC §16.3) ---

    private fun DrawScope.drawLighting(e: GameEngine, p: Phase<DayTime>, playerHidden: Boolean) {
        val evening = p.weight(DayTime.Evening)
        val night = p.weight(DayTime.Night)
        if (evening > 0.01f) drawRect(Color(0xFFFF8A3D).copy(alpha = 0.16f * evening), Offset.Zero, Size(e.worldW, e.worldH))
        if (night > 0.01f) {
            drawRect(Color(0xFF070B1E).copy(alpha = 0.62f * night), Offset.Zero, Size(e.worldW, e.worldH))
            // Headlight beams and glowing tail lights, drawn over the dark overlay.
            val glow = Color(0xFFFF3333).copy(alpha = 0.7f * night)
            // Traffic beams are kept very faint so they don't clutter the road; the player's is brighter.
            fun lights(cx: Float, cy: Float, w: Float, h: Float, beamAlpha: Float) {
                val beam = Color(0xFFFFF3B0).copy(alpha = beamAlpha * night)
                val top = cy - h / 2
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx - w / 2 + 2, top); lineTo(cx + w / 2 - 2, top)
                    lineTo(cx + w / 2 + 22, top - 120); lineTo(cx - w / 2 - 22, top - 120); close()
                }
                drawPath(path, beam)
                r(Color(0xFFFFFFCC).copy(alpha = night), cx - w / 2 + 2, top, 5f, 3f)
                r(Color(0xFFFFFFCC).copy(alpha = night), cx + w / 2 - 7, top, 5f, 3f)
                r(glow, cx - w / 2 + 1, cy + h / 2 - 4, 7f, 5f)
                r(glow, cx + w / 2 - 8, cy + h / 2 - 4, 7f, 5f)
            }
            drawHouseLights(e, night)
            e.traffic.forEach { lights(it.x, it.y, it.w, it.h, beamAlpha = 0.03f) }
            if (!playerHidden) lights(e.player.x, e.player.y, e.player.w, e.player.h, beamAlpha = 0.2f)
        }
    }

    private fun DrawScope.r(c: Color, x: Float, y: Float, w: Float, h: Float) = drawRect(c, Offset(x, y), Size(w, h))

    // --- Zones: ground, road surface and edges ---

    private fun groundFor(z: Zone, pal: Palette): Color = when (z) {
        Zone.City -> mix(Color(0xFF8A8D91), Color.White, if (pal.grass.red > 0.8f) 0.5f else 0f) // pavement, snowy in winter
        Zone.Village -> pal.grass
        Zone.Jungle -> darken(mix(pal.grass, Color(0xFF14401A), 0.6f), 0.15f)
        Zone.Hills -> mix(pal.grass, Color(0xFF8A6A3E), 0.65f)
        Zone.Bridge -> Color(0xFF1F5E8C)
    }

    private fun roadFor(z: Zone, pal: Palette): Color = when (z) {
        Zone.Hills -> Color(0xFF7A5A36) // dirt track
        Zone.Bridge -> Color(0xFF55585E)
        else -> pal.road
    }

    /** A stretch of one zone on screen, from row [top] (further ahead) to row [bottom]. */
    private class Band(val zone: Zone, val top: Float, val bottom: Float)

    /**
     * Ground, road and edges. Zones are fixed places along the road, so a new one appears at the top of
     * the screen and scrolls towards the player, like in the real world.
     */
    private fun DrawScope.drawEnvironment(e: GameEngine, pal: Palette, t: Float) {
        val h = e.worldH
        // Look a bit past both screen edges so ragged borders don't pop in.
        val borders = ZoneMap.bordersBetween(maxOf(0f, e.distanceAtY(h + BORDER_REACH)), e.distanceAtY(-BORDER_REACH))
        val bands = buildList {
            var bottom = h
            borders.forEach { b ->
                val y = e.yAtDistance(b.at).coerceIn(0f, h)
                if (y < bottom) add(Band(b.before, y, bottom))
                bottom = y
            }
            if (bottom > 0f) add(Band(borders.lastOrNull()?.after ?: e.zoneAtY(0f), 0f, bottom))
        }
        bands.forEach { r(groundFor(it.zone, pal), 0f, it.top, e.worldW, it.bottom - it.top) }
        borders.forEach { drawGroundBorder(e, it, pal) }
        if (bands.any { it.zone == Zone.Bridge }) drawRipples(e, t)
        bands.forEach { drawRoad(e, it, pal) }
        borders.forEach { drawRoadBorder(e, it, pal) }
        drawMarkings(e)
    }

    /** How far a border's ragged edge reaches from its line (spec px). */
    private const val BORDER_REACH = 80f

    /** Jagged pixel edge between two grounds; a sandy bank with foam where land meets the river. */
    private fun DrawScope.drawGroundBorder(e: GameEngine, b: ZoneBorder, pal: Palette) {
        val y = e.yAtDistance(b.at)
        val before = groundFor(b.before, pal); val after = groundFor(b.after, pal)
        val shore = b.before == Zone.Bridge || b.after == Zone.Bridge
        val reach = when {
            shore -> 14f
            b.before == Zone.City || b.after == Zone.City -> 24f // pavement ends more abruptly than grass
            else -> 70f
        }
        val col = 12f
        for (c in 0..(e.worldW / col).toInt()) {
            val x = c * col
            val off = (hash(c, b.at.toInt()) * 2 - 1) * reach
            if (off > 0) r(after, x, y, col, off) else r(before, x, y + off, col, -off)
            if (shore) {
                val bank = 26f
                val waterAhead = b.after == Zone.Bridge
                r(Color(0xFFC2A36B), x, if (waterAhead) y + off else y + off - bank, col, bank)
                r(Color(0xFFD8ECF7), x, if (waterAhead) y + off - 3 else y + off, col, 3f)
            }
        }
    }

    /** Scrolling ripples on the river. */
    private fun DrawScope.drawRipples(e: GameEngine, t: Float) {
        val h = e.worldH
        for (i in 0 until 40) {
            val y = (hash(i, 11) * (h + 40) + t * 20 + hash(i, 12) * 900) % (h + 40) - 20
            // Only on open water, away from the banks.
            if (e.zoneAtY(y - 45) != Zone.Bridge || e.zoneAtY(y + 45) != Zone.Bridge) continue
            r(Color(0xFF8FC6EA).copy(alpha = 0.5f), hash(i, 13) * e.worldW, y, 10f + hash(i, 14) * 12, 2f)
        }
    }

    /** Road surface, edges and what runs along them, in pixel strips so a closing lane's edge slants in. */
    private fun DrawScope.drawRoad(e: GameEngine, b: Band, pal: Palette) {
        val road = roadFor(b.zone, pal)
        val edge = if (b.zone == Zone.Hills) Color(0xFF5A3E22) else Color.White
        val strip = 6f
        var y = b.top
        while (y < b.bottom) {
            val sh = minOf(strip, b.bottom - y) + 0.5f
            val l = e.roadLeftAt(y + strip / 2); val rt = e.roadRightAt(y + strip / 2)
            if (b.zone == Zone.City) { // sidewalk slabs
                r(Slab, l - GC.CURB - GC.SIDEWALK_W, y, GC.SIDEWALK_W, sh); r(Slab, rt + GC.CURB, y, GC.SIDEWALK_W, sh)
            }
            if (b.zone == Zone.Bridge) { // deck beside the road, with the railing on it
                r(Deck, l - GC.CURB - 10, y, 10f, sh); r(Deck, rt + GC.CURB, y, 10f, sh)
                r(Rail, l - GC.CURB - 7, y, 4f, sh); r(Rail, rt + GC.CURB + 3, y, 4f, sh)
            }
            r(edge, l - GC.CURB, y, GC.CURB, sh)
            r(edge, rt, y, GC.CURB, sh)
            r(road, l, y, rt - l, sh)
            y += strip
        }
    }

    private val Slab = Color(0xFFB4B7BB)
    private val Deck = Color(0xFF7C8087)
    private val Rail = Color(0xFFB0B4BA)
    private val Post = Color(0xFF3A3D42)

    /** Where the road surface changes: an expansion joint and end pillars at a bridge, broken asphalt at dirt. */
    private fun DrawScope.drawRoadBorder(e: GameEngine, b: ZoneBorder, pal: Palette) {
        val y = e.yAtDistance(b.at)
        val l = e.roadLeftAt(y); val rt = e.roadRightAt(y)
        val bridge = b.before == Zone.Bridge || b.after == Zone.Bridge
        val dirt = b.before == Zone.Hills || b.after == Zone.Hills
        if (dirt && !bridge) {
            val before = roadFor(b.before, pal); val after = roadFor(b.after, pal)
            val col = 8f
            var x = l; var c = 0
            while (x < rt) {
                val off = (hash(c++, b.at.toInt() + 1) * 2 - 1) * 18f
                val cw = minOf(col, rt - x)
                if (off > 0) r(after, x, y, cw, off) else r(before, x, y + off, cw, -off)
                x += col
            }
        }
        if (bridge) {
            r(Color(0xFF26282C), l, y - 3, rt - l, 6f)
            r(Color(0xFF9A9EA5), l, y - 5, rt - l, 2f); r(Color(0xFF9A9EA5), l, y + 3, rt - l, 2f)
            for (px in floatArrayOf(l - GC.CURB - 16, rt + GC.CURB)) {
                r(Color(0xFF6B6F76), px, y - 16, 16f, 32f)
                r(Color(0xFFC9CCD1), px + 2, y - 14, 12f, 26f)
            }
        }
    }

    /** Curb stripes, lane dashes and other details that repeat along the road. */
    private fun DrawScope.drawMarkings(e: GameEngine) {
        val left = e.laneCenter(0) - GC.LANE_W / 2
        var y = -GC.DASH_PERIOD + e.roadOffset
        while (y < e.worldH + GC.DASH_PERIOD) {
            val row = y + 15f
            val zone = e.zoneAtY(row)
            val l = e.roadLeftAt(row); val rt = e.roadRightAt(row)
            val hills = zone == Zone.Hills
            val stripe = if (hills) Color(0xFF4A321C) else CurbRed
            r(stripe, l - GC.CURB, y, GC.CURB, 30f)
            r(stripe, rt, y, GC.CURB, 30f)

            // The divider beside a closed lane is left out; arrows show where to merge while it closes.
            val closing = e.narrowAtY(row)
            val side = e.narrowSideAtY(row).takeIf { closing > 0f }
            val dash = Color.White.copy(alpha = if (hills) 0.4f else 1f)
            if (side != Side.Left) r(dash, left + GC.LANE_W - 2, y, 4f, 30f)
            if (side != Side.Right) r(dash, left + 2 * GC.LANE_W - 2, y, 4f, 30f)
            if (side != null && closing < 0.9f) {
                val inset = GC.LANE_W * 0.3f * (1 - closing)
                for (k in 0 until 4) { // pixel merge arrow, pointing away from the closing lane
                    val ax = if (side == Side.Right) left + 2 * GC.LANE_W + inset + 12 - k * 4f else left + GC.LANE_W - inset - 16 + k * 4f
                    r(Color.White.copy(alpha = 0.8f), ax, y + k * 4f, 4f, 4f)
                }
            }
            if (hills) { // pebbles on the dirt track
                r(Color(0xFF5A4126), left + GC.ROAD_W * 0.2f, y + 12, 3f, 3f)
                r(Color(0xFF9B7A4E), left + GC.ROAD_W * 0.75f, y + 20, 4f, 3f)
            }
            if (zone == Zone.Bridge) { // railing posts
                r(Post, l - GC.CURB - 8, y, 6f, 10f)
                r(Post, rt + GC.CURB + 2, y, 6f, 10f)
            }
            y += GC.DASH_PERIOD
        }
    }

    private fun lighten(c: Color, t: Float) = mix(c, Color.White, t)
    private fun darken(c: Color, t: Float) = mix(c, Color.Black, t)

    private fun DrawScope.drawScenery(s: SceneryItem, pal: Palette, snow: Float) {
        when (s.type) {
            SceneryType.Bush -> drawBush(s, pal.bush)
            SceneryType.Tree -> drawTree(s, pal.bush, snow)
            SceneryType.Pine -> drawPine(s, pal.bush, snow)
            SceneryType.House -> drawHouse(s, snow, cottage = false)
            SceneryType.Cottage -> drawHouse(s, snow, cottage = true)
            SceneryType.Person -> drawPerson(s)
            SceneryType.Building -> drawBuilding(s, snow)
            SceneryType.Palm -> drawPalm(s, pal.bush)
            SceneryType.Rock -> drawRock(s, snow)
        }
    }

    private fun DrawScope.drawBuilding(s: SceneryItem, snow: Float) {
        val l = s.x - s.w / 2; val t = s.y - s.h / 2
        val body = Color(s.color)
        r(Color.Black.copy(alpha = 0.3f), l + 5, t + 5, s.w, s.h)                   // shadow
        r(body, l, t, s.w, s.h)
        r(mix(darken(body, 0.3f), Color.White, 0.85f * snow), l - 2, t - 4, s.w + 4, 6f) // roof ledge
        val win = Color(0xFF2B3A4A)
        var wy = t + 8
        while (wy < t + s.h - 12) {
            var wx = l + 6
            while (wx < l + s.w - 10) { r(win, wx, wy, 8f, 10f); wx += 14 }
            wy += 16
        }
    }

    private fun DrawScope.drawPalm(s: SceneryItem, leaf: Color) {
        // Big jungle tree: broad dark canopy with lighter fronds.
        val base = mix(Color(0xFF1E6B2A), leaf, 0.2f)
        r(Color(0xFF5C4033), s.x - 3, s.y, 6f, s.h * 0.4f)
        drawCircle(darken(base, 0.35f), s.w / 2, Offset(s.x, s.y - s.h * 0.1f))
        for (i in 0 until 5) {
            val a = i * 1.2566f
            val ox = kotlin.math.cos(a) * s.w * 0.28f; val oy = kotlin.math.sin(a) * s.h * 0.22f
            drawCircle(if (i % 2 == 0) base else lighten(base, 0.12f), s.w * 0.22f, Offset(s.x + ox, s.y - s.h * 0.12f + oy))
        }
    }

    private fun DrawScope.drawRock(s: SceneryItem, snow: Float) {
        val l = s.x - s.w / 2; val t = s.y - s.h / 2
        val c = Color(0xFF7D7468)
        r(Color.Black.copy(alpha = 0.25f), l + 3, t + 4, s.w, s.h)
        r(c, l + s.w * 0.15f, t, s.w * 0.7f, s.h * 0.3f)
        r(c, l, t + s.h * 0.3f, s.w, s.h * 0.7f)
        r(lighten(c, 0.2f), l + s.w * 0.2f, t + s.h * 0.1f, s.w * 0.3f, s.h * 0.25f)
        r(darken(c, 0.25f), l + s.w * 0.55f, t + s.h * 0.55f, s.w * 0.4f, s.h * 0.4f)
        if (snow > 0.01f) r(Color.White.copy(alpha = 0.85f * snow), l + s.w * 0.15f, t, s.w * 0.7f, s.h * 0.15f)
    }

    private fun DrawScope.drawTree(s: SceneryItem, leaf: Color, snow: Float) {
        val r = s.w / 2
        r(Color(0xFF5C4033), s.x - 3, s.y, 6f, s.h * 0.45f)                       // trunk
        drawCircle(darken(leaf, 0.25f), r, Offset(s.x, s.y - s.h * 0.15f))         // canopy
        drawCircle(leaf, r * 0.72f, Offset(s.x - r * 0.25f, s.y - s.h * 0.28f))
        drawCircle(lighten(leaf, 0.15f), r * 0.45f, Offset(s.x + r * 0.2f, s.y - s.h * 0.35f))
        if (snow > 0.01f) drawCircle(Color.White.copy(alpha = 0.85f * snow), r * 0.5f, Offset(s.x - r * 0.15f, s.y - s.h * 0.42f))
    }

    private fun DrawScope.drawPine(s: SceneryItem, leaf: Color, snow: Float) {
        // Evergreen: stays green in every season, only lightly tinted by it.
        val dark = mix(Color(0xFF1F5A2E), leaf, 0.15f)
        r(Color(0xFF4A3426), s.x - 2.5f, s.y + s.h * 0.3f, 5f, s.h * 0.2f)        // trunk
        // Three stacked tiers, drawn as stepped pixel rows.
        val tiers = 3
        for (t in 0 until tiers) {
            val tierTop = s.y - s.h / 2 + t * s.h * 0.22f
            val rows = 5
            for (i in 0 until rows) {
                val frac = (i + 1f) / rows
                val w = s.w * (0.35f + 0.65f * frac) * (0.7f + 0.15f * t)
                val c = if (i == 0 && snow > 0.01f) mix(dark, Color.White, 0.85f * snow) else if (i % 2 == 0) dark else lighten(dark, 0.08f)
                r(c, s.x - w / 2, tierTop + i * s.h * 0.07f, w, s.h * 0.075f)
            }
        }
    }

    private fun DrawScope.drawHouse(s: SceneryItem, snow: Float, cottage: Boolean) {
        val l = s.x - s.w / 2
        val body = Color(s.color)
        r(darken(body, 0.35f), l + 3, s.y + 3, s.w, s.h)                           // shadow
        r(body, l, s.y, s.w, s.h)
        r(Color(0xFF4A2E2B), s.x - 7, s.y + s.h - 18, 14f, 18f)                   // door
        r(Color(0xFFFFD23F), s.x + 4, s.y + s.h - 10, 2f, 2f)                     // knob
        val win = Color(0xFF99DDFF)
        if (cottage) {
            r(win, l + 6, s.y + 10, 10f, 10f); r(Color.White, l + 10, s.y + 10, 2f, 10f)
        } else {
            r(win, l + 6, s.y + 10, 11f, 11f); r(win, l + s.w - 17, s.y + 10, 11f, 11f)
            r(Color.White, l + 11, s.y + 10, 1f, 11f); r(Color.White, l + s.w - 12, s.y + 10, 1f, 11f)
        }
        // Roof: stepped pixel triangle (house) or flat slab with chimney (cottage).
        val roof = mix(Color(s.roofColor), Color.White, 0.85f * snow)
        if (cottage) {
            r(roof, l - 4, s.y - 12, s.w + 8, 12f)
            r(darken(roof, 0.2f), l - 4, s.y - 2, s.w + 8, 2f)
            r(Color(0xFF7A3B2E), l + s.w - 14, s.y - 22, 8f, 10f)                 // chimney
        } else {
            val steps = 6
            for (i in 0 until steps) {
                val w = (s.w + 8) * (1 - i / steps.toFloat())
                r(if (i % 2 == 0) roof else darken(roof, 0.12f), s.x - w / 2, s.y - (i + 1) * 4f, w, 4f)
            }
        }
    }

    private val Skin = Color(0xFFF1C27D)
    private val Hair = Color(0xFF3B2A1A)
    private val Pants = Color(0xFF2B3A55)

    private fun DrawScope.drawPerson(s: SceneryItem) {
        val step = floor(s.anim / 8).toInt() % 2 == 0
        val l = s.x - 5
        val t = s.y - 9
        r(Color.Black.copy(alpha = 0.25f), l, t + 17, 10f, 2f)                    // shadow
        r(Pants, l + 2, t + 12, 2f, if (step) 6f else 4f)                          // legs swap each step
        r(Pants, l + 6, t + 12, 2f, if (step) 4f else 6f)
        r(Color(s.color), l + 1, t + 6, 8f, 7f)                                    // shirt
        r(Skin, l, t + 7, 1f, 4f); r(Skin, l + 9, t + 7, 1f, 4f)                    // arms
        r(Skin, l + 2, t + 1, 6f, 5f)                                              // head
        r(Hair, l + 2, t, 6f, 2f)
    }

    /** Lit windows at night, drawn above the dark overlay. */
    private fun DrawScope.drawHouseLights(e: GameEngine, night: Float) {
        val glow = Color(0xFFFFE08A).copy(alpha = 0.9f * night)
        e.scenery.forEach { s ->
            val l = s.x - s.w / 2
            when (s.type) {
                SceneryType.House -> { r(glow, l + 6, s.y + 10, 11f, 11f); r(glow, l + s.w - 17, s.y + 10, 11f, 11f) }
                SceneryType.Cottage -> r(glow, l + 6, s.y + 10, 10f, 10f)
                SceneryType.Building -> {
                    val t = s.y - s.h / 2
                    var wy = t + 8; var k = 0
                    while (wy < t + s.h - 12) {
                        var wx = l + 6
                        while (wx < l + s.w - 10) { if (hash(k++, s.color.toInt()) > 0.45f) r(glow, wx, wy, 8f, 10f); wx += 14 }
                        wy += 16
                    }
                }
                else -> {}
            }
        }
    }

    private fun DrawScope.drawBush(s: SceneryItem, c: Color) {
        drawCircle(c, s.w / 2, Offset(s.x, s.y))
        drawCircle(c, s.w / 3, Offset(s.x - s.w / 4, s.y + 2))
        drawCircle(c, s.w / 3, Offset(s.x + s.w / 4, s.y + 2))
    }

    private fun DrawScope.drawPack(p: HealthPack) {
        rotate(degrees = p.rotation * 57.29578f, pivot = Offset(p.x, p.y)) {
            r(PackRed.copy(alpha = 0.25f), p.x - p.w / 2 - 5, p.y - p.h / 2 - 5, p.w + 10, p.h + 10) // glow
            r(Color.White, p.x - p.w / 2, p.y - p.h / 2, p.w, p.h)
            r(PackRed, p.x - 3, p.y - p.h / 3, 6f, p.h / 3 * 2)
            r(PackRed, p.x - p.w / 3, p.y - 3, p.w / 3 * 2, 6f)
        }
    }

    fun DrawScope.drawVehicle(cx: Float, cy: Float, w: Float, h: Float, body: Color, type: TrafficType, nitro: Boolean) {
        val l = cx - w / 2; val t = cy - h / 2
        if (type == TrafficType.Truck) {
            r(Color(0xFF333333), l, t, w, 30f)
            r(body, l + 2, t + 25, w - 4, h - 28)
            var ly = t + 35
            while (ly < cy + h / 2 - 10) { r(Color(0xFFBBBBBB), l + 4, ly - 1, w - 8, 2f); ly += 15 }
            r(Glass, l + 4, t + 5, w - 8, 6f)
        } else {
            r(body, l, t, w, h)
            r(Glass, l + 3, cy - h / 4, w - 6, 8f)
            r(Glass, l + 3, cy + h / 4, w - 6, 5f)
            if (type == TrafficType.Weaver) {
                r(Color.White, cx - 4, t, 2f, h)
                r(Color.White, cx + 2, t, 2f, h)
            }
        }
        if (nitro) {
            r(Color(0xFF00E5FF), cx - w / 4, cy + h / 2, w / 2, 10 + Random.nextFloat() * 10)
            r(Color.White, cx - w / 8, cy + h / 2, w / 4, 5 + Random.nextFloat() * 5)
        }
        r(HeadLight, l + 2, t, 5f, 3f)
        r(HeadLight, l + w - 7, t, 5f, 3f)
        r(TailLight, l + 2, t + h - 3, 5f, 3f)
        r(TailLight, l + w - 7, t + h - 3, 5f, 3f)
    }
}

