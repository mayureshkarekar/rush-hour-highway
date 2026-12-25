package com.rushhour.highway.ui.game

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import com.rushhour.highway.domain.engine.Coin
import com.rushhour.highway.domain.engine.DayTime
import com.rushhour.highway.domain.engine.EnvState
import com.rushhour.highway.domain.engine.GC
import com.rushhour.highway.domain.engine.GameEngine
import com.rushhour.highway.domain.engine.HealthPack
import com.rushhour.highway.domain.engine.Obstacle
import com.rushhour.highway.domain.engine.ObstacleType
import com.rushhour.highway.domain.engine.Phase
import com.rushhour.highway.domain.engine.SCENERY_MIX
import com.rushhour.highway.domain.engine.SceneryItem
import com.rushhour.highway.domain.engine.SceneryType
import com.rushhour.highway.domain.engine.Season
import com.rushhour.highway.domain.engine.Side
import com.rushhour.highway.domain.engine.TrafficType
import com.rushhour.highway.domain.engine.Zone
import com.rushhour.highway.domain.engine.ZoneMap
import com.rushhour.highway.domain.engine.overlaps
import com.rushhour.highway.domain.model.Paint
import com.rushhour.highway.domain.model.Vehicle
import com.rushhour.highway.ui.components.PixelIcon
import com.rushhour.highway.ui.components.drawPixelIcon
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/** Draws the world in spec px, mirroring web Renderer.ts (GAME_SPEC §8). Caller applies the scale. */
object GameRenderer {
    private val CurbRed = Color(0xFFCC3333)
    private val Glass = Color(0xFF99DDFF)
    private val HeadLight = Color(0xFFFFFFCC)
    private val TailLight = Color(0xFFFF3333)
    private val PackRed = Color(0xFFFF1744)
    private val CoinGold = Color(0xFFFFC928)
    /** How much of the player's car shows through the dark at night. */
    private const val NIGHT_CAR_ALPHA = 0.75f

    /** Red glow in stepped frames along the screen edges, strongest at the outside. */
    fun DrawScope.drawCrashGlow(alpha: Float) {
        val step = size.width * GC.FLASH_REACH / GC.FLASH_STEPS
        for (i in 0 until GC.FLASH_STEPS) {
            val c = PackRed.copy(alpha = alpha * (GC.FLASH_STEPS - i) / GC.FLASH_STEPS)
            val o = i * step
            drawRect(c, Offset(o, o), Size(size.width - 2 * o, step))
            drawRect(c, Offset(o, size.height - o - step), Size(size.width - 2 * o, step))
            drawRect(c, Offset(o, o + step), Size(step, size.height - 2 * (o + step)))
            drawRect(c, Offset(size.width - o - step, o + step), Size(step, size.height - 2 * (o + step)))
        }
    }

    /** [crash]: progress of the crash scene, null while driving. [steady]: the protected car fades instead of blinking. [bestLineY]: where the best distance is, if in sight. */
    fun DrawScope.drawWorld(e: GameEngine, env: EnvState, timeSec: Float, vehicle: Vehicle, paint: Paint, steady: Boolean = false, crash: Float? = null, bestLineY: Float? = null) {
        val pal = palette(env.season)
        val zp = ZoneMap.phaseAt(e.roadPosition, e.route)
        val snow = env.season.weight(Season.Winter)
        drawEnvironment(e, pal, zp, timeSec, snow)
        val p = e.player
        val blinkHidden = crash == null && !steady && p.invuln > 0 && floor(p.invuln / 4).toInt() % 2 == 0
        drawLongShadows(e, env.time.weight(DayTime.Evening), playerHidden = blinkHidden)
        e.scenery.forEach { drawScenery(it, pal, snow) }
        drawSunset(e, env.time.weight(DayTime.Evening))
        bestLineY?.let { drawBestLine(e, it) }
        e.obstacles.forEach { drawObstacle(it) }
        e.coins.forEach { drawCoin(it, timeSec) }
        e.packs.forEach { drawPack(it) }
        e.traffic.forEach { drawVehicle(it.x, it.y, it.w, it.h, Color(it.color), it.type, nitro = false) }
        val faded = crash == null && steady && p.invuln > 0
        if (faded) drawContext.canvas.saveLayer(Rect(Offset(p.x, p.y), p.h * 2), androidx.compose.ui.graphics.Paint().apply { alpha = GC.GHOST_ALPHA })
        if (crash != null) drawWreck(p.x, p.y, vehicle, paint, crash)
        else if (!blinkHidden) drawPlayerCar(p.x, p.y, vehicle, Color(paint.argb), p.usingNitro)
        if (faded) drawContext.canvas.restore()

        drawWeather(e, env.season, timeSec)
        drawLighting(e, env.time, blinkHidden || crash != null)
        val dark = env.time.weight(DayTime.Night)
        if (dark > 0.01f && crash == null && !blinkHidden) { // the player's car stays bright at night
            val layer = androidx.compose.ui.graphics.Paint().apply { alpha = NIGHT_CAR_ALPHA * dark * (if (faded) GC.GHOST_ALPHA else 1f) }
            drawContext.canvas.saveLayer(Rect(Offset(p.x, p.y), p.h * 2), layer)
            drawPlayerCar(p.x, p.y, vehicle, Color(paint.argb), p.usingNitro)
            drawContext.canvas.restore()
        }
        if (crash != null) drawFire(p.x, p.y, crash)
        val night = env.time.weight(DayTime.Night)
        if (night > 0.01f) {
            e.obstacles.forEach { drawReflectors(it, night) }
            // Coins shine through the dark, except under a vehicle.
            e.coins.forEach { c ->
                if (e.traffic.any { overlaps(it, c) }) return@forEach
                drawCircle(CoinGold.copy(alpha = 0.18f * night), c.w, Offset(c.x, c.y))
                drawCoin(c, timeSec, alpha = 0.85f * night)
            }
        }
        e.traffic.forEach {
            if (it.type == TrafficType.Tractor) drawBeacon(it.x, it.y + it.h / 2 - 16, timeSec)
        }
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

    /** Evening: warm light on both sides of the road, strongest towards the low sun on the left. */
    private fun DrawScope.drawSunset(e: GameEngine, evening: Float) {
        if (evening < 0.01f) return
        val left = e.laneCenter(0) - GC.LANE_W / 2 - GC.CURB; val right = left + GC.ROAD_W + 2 * GC.CURB
        r(Color(0xFFFF7A1F).copy(alpha = 0.38f * evening), 0f, 0f, left, e.worldH)
        r(Color(0xFFFF6A2A).copy(alpha = 0.26f * evening), right, 0f, e.worldW - right, e.worldH)
        val band = left / 5
        for (i in 0 until 5) r(Color(0xFFFFC24D).copy(alpha = 0.35f * (1 - i / 5f) * evening), i * band, 0f, band, e.worldH)
    }

    /** Evening: everything tall throws a long shadow away from the sun, to the right. */
    private fun DrawScope.drawLongShadows(e: GameEngine, evening: Float, playerHidden: Boolean) {
        if (evening < 0.01f) return
        val c = Color(0xFF1C0E2E).copy(alpha = 0.32f * evening)
        fun shadow(x: Float, y: Float, w: Float, h: Float, length: Float) {
            val l = x - w / 2; val t = y - h / 2; val down = length * 0.35f
            drawPath(Path().apply {
                moveTo(l, t); lineTo(l + w, t); lineTo(l + w + length, t + down)
                lineTo(l + w + length, t + h + down); lineTo(l + length, t + h + down); lineTo(l, t + h); close()
            }, c)
        }
        for (s in e.scenery) {
            val length = when (s.type) {
                SceneryType.Building -> 60f
                SceneryType.House, SceneryType.Cottage -> 40f
                SceneryType.Bush, SceneryType.Rock, SceneryType.Person -> 12f
                SceneryType.Umbrella -> 16f
                else -> 30f
            }
            val narrow = if (s.type == SceneryType.Cactus) 0.4f else if (length == 30f) 0.7f else 1f
            shadow(s.x, s.y, s.w * narrow, s.h * narrow, length)
        }
        for (v in e.traffic) shadow(v.x, v.y, v.w, v.h - 6, if (v.type.slow) 24f else 16f)
        if (!playerHidden) shadow(e.player.x, e.player.y, e.player.w, e.player.h - 6, 16f)
    }

    private fun DrawScope.drawLighting(e: GameEngine, p: Phase<DayTime>, playerHidden: Boolean) {
        val evening = p.weight(DayTime.Evening)
        val night = p.weight(DayTime.Night)
        if (evening > 0.01f) {
            // Only a light tint: a vehicle's colour tells its speed, so it must stay recognisable.
            drawRect(Color(0xFFFF7A3D).copy(alpha = 0.10f * evening), Offset.Zero, Size(e.worldW, e.worldH))
            drawHouseLights(e, 0.6f * evening)
        }
        if (night > 0.01f) {
            drawRect(Color(0xFF070B1E).copy(alpha = 0.62f * night), Offset.Zero, Size(e.worldW, e.worldH))
            // Headlight beams and glowing tail lights, drawn over the dark overlay.
            val glow = Color(0xFFFF3333).copy(alpha = 0.7f * night)
            // Traffic beams are kept very faint so they don't clutter the road; the player's is brighter.
            fun lights(cx: Float, cy: Float, w: Float, h: Float, beamAlpha: Float) {
                val beam = Color(0xFFFFF3B0).copy(alpha = beamAlpha * night)
                val top = cy - h / 2
                val path = Path().apply {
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
            if (!playerHidden) {
                lights(e.player.x, e.player.y, e.player.w, e.player.h, beamAlpha = 0f)
                drawHeadlight(e.player.x, e.player.y - e.player.h / 2, e.player.w, night)
            }
        }
    }

    /** Warm beam in pixel rows that widens and fades out ahead of the car, with a brighter core. */
    private fun DrawScope.drawHeadlight(cx: Float, top: Float, w: Float, night: Float) {
        val rows = 22
        for (i in 0 until rows) {
            val far = i / rows.toFloat()
            val half = w / 2 + far * 40
            val fade = (1 - far) * (1 - far) * night
            val y = top - (i + 1) * 8f
            r(Color(0xFFFFC56B).copy(alpha = 0.30f * fade), cx - half, y, half * 2, 8f)
            r(Color(0xFFFFE3A3).copy(alpha = 0.28f * fade), cx - half * 0.6f, y, half * 1.2f, 8f)
        }
    }

    private fun DrawScope.r(c: Color, x: Float, y: Float, w: Float, h: Float) = drawRect(c, Offset(x, y), Size(w, h))

    // --- Zones: ground, road surface and edges ---

    private fun zoneMix(p: Phase<Zone>, f: (Zone) -> Color) = mix(f(p.from), f(p.to), p.blend)

    private fun groundFor(z: Zone, pal: Palette): Color = when (z) {
        Zone.City -> mix(Color(0xFF8A8D91), Color.White, if (pal.grass.red > 0.8f) 0.5f else 0f) // pavement, snowy in winter
        Zone.Village -> pal.grass
        Zone.Jungle -> darken(mix(pal.grass, Color(0xFF14401A), 0.6f), 0.15f)
        Zone.Hills -> mix(pal.grass, Color(0xFF8A6A3E), 0.65f)
        Zone.Bridge -> Color(0xFF1F5E8C)
        Zone.Desert -> dusted(Color(0xFFD9A860), pal)
        Zone.Beach -> dusted(Color(0xFFEBD9A0), pal)
        Zone.Blossom -> mix(pal.grass, Color(0xFF7DB06A), 0.5f)
    }

    /** Sand, lightly covered in winter. */
    private fun dusted(sand: Color, pal: Palette) = mix(sand, Color.White, if (pal.grass.red > 0.8f) 0.35f else 0f)

    /** Marks on the ground that scroll with the road: wind ripples, the shoreline, fallen petals. */
    private fun DrawScope.drawGround(e: GameEngine, zp: Phase<Zone>, t: Float) {
        val desert = zp.weight(Zone.Desert); val beach = zp.weight(Zone.Beach); val blossom = zp.weight(Zone.Blossom)
        val scrolled = e.roadPosition / GC.DIST_MULT
        val span = e.worldH + 40
        fun marks(count: Int, salt: Int, draw: (Int, Float, Float) -> Unit) {
            for (i in 0 until count) draw(i, hash(i, salt) * e.worldW, (hash(i, salt + 1) * span + scrolled) % span - 20)
        }
        if (desert > 0.01f) marks(46, 21) { i, x, y -> r(Color(0xFFB98544).copy(alpha = 0.55f * desert), x, y, 14f + hash(i, 23) * 16, 3f) }
        if (beach > 0.01f) {
            marks(40, 24) { _, x, y -> r(Color(0xFFCDB676).copy(alpha = 0.7f * beach), x, y, 5f, 3f) }
            var y = -8f
            while (y < e.worldH) { // the sea along the left edge, with waves washing in
                val wave = 20f + 4f * floor(sin((y - scrolled % 100_000f) * 0.03f + t * 1.6f) * 2f)
                r(Color(0xFF2E9CCA).copy(alpha = beach), 0f, y, wave, 8f)
                r(Color.White.copy(alpha = 0.85f * beach), wave, y, 4f, 8f)
                y += 8f
            }
        }
        if (blossom > 0.01f) marks(110, 27) { i, x, y ->
            r((if (i % 2 == 0) Color(0xFFFFB7D5) else Color(0xFFFFDCEA)).copy(alpha = 0.9f * blossom), x, y, 4f, 3f)
        }
    }

    private fun roadFor(z: Zone, pal: Palette): Color = when (z) {
        Zone.Hills -> Color(0xFF7A5A36) // dirt track
        Zone.Village -> mix(pal.road, Color(0xFF6A6052), 0.45f) // worn tarmac
        Zone.Bridge -> Color(0xFF55585E)
        else -> pal.road
    }

    private fun roadColor(pal: Palette, zp: Phase<Zone>) = zoneMix(zp) { roadFor(it, pal) }

    private fun DrawScope.drawEnvironment(e: GameEngine, pal: Palette, zp: Phase<Zone>, t: Float, snow: Float) {
        val h = e.worldH
        val left = e.laneCenter(0) - GC.LANE_W / 2 // full three-lane road; closed lanes are cut off below
        val rw = GC.ROAD_W
        r(zoneMix(zp) { groundFor(it, pal) }, 0f, 0f, e.worldW, h)

        drawGround(e, zp, t)
        val water = zp.weight(Zone.Bridge)
        if (water > 0.01f) {
            // Scrolling ripples on the river.
            for (i in 0 until 40) {
                val y = (hash(i, 11) * (h + 40) + t * 20 + hash(i, 12) * 900) % (h + 40) - 20
                val x = hash(i, 13) * e.worldW
                if (x > e.roadLeftAt(y) - 26 && x < e.roadRightAt(y) + 14) continue
                r(Color(0xFF8FC6EA).copy(alpha = 0.5f * water), x, y, 10f + hash(i, 14) * 12, 2f)
            }
        }
        val city = zp.weight(Zone.City)

        val hills = zp.weight(Zone.Hills)
        val village = zp.weight(Zone.Village)
        // Gravel in the village and earth in the hills instead of a painted curb.
        val edge = mix(mix(Color.White, Color(0xFFB5A585), village), Color(0xFF5A3E22), hills)
        val road = mix(roadColor(pal, zp), Color.White, 0.2f * snow) // a thin layer of snow
        // Road and edges in pixel strips: where a lane drops, its edge slants in along the road. A straight road is one strip,
        // which saves hundreds of rectangles per frame. (Lane drops are much longer than the screen, so its ends tell.)
        val narrow = e.narrowAtY(0f)
        val straight = narrow == e.narrowAtY(h) && (narrow == 0f || narrow == 1f)
        val strip = if (straight) h else 6f
        var sy = 0f
        while (sy < h) {
            val l = e.roadLeftAt(sy + strip / 2); val rt = e.roadRightAt(sy + strip / 2)
            if (city > 0.01f) { // sidewalk slabs beside the road
                val slab = Color(0xFFB4B7BB).copy(alpha = city)
                r(slab, l - GC.CURB - 22, sy, 22f, strip); r(slab, rt + GC.CURB, sy, 22f, strip)
            }
            r(edge, l - GC.CURB, sy, GC.CURB, strip + 0.5f)
            r(road, l, sy, rt - l, strip + 0.5f)
            r(edge, rt, sy, GC.CURB, strip + 0.5f)
            if (water > 0.01f) { // bridge railing follows the slanting edge
                val rail = Color(0xFFB0B4BA).copy(alpha = water)
                r(rail, l - GC.CURB - 7, sy, 4f, strip); r(rail, rt + GC.CURB + 3, sy, 4f, strip)
            }
            sy += strip
        }
        if (village > 0.01f) drawVillageRoad(e, village)
        if (hills > 0.01f) drawDirtRoad(e, hills, snow)
        val tracks = snow * (1 - hills) // the dirt track has its ruts
        if (tracks > 0.01f) drawTyreTracks(e, roadColor(pal, zp), tracks)
        var y = -GC.DASH_PERIOD + e.roadOffset
        val stripe = mix(mix(CurbRed, Color(0xFF96866A), village), Color(0xFF4A321C), hills)
        val dash = Color.White.copy(alpha = 1f - 0.6f * hills)
        while (y < h + GC.DASH_PERIOD) {
            val l = e.roadLeftAt(y + 15f); val rt = e.roadRightAt(y + 15f)
            r(stripe, l - GC.CURB, y, GC.CURB, 30f)
            r(stripe, rt, y, GC.CURB, 30f)
            // The divider beside a closed lane is left out; arrows show where to merge while it closes.
            val closing = e.narrowAtY(y + 15f)
            val side = e.narrowSideAtY(y + 15f).takeIf { closing > 0f }
            if (side != Side.Left) r(dash, left + GC.LANE_W - 2, y, 4f, 30f)
            if (side != Side.Right) r(dash, left + 2 * GC.LANE_W - 2, y, 4f, 30f)
            if (side != null && closing < 0.9f) {
                val inset = GC.LANE_W * 0.3f * (1 - closing)
                for (k in 0 until 4) { // pixel merge arrow, pointing away from the closing lane
                    val ax = if (side == Side.Right) left + 2 * GC.LANE_W + inset + 12 - k * 4f else left + GC.LANE_W - inset - 16 + k * 4f
                    r(Color.White.copy(alpha = 0.8f), ax, y + k * 4f, 4f, 4f)
                }
            }
            if (water > 0.01f) { // bridge railing posts
                r(Color(0xFF3A3D42).copy(alpha = water), l - GC.CURB - 8, y, 6f, 10f)
                r(Color(0xFF3A3D42).copy(alpha = water), rt + GC.CURB + 2, y, 6f, 10f)
            }
            y += GC.DASH_PERIOD
        }
        if (snow > 0.01f) drawSnowBanks(e, snow)
    }

    /** Calls [draw] for every [size] px row that scrolls with the road: its number, which stays the same while it is in sight, and its top. */
    private fun rows(e: GameEngine, size: Float, draw: (Int, Float) -> Unit) {
        val scrolled = e.roadPosition / GC.DIST_MULT
        val first = floor(scrolled / size).toInt()
        val offset = scrolled - first * size
        for (j in 0..(e.worldH / size).toInt() + 1) draw(first - j, offset + (j - 1) * size)
    }

    /** Repair patches, cracks, and grass growing over the edges. */
    private fun DrawScope.drawVillageRoad(e: GameEngine, a: Float) {
        val left = e.laneCenter(0) - GC.LANE_W / 2
        rows(e, 60f) { n, y ->
            val x = left + 14 + hash(n, 51) * (GC.ROAD_W - 90)
            val fits = x > e.roadLeftAt(y) + 6 && x + 62 < e.roadRightAt(y) - 6
            val kind = hash(n, 52)
            if (fits && kind < 0.28f) { // patch with a lighter rim
                val w = 34 + hash(n, 53) * 26; val h = 22 + hash(n, 54) * 24
                r(Color.White.copy(alpha = 0.07f * a), x - 2, y - 2, w + 4, h + 4)
                r(Color(0xFF26262A).copy(alpha = 0.22f * a), x, y, w, h)
            } else if (fits && kind < 0.75f) { // crack in pixel steps
                for (k in 0 until 6) r(Color(0xFF211F1D).copy(alpha = 0.6f * a), x + floor(hash(n * 7 + k, 55) * 4) * 3 + k * 2, y + k * 6, 3f, 7f)
            }
        }
        drawVerge(e, Color(0xFF4F8A35), 0.75f, a)
    }

    /** Wheel ruts, stones, and tufts of dry grass at the edges. */
    private fun DrawScope.drawDirtRoad(e: GameEngine, a: Float, snow: Float) {
        val stones = if (snow > 0.5f) 2 else 4 // half of them under the snow
        val rut = Color(0xFF5E4326).copy(alpha = 0.6f * a); val ridge = Color(0xFF957048).copy(alpha = 0.5f * a)
        rows(e, 72f) { n, y ->
            val l = e.roadLeftAt(y); val rt = e.roadRightAt(y)
            for (lane in 0 until GC.LANES) for (wheel in 0..1) {
                val x = e.laneCenter(lane) + (if (wheel == 0) -18f else 9f) + floor(hash(n, 61 + lane) * 3f) * 2f
                if (x < l || x + 9 > rt) continue
                r(rut, x, y, 9f, 72f)
                r(ridge, x + 9, y, 2f, 72f)
            }
            for (k in 0 until stones) {
                val x = l + 8 + hash(n, 65 + k) * (rt - l - 20)
                val size = 3f + floor(hash(n, 81 + k) * 3f)
                r(Color(0xFF3F2D1A).copy(alpha = 0.5f * a), x + 1, y + 11 + k * 17, size, size)
                r((if (k % 2 == 0) Color(0xFFA08A6C) else Color(0xFF8C8378)).copy(alpha = a), x, y + 9 + k * 17, size, size)
            }
        }
        if (snow < 0.5f) drawVerge(e, Color(0xFF8C8A3C), 0.6f, a)
    }

    /** Tufts of grass reaching over the road's edges; [share] of the rows have one. */
    private fun DrawScope.drawVerge(e: GameEngine, grass: Color, share: Float, a: Float) {
        rows(e, 28f) { n, y ->
            for (side in 0..1) {
                if (hash(n, 71 + side) > share) continue
                val w = 5f + floor(hash(n, 73 + side) * 8f)
                val x = if (side == 0) e.roadLeftAt(y) - GC.CURB else e.roadRightAt(y) + GC.CURB - w
                r(darken(grass, 0.25f).copy(alpha = a), x, y + 3, w, 7f)
                r(grass.copy(alpha = a), if (side == 0) x else x + 3, y, w - 3, 7f)
            }
        }
    }

    /** Snow pushed to both sides of the road, with an uneven edge and a rim of slush. */
    private fun DrawScope.drawSnowBanks(e: GameEngine, snow: Float) {
        val white = Color(0xFFEEF3F8).copy(alpha = snow); val slush = Color(0xFFAEB8C4).copy(alpha = 0.8f * snow)
        // Collected into two shapes, because hundreds of single rectangles cost frames.
        val banks = Path(); val rims = Path()
        rows(e, 12f) { n, y ->
            val l = e.roadLeftAt(y + 6) - GC.CURB / 2; val rt = e.roadRightAt(y + 6) + GC.CURB / 2
            val wl = floor(3f + hash(n.floorDiv(4), 31) * 9f + hash(n, 33) * 4f)
            val wr = floor(3f + hash(n.floorDiv(4), 32) * 9f + hash(n, 34) * 4f)
            banks.addRect(Rect(l, y, l + wl, y + 12)); rims.addRect(Rect(l + wl, y, l + wl + 3, y + 12))
            banks.addRect(Rect(rt - wr, y, rt, y + 12)); rims.addRect(Rect(rt - wr - 3, y, rt - wr, y + 12))
        }
        drawPath(rims, slush)
        drawPath(banks, white)
    }

    /** Bare road where wheels have run: two broken lines in every lane. */
    private fun DrawScope.drawTyreTracks(e: GameEngine, bare: Color, snow: Float) {
        val tracks = bare.copy(alpha = 0.75f * snow)
        rows(e, 64f) { n, y ->
            val l = e.roadLeftAt(y); val rt = e.roadRightAt(y)
            for (lane in 0 until GC.LANES) for (wheel in 0..1) {
                if (hash(n, 35 + lane * 2 + wheel) < 0.15f) continue
                val x = e.laneCenter(lane) + (if (wheel == 0) -15f else 8f) + floor(hash(n.floorDiv(2), 41 + lane) * 3f) * 2f
                if (x < l || x + 7 > rt) continue
                r(tracks, x, y, 7f, 64f)
            }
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
            SceneryType.Cactus -> drawCactus(s)
            SceneryType.CoconutPalm -> drawCoconutPalm(s)
            SceneryType.Umbrella -> drawUmbrella(s)
            SceneryType.CherryTree -> drawTree(s, Color(0xFFFF9CC4), snow)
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

    private fun DrawScope.drawCactus(s: SceneryItem) {
        val l = s.x - s.w / 2; val t = s.y - s.h / 2
        val c = Color(0xFF3F8F46); val light = lighten(c, 0.2f)
        r(Color.Black.copy(alpha = 0.2f), l + 4, t + s.h - 3, s.w, 5f)
        r(c, s.x - 4, t, 8f, s.h)                                                  // trunk
        r(c, l, t + s.h * 0.45f, s.w / 2, 5f); r(c, l, t + s.h * 0.2f, 5f, s.h * 0.25f + 5) // left arm
        r(c, s.x, t + s.h * 0.6f, s.w / 2, 5f); r(c, l + s.w - 5, t + s.h * 0.35f, 5f, s.h * 0.25f + 5)
        r(light, s.x - 2, t + 3, 2f, s.h - 6)
        r(Color(0xFFFF6FA0), s.x - 2, t - 3, 4f, 4f)                               // flower
    }

    /** Seen from above: a ring of long leaves with coconuts in the middle. */
    private fun DrawScope.drawCoconutPalm(s: SceneryItem) {
        val leaf = Color(0xFF3DA35D)
        for (i in 0 until 7) rotate(i * 51.4f + s.w, Offset(s.x, s.y)) {
            r(Color.Black.copy(alpha = 0.18f), s.x, s.y + 1, s.w * 0.55f, 8f)
            r(if (i % 2 == 0) leaf else darken(leaf, 0.2f), s.x, s.y - 4, s.w * 0.55f, 7f)
            r(lighten(leaf, 0.3f), s.x + 4, s.y - 1, s.w * 0.45f, 1.5f)
        }
        r(Color(0xFF6B4226), s.x - 5, s.y - 4, 5f, 5f); r(Color(0xFF6B4226), s.x + 1, s.y, 5f, 5f)
    }

    /** Striped beach umbrella from above, beside a towel. */
    private fun DrawScope.drawUmbrella(s: SceneryItem) {
        val c = Color(s.color); val rad = s.w / 2
        r(lighten(c, 0.6f), s.x + 2, s.y + 4, 13f, 24f)
        drawCircle(Color.Black.copy(alpha = 0.2f), rad, Offset(s.x + 3, s.y + 4))
        for (i in 0 until 8) drawArc(if (i % 2 == 0) c else Color.White, i * 45f, 45f, true, Offset(s.x - rad, s.y - rad), Size(rad * 2, rad * 2))
        r(darken(c, 0.3f), s.x - 2, s.y - 2, 4f, 4f)
    }

    /** A small picture of a scene for the shop, filling a [w] x [h] spec px area. */
    fun DrawScope.drawScenePreview(zone: Zone, w: Float, h: Float) {
        val pal = seasonPalettes.getValue(Season.Summer)
        r(groundFor(zone, pal), 0f, 0f, w, h)
        r(CurbRed, w - 30, 0f, 4f, h)
        r(roadFor(zone, pal), w - 26, 0f, 26f, h)
        val kinds = SCENERY_MIX[zone].orEmpty().map { it.first }.filter { it != SceneryType.Person }
        listOf(0.27f to 0.32f, 0.5f to 0.74f).forEachIndexed { i, (x, y) ->
            val type = kinds.getOrNull(i % kinds.size.coerceAtLeast(1)) ?: return@forEachIndexed
            val fit = minOf(1f, h * 0.55f / type.minH)
            scale(fit, Offset(w * x, h * y)) {
                drawScenery(SceneryItem(w * x, h * y, type, type.minW, type.minH, GC.SHIRT_COLORS[0], GC.ROOF_COLORS[0]), pal, 0f)
            }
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

    /** The player's car spinning to a stop, scorched. */
    private fun DrawScope.drawWreck(x: Float, y: Float, vehicle: Vehicle, paint: Paint, t: Float) {
        val spin = 1 - (1 - t) * (1 - t) * (1 - t)
        for (i in 0 until 4) r(Color(0x44000000), x - 14 + i * 7, y - 20 + i * 9, 10f, 10f) // skid marks
        rotate(GC.CRASH_SCENE_SPIN * spin, Offset(x, y)) {
            drawPlayerCar(x, y, vehicle, darken(Color(paint.argb), 0.45f * spin), nitro = false)
        }
    }

    /** Flying parts, then flames and rising smoke; drawn over the night overlay so it glows. */
    private fun DrawScope.drawFire(x: Float, y: Float, t: Float) {
        val fly = 1 - (1 - t) * (1 - t)
        for (i in 0 until 16) {
            val angle = i * 0.3927f + (i % 3) * 0.2f
            val far = (40 + (i * 37) % 70) * fly
            val size = 3f + i % 3 * 2
            val c = if (i % 2 == 0) Color(0xFFFFA51F) else Color(0xFFFFE27A)
            r(c.copy(alpha = 1 - t), x + cos(angle) * far - size / 2, y + sin(angle) * far - size / 2, size, size)
        }
        for (i in 0 until 9) {
            val age = (t * 2.2f + i * 0.31f) % 1f
            val drift = ((i * 13) % 9 - 4) * 3f
            val smoke = 8f + age * 16
            r(Color(0xFF55555A).copy(alpha = 0.55f * (1 - age)), x + drift - smoke / 2, y - 10 - age * 70 - smoke / 2, smoke, smoke)
        }
        for (i in 0 until 8) {
            val age = (t * 3.5f + i * 0.27f) % 1f
            val size = 12f * (1 - age) + 3
            val c = when { age < 0.3f -> Color(0xFFFFF3B0); age < 0.6f -> Color(0xFFFFA51F); else -> Color(0xFFE63946) }
            r(c.copy(alpha = 0.9f * (1 - age * 0.6f)), x + ((i * 7) % 9 - 4) * 3f - size / 2, y - age * 28 - size / 2, size, size)
        }
    }

    /** Checkered line across the road, like a finish line. */
    private fun DrawScope.drawBestLine(e: GameEngine, y: Float) {
        val side = GC.BEST_LINE_H / 2
        val left = e.roadLeftAt(y); val right = e.roadRightAt(y)
        for (row in 0..1) {
            var x = left
            var i = row
            while (x < right) {
                r(if (i % 2 == 0) CoinGold else Color(0xFF1A1426), x, y - side + row * side, minOf(side, right - x), side)
                x += side; i++
            }
        }
    }

    /** The coin icon, spinning: its width changes in steps. */
    private fun DrawScope.drawCoin(c: Coin, timeSec: Float, alpha: Float = 1f) {
        val h = c.h + 4
        val w = floatArrayOf(1f, 0.7f, 0.25f, 0.7f)[(timeSec * 8).toInt() % 4] * h
        drawPixelIcon(PixelIcon.Coin, Offset(c.x - w / 2, c.y - h / 2), Size(w, h), alpha = alpha)
    }

    private fun DrawScope.drawObstacle(o: Obstacle) {
        val l = o.x - o.w / 2; val t = o.y - o.h / 2
        val orange = Color(0xFFFF7A1A)
        val shade = Color(0x55000000)
        when (o.type) {
            ObstacleType.Cones -> for (i in 0 until 3) {
                val cx = l + 7 + i * 15f
                r(shade, cx - 7, t + 13, 15f, 4f)
                r(Color(0xFFB84A00), cx - 7, t + 11, 14f, 4f) // base
                r(orange, cx - 5, t + 7, 10f, 4f)
                r(Color.White, cx - 3.5f, t + 4, 7f, 3f)
                r(orange, cx - 2, t, 4f, 4f)
            }
            ObstacleType.Barrels -> for (i in 0 until 2) {
                val x = l + i * 23f
                r(shade, x + 2, t + 3, 21f, 21f)
                r(orange, x, t, 21f, 22f)
                r(Color.White, x, t + 5, 21f, 4f); r(Color.White, x, t + 13, 21f, 4f)
                r(darken(orange, 0.35f), x, t + 19, 21f, 3f)
            }
            ObstacleType.Barrier -> {
                r(shade, l + 2, t + 4, o.w, 13f)
                r(Color.White, l, t, o.w, 11f)
                for (i in 0 until 4) r(PackRed, l + 2 + i * 12f, t, 6f, 11f) // red and white boards
                r(Color(0xFF3A3D42), l + 4, t + 11, 5f, 4f); r(Color(0xFF3A3D42), l + o.w - 9, t + 11, 5f, 4f)
            }
        }
    }

    /** Reflectors that stay visible through the night overlay. */
    private fun DrawScope.drawReflectors(o: Obstacle, night: Float) {
        for (x in listOf(o.x - o.w / 2 + 5, o.x + o.w / 2 - 5)) {
            drawCircle(Color(0xFFFFA51F).copy(alpha = 0.25f * night), 9f, Offset(x, o.y))
            r(Color(0xFFFFD27A).copy(alpha = night), x - 2.5f, o.y - 2.5f, 5f, 5f)
        }
    }

    /** Small amber warning light on a tractor's roof: a short blink about once a second. */
    private fun DrawScope.drawBeacon(cx: Float, cy: Float, timeSec: Float) {
        val amber = Color(0xFFFFA51F)
        val on = timeSec % 0.9f < 0.4f
        if (on) drawCircle(amber.copy(alpha = 0.3f), 16f, Offset(cx, cy))
        r(if (on) amber else darken(amber, 0.55f), cx - 3, cy - 3, 6f, 6f)
    }

    fun DrawScope.drawVehicle(cx: Float, cy: Float, w: Float, h: Float, body: Color, type: TrafficType, nitro: Boolean) {
        val l = cx - w / 2; val t = cy - h / 2
        when (type) {
            TrafficType.Truck -> {
                r(Color(0xFF333333), l, t, w, 30f)
                r(body, l + 2, t + 25, w - 4, h - 28)
                var ly = t + 35
                while (ly < cy + h / 2 - 10) { r(Color(0xFFBBBBBB), l + 4, ly - 1, w - 8, 2f); ly += 15 }
                r(Glass, l + 4, t + 5, w - 8, 6f)
            }
            TrafficType.Bus -> {
                r(body, l, t, w, h)
                r(Glass, l + 3, t + 4, w - 6, 9f)                                  // windscreen
                r(Glass, l + 5, t + h - 9, w - 10, 4f)
                var wy = t + 18
                while (wy < t + h - 18) { r(Glass, l + 1, wy, 4f, 9f); r(Glass, l + w - 5, wy, 4f, 9f); wy += 13 } // side windows
                r(lighten(body, 0.25f), l + 8, t + 18, w - 16, h - 32)             // roof
                r(Color(0xFFEDE6D6), l + 11, t + 28, w - 22, 12f); r(Color(0xFFEDE6D6), l + 11, t + h - 42, w - 22, 12f) // vents
            }
            TrafficType.Taxi -> { // black body, yellow roof
                r(body, l, t, w, h)
                r(Color(0xFFFFC60A), l + 2, t + 16, w - 4, h - 28)
                r(Glass, l + 3, cy - h / 4, w - 6, 8f)
                r(Glass, l + 3, cy + h / 4, w - 6, 5f)
                r(Color.White, cx - 7, cy - 1, 14f, 6f); r(Color(0xFF1C1C1C), cx - 5, cy + 1, 10f, 2f) // roof sign
            }
            TrafficType.Tractor -> {
                val tyre = Color(0xFF1B1B1B)
                r(tyre, l, t + h - 25, 9f, 24f); r(tyre, l + w - 9, t + h - 25, 9f, 24f) // big rear wheels
                r(tyre, l + 4, t + 5, 6f, 12f); r(tyre, l + w - 10, t + 5, 6f, 12f)
                r(body, l + 10, t, w - 20, h - 18)                                 // bonnet
                r(darken(body, 0.35f), cx - 1, t + 6, 2f, 14f)
                r(darken(body, 0.2f), l + 7, t + h - 26, w - 14, 22f)              // cab
                r(Color(0xFFE8D9A0), l + 9, t + h - 23, w - 18, 14f)
                r(Color(0xFF555555), l + w - 12, t + 16, 3f, 6f)                    // exhaust
            }
            TrafficType.Car, TrafficType.Weaver -> {
                r(body, l, t, w, h)
                r(Glass, l + 3, cy - h / 4, w - 6, 8f)
                r(Glass, l + 3, cy + h / 4, w - 6, 5f)
                if (type == TrafficType.Weaver) {
                    r(Color.White, cx - 4, t, 2f, h)
                    r(Color.White, cx + 2, t, 2f, h)
                }
            }
        }
        drawFlameAndLights(cx, cy, w, h, nitro)
    }

    /** The player's car in the chosen shape and colour; every shape fills the same space. */
    fun DrawScope.drawPlayerCar(cx: Float, cy: Float, vehicle: Vehicle, body: Color, nitro: Boolean) {
        val w = GC.P_W; val h = GC.P_H
        val l = cx - w / 2; val t = cy - h / 2
        val tyre = Color(0xFF1B1B1B)
        when (vehicle) {
            Vehicle.Classic -> return drawVehicle(cx, cy, w, h, body, TrafficType.Car, nitro)
            Vehicle.Pickup -> {
                r(body, l, t, w, h)
                r(Glass, l + 3, t + 13, w - 6, 7f)                                 // windscreen, cab roof, rear window
                r(lighten(body, 0.2f), l + 3, t + 20, w - 6, 7f)
                r(Color(0xFF3A2C20), l + 3, t + 30, w - 6, h - 34)                 // open bed with planks and a crate
                for (i in 1..3) r(Color(0xFF5C4733), l + 3 + i * 6, t + 30, 1.5f, h - 34)
                r(Color(0xFFC79A5B), l + 6, t + 35, 10f, 10f); r(Color(0xFF8A6636), l + 6, t + 39, 10f, 2f)
            }
            Vehicle.Convertible -> {
                r(body, l, t, w, h)
                r(lighten(body, 0.25f), l + 4, t + 5, w - 8, 2f)
                r(Glass, l + 3, t + 14, w - 6, 4f)
                r(Color(0xFF4A2F22), l + 3, t + 18, w - 6, 20f)                    // open cabin
                r(Color(0xFFD9B38C), l + 5, t + 22, 8f, 13f); r(Color(0xFFD9B38C), l + w - 13, t + 22, 8f, 13f) // seats
                r(Color(0xFF3B2A1A), l + 6, t + 24, 6f, 6f)                        // driver
                r(darken(body, 0.2f), l + 3, t + 41, w - 6, 6f)                    // folded roof
            }
            Vehicle.Muscle -> {
                r(body, l, t, w, h)
                r(tyre, cx - 6, t, 4f, h); r(tyre, cx + 2, t, 4f, h)               // stripes
                r(darken(body, 0.4f), cx - 5, t + 6, 10f, 8f); r(Color(0xFFCFCFCF), cx - 4, t + 7, 8f, 2f) // air scoop
                r(Glass, l + 3, t + 17, w - 6, 7f)
                r(Glass, l + 5, t + h - 17, w - 10, 5f)
                r(darken(body, 0.35f), l, t + h - 8, w, 4f)                        // spoiler
            }
            Vehicle.Racer -> {
                for (side in listOf(l, l + w - 8)) { r(tyre, side, t + 9, 8f, 13f); r(tyre, side, t + h - 17, 8f, 15f) }
                r(body, l, t, w, 5f)                                               // front wing
                r(body, cx - 4, t, 8f, h - 4)                                      // nose and body
                r(body, l + 6, t + 24, w - 12, 16f)
                r(Color(0xFF1C1C1C), cx - 4, t + 21, 8f, 10f); r(Color.White, cx - 3, t + 23, 6f, 6f) // cockpit, helmet
                r(darken(body, 0.35f), l, t + h - 6, w, 6f)                        // rear wing
            }
        }
        drawFlameAndLights(cx, cy, w, h, nitro)
    }

    private fun DrawScope.drawFlameAndLights(cx: Float, cy: Float, w: Float, h: Float, nitro: Boolean) {
        val l = cx - w / 2; val t = cy - h / 2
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

