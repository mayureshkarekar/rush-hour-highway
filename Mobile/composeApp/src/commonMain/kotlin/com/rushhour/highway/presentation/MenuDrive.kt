package com.rushhour.highway.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import com.rushhour.highway.domain.engine.DayTime
import com.rushhour.highway.domain.engine.EnvState
import com.rushhour.highway.domain.engine.Environment
import com.rushhour.highway.domain.engine.GC
import com.rushhour.highway.domain.engine.GameEngine
import com.rushhour.highway.domain.engine.GameEvents
import com.rushhour.highway.domain.engine.GameInput
import com.rushhour.highway.domain.engine.MenuConfig
import com.rushhour.highway.domain.engine.Season
import com.rushhour.highway.domain.engine.TrafficType
import com.rushhour.highway.domain.engine.Zone
import com.rushhour.highway.domain.engine.ZoneMap
import com.rushhour.highway.domain.model.SeasonSetting
import com.rushhour.highway.domain.model.TimeSetting
import kotlin.math.abs
import kotlin.random.Random

/** The road behind the main menu: the game driving itself, without coins, obstacles, crashes or a result. */
class MenuDrive(
    private val route: List<Zone> = ZoneMap.ORDER,
    season: SeasonSetting = SeasonSetting.Automatic,
    time: TimeSetting = TimeSetting.Automatic,
    private val rng: Random = Random.Default,
) {
    private val seasons = Environment(season, time, Season.Summer, DayTime.Morning)
    /** Season and time of day: the ones from Settings, or changing with the distance. */
    val environment: EnvState get() = seasons.at(engine?.distance ?: 0f)
    var engine: GameEngine? = null; private set
    var scale = 1f; private set
    /** Bumped every frame so Compose redraws. */
    var frame by mutableLongStateOf(0L); private set

    private val input = GameInput()
    private val silent = object : GameEvents {}
    private var lastFrameNanos = 0L
    /** The lane the car keeps to or is moving to. */
    private var target = 1

    fun resize(widthPx: Int, heightPx: Int) {
        if (widthPx == 0 || heightPx == 0) return
        scale = worldScale(widthPx, heightPx)
        val w = widthPx / scale
        val h = heightPx / scale
        engine?.let { it.resize(w, h); return }
        engine = GameEngine(w, h, rng, route = route).also { e -> repeat(MenuConfig.WARM_UP_S * 60) { step(e, 1f) } }
    }

    fun onFrame(nowNanos: Long) {
        val e = engine ?: return
        val dt = if (lastFrameNanos == 0L) 0f else ((nowNanos - lastFrameNanos) / FRAME_NANOS).coerceIn(0f, GC.MAX_DT)
        lastFrameNanos = nowNanos
        step(e, dt)
        frame++
    }

    private fun step(e: GameEngine, dt: Float) {
        steer(e)
        // Should another car get too close after all, the two pass through each other.
        e.player.invuln = 2f
        e.player.health = GC.MAX_HEALTH
        e.step(input, dt, silent)
        e.player.invuln = 0f // no blinking
        e.coins.clear(); e.obstacles.clear(); e.packs.clear()
        e.traffic.removeAll { it.type == TrafficType.Weaver && it.y < 0f } // too wild for a calm drive
    }

    /** Keeps to its lane until something is ahead, then moves to the freest neighbouring lane or brakes. */
    private fun steer(e: GameEngine) {
        val p = e.player
        val here = (0 until GC.LANES).minBy { abs(e.laneCenter(it) - p.x) }
        if (framesToCrash(e, target) <= MenuConfig.DODGE_FRAMES) {
            target = listOf(here, here - 1, here + 1).filter { it in 0 until GC.LANES }.maxBy { framesToCrash(e, it) }
        }
        val dx = e.laneCenter(target) - p.x
        input.left = dx < -GC.SIDE_SPEED
        input.right = dx > GC.SIDE_SPEED
        val careful = minOf(framesToCrash(e, here), framesToCrash(e, target)) < MenuConfig.BRAKE_FRAMES
        // Follows at the speed of the one ahead; stopping would make others run into it.
        val wanted = if (careful) followSpeed(e) else MenuConfig.SPEED
        input.brake = careful && p.speed > wanted
        input.accelerate = p.speed < wanted
    }

    /** Slightly slower than the nearest vehicle ahead, so the gap opens. */
    private fun followSpeed(e: GameEngine): Float {
        val p = e.player
        val ahead = e.traffic.filter { it.y < p.y - (it.h + p.h) / 2 + 10 && abs(it.x - p.x) < GC.LANE_W * 0.75f }.maxByOrNull { it.y + it.h / 2 }
        return ahead?.let { minOf(it.speed * 0.8f, MenuConfig.CRAWL) } ?: MenuConfig.CRAWL
    }

    /** Frames until the car would touch something in [lane]; 0 when that lane is blocked or closing. */
    private fun framesToCrash(e: GameEngine, lane: Int): Float {
        val p = e.player
        val x = e.laneCenter(lane)
        for (ahead in 0..600 step 100) {
            val y = p.y - ahead
            if (x - p.w / 2 < e.roadLeftAt(y) || x + p.w / 2 > e.roadRightAt(y)) return ahead / maxOf(1f, p.speed)
        }
        return e.traffic.filter { minOf(abs(it.x - x), abs(it.targetX - x)) < (it.w + p.w) / 2 + 10 }.minOfOrNull {
            val gap = p.y - it.y - (it.h + p.h) / 2
            when {
                gap < -(it.h + p.h) - 20 -> Float.MAX_VALUE // already passed
                gap <= MenuConfig.MIN_GAP -> 0f
                else -> (gap - MenuConfig.MIN_GAP) / maxOf(0.5f, p.speed - it.speed)
            }
        } ?: Float.MAX_VALUE
    }
}
