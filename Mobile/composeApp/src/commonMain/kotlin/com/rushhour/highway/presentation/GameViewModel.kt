package com.rushhour.highway.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameMode
import com.rushhour.highway.domain.model.RunEnd
import com.rushhour.highway.domain.model.RunResult
import com.rushhour.highway.domain.model.SeasonSetting
import com.rushhour.highway.domain.model.TimeSetting
import com.rushhour.highway.domain.engine.DayTime
import com.rushhour.highway.domain.engine.EnvState
import com.rushhour.highway.domain.engine.Environment
import com.rushhour.highway.domain.engine.GC
import com.rushhour.highway.domain.engine.ModeConfig
import com.rushhour.highway.domain.port.GameAudio
import com.rushhour.highway.domain.engine.GameEngine
import com.rushhour.highway.domain.engine.GameEvents
import com.rushhour.highway.domain.engine.GameInput
import com.rushhour.highway.domain.port.HapticPattern
import com.rushhour.highway.domain.port.Haptics
import com.rushhour.highway.domain.engine.HealKind
import com.rushhour.highway.domain.port.NoAudio
import com.rushhour.highway.domain.port.NoHaptics
import com.rushhour.highway.domain.engine.RunSnapshot
import com.rushhour.highway.domain.engine.Season
import com.rushhour.highway.domain.model.Mission
import com.rushhour.highway.domain.model.RunProgress
import com.rushhour.highway.domain.model.SavedRun
import com.rushhour.highway.domain.engine.Side
import com.rushhour.highway.domain.engine.Zone
import com.rushhour.highway.domain.engine.ZoneConfig
import com.rushhour.highway.domain.engine.ZoneMap
import kotlin.math.ceil
import kotlin.math.floor

/** Nanoseconds in one 60fps frame (GAME_SPEC §2). */
private const val FRAME_NANOS = 16_666_667f

enum class PopupKind { Partial, Recovered, Full, ClearLane, NearMiss, NearMissTime, NearMissNitro, NewBest, Checkpoint, Fuel, TimeLost, FuelLost }

/** Floating text over the car: healing (GAME_SPEC §8), being moved to a clear lane, passing the best distance, or a near miss with the [coins] it paid. Positions in spec px; the UI picks wording and colour from [kind]. */
class Popup(val kind: PopupKind, val amount: Int, val x: Float, val y: Float, val coins: Int = 0) {
    var life = GC.POPUP_FRAMES
}

/** Good news shown under the HUD for a moment. */
sealed interface Banner {
    /** A new scene started at [meters] and paid [coins]. */
    data class Scene(val zone: Zone, val meters: Int, val coins: Int) : Banner
    data class MissionDone(val mission: Mission) : Banner
}

/** What the HUD shows. [health] and [nitro] are 0..1; [narrowAheadMeters] and [narrowAheadSide] (the lane that ends) are set while the warning shows. */
data class HudState(
    val health: Float,
    val nitro: Float,
    val distanceMeters: Float,
    val narrowAheadMeters: Float?,
    val narrowAheadSide: Side? = null,
    /** Seconds left before traffic starts (3, 2, 1), 0 for "GO!", then null. */
    val countdown: Int? = null,
    /** Collected in this run. */
    val coins: Int = 0,
    /** Near-miss combo, 0 when none is running. */
    val combo: Int = 0,
    /** Time Attack: whole seconds left. */
    val secondsLeft: Int? = null,
    /** Fuel Run: 0..1. */
    val fuel: Float? = null,
    /** Time or fuel is nearly out. */
    val runningOut: Boolean = false,
    /** Rival Race: meters ahead of the rival (negative: behind), and meters to the finish. */
    val raceLead: Float? = null,
    val metersToFinish: Float? = null,
)

/** A line across the road at [y] (spec px): the next checkpoint with the [seconds] it adds, or the finish (null). */
data class RoadMark(val y: Float, val seconds: Int?)

/**
 * One run: the engine plus presentation-only state (screen effects, popup, input, scale).
 * Lives across Pause and Game Over. Owns the per-frame update so the screen only draws.
 * Plain Kotlin (no Android ViewModel) so it works in commonMain and in tests.
 */
class GameViewModel(
    /** Automatic season/time starting points, chosen by StartRun. */
    val startSeason: Season = Season.Summer,
    val startTime: DayTime = DayTime.Morning,
    val level: Difficulty = Difficulty.Normal,
    /** Scenes in driving order. */
    private val route: List<Zone> = ZoneMap.ORDER,
    /** A saved run to continue; null starts a fresh one. */
    private val saved: RunSnapshot? = null,
    /** Coins of this run that are already in the wallet. */
    private var coinsBanked: Int = 0,
    /** Explains the controls before the traffic starts. */
    guided: Boolean = false,
    val mode: GameMode = GameMode.Classic,
) {
    constructor(run: SavedRun) : this(run.startSeason, run.startTime, run.engine.level, run.engine.route, run.engine, run.coinsBanked, mode = run.engine.modeState.mode)

    var engine: GameEngine? = null; private set
    /** Called for every coin and every near miss, which pays coins. */
    var onCoinsEarned: () -> Unit = {}
    val input = GameInput()
    /** The guided first run while it is going on, else null. */
    var guide: DrivingGuide? = if (guided) DrivingGuide() else null; private set
    /** Called when all controls have been tried. */
    var onGuideDone: () -> Unit = {}
    val controls = HeldControls(input)
    var shakeFrames = 0f; private set
    var flashAlpha = 0f; private set
    var popup: Popup? = null; private set
    /** The first one is showing; the others wait. */
    private val banners = ArrayDeque<Banner>()
    private var bannerFramesLeft = 0f
    val banner: Banner? get() = banners.firstOrNull()
    /** Bumped every frame so Compose redraws. */
    var frame by mutableLongStateOf(0L); private set

    /** Screen px per spec px. Road takes ~70% of the width on phones, leaving room for roadside scenery. */
    var scale = 1f; private set

    /** Set by [AppViewModel], which applies the Sound and Vibration settings. */
    var audio: GameAudio = NoAudio
    var haptics: Haptics = NoHaptics
    /** Called at the fatal crash, before the crash scene. */
    var onRunEnded: () -> Unit = {}
    /** Called when the crash scene is over. */
    var onGameOver: () -> Unit = {}
    /** The scene at the end of a run from 0 to 1, or null while driving. */
    var endProgress: Float? = null; private set
    /** The same, but only when the car was wrecked: it burns. */
    val crashProgress: Float? get() = endProgress.takeIf { engine?.end == RunEnd.Wrecked }
    val end: RunEnd? get() = engine?.end
    /** Called after every driven frame. */
    var onProgress: () -> Unit = {}
    /** Called every [GC.AUTOSAVE_EVERY_S] seconds of driving. */
    var onAutosave: () -> Unit = {}
    private var framesToAutosave = GC.AUTOSAVE_EVERY_S * 60
    /** Setting: no crash flash, and the protected car fades instead of blinking. */
    var reduceFlashing = false

    private var lastFrameNanos = 0L
    /** Frames until a resumed run moves again, then the ones "GO!" still shows. */
    private var resumeFramesLeft = 0f
    private var goFramesLeft = 0f

    private var seasonSetting = SeasonSetting.Automatic
    private var timeSetting = TimeSetting.Automatic
    private var env = Environment(seasonSetting, timeSetting, startSeason, startTime)

    /** Applies the Season and Time settings; Automatic advances with distance from [startSeason]/[startTime]. */
    fun setEnvironmentSettings(season: SeasonSetting, time: TimeSetting) {
        if (season == seasonSetting && time == timeSetting) return
        seasonSetting = season
        timeSetting = time
        env = Environment(season, time, startSeason, startTime)
    }

    /** Best distance before the run; 0 when there is none. */
    var bestMeters = 0L

    /** Where the best distance lies on the screen (spec px), or null when it is out of sight. */
    val bestLineY: Float?
        get() {
            val e = engine ?: return null
            if (bestMeters <= 0) return null
            val y = e.player.y - (bestMeters - e.distance) / GC.DIST_MULT
            return y.takeIf { it > -GC.BEST_LINE_H && it < e.worldH + GC.BEST_LINE_H }
        }

    /** The next checkpoint or the finish line, or null when none is in sight. */
    val roadMark: RoadMark?
        get() {
            val e = engine ?: return null
            val clock = e.clock
            val mark = when {
                clock != null -> RoadMark(e.yAt(clock.nextAt), clock.nextBonus.toInt())
                e.rival != null -> RoadMark(e.yAt(ModeConfig.RACE_M), null)
                else -> return null
            }
            return mark.takeIf { it.y > -GC.BEST_LINE_H && it.y < e.worldH + GC.BEST_LINE_H }
        }

    /** What the run achieved, once it has started. */
    val result: RunResult
        get() = RunResult(mode, engine?.distance ?: 0f, engine?.stats?.elapsedSeconds ?: 0f, engine?.end ?: RunEnd.Wrecked)

    /** Current season and time of day. Follows the distance shown in the HUD, so changes land on its 5 and 10 km marks. */
    val environment: EnvState
        get() = env.at(engine?.distance ?: 0f)

    /** HUD values, or null before the engine exists. */
    val hud: HudState?
        get() = engine?.let {
            HudState(
                it.player.health / GC.MAX_HEALTH, it.player.nitro / GC.MAX_NITRO, it.distance, it.narrowAheadMeters, it.narrowAheadSide, countdown(it), it.stats.coins, it.combo,
                secondsLeft = it.clock?.let { c -> ceil(c.secondsLeft).toInt() },
                fuel = it.tank?.let { t -> t.level / ModeConfig.FUEL_FULL },
                runningOut = it.clock?.let { c -> c.secondsLeft <= ModeConfig.TIME_LOW_S } ?: it.tank?.let { t -> t.level <= ModeConfig.FUEL_LOW } ?: false,
                raceLead = it.raceLead,
                metersToFinish = if (it.rival != null) (ModeConfig.RACE_M - it.roadPosition).coerceAtLeast(0f) else null,
            )
        }

    private fun countdown(e: GameEngine): Int? {
        if (resumeFramesLeft > 0) return ceil(resumeFramesLeft / 60).toInt()
        if (goFramesLeft > 0) return 0
        if (guide?.practising == true) return null
        val left = e.trafficStartsAt - e.stats.elapsedSeconds
        return if (left > -GC.COUNTDOWN_GO_S) ceil(left).toInt().coerceAtLeast(0) else null
    }

    /** Creates the engine once the screen size is known and follows its changes. [controlsPx] is the height the controls cover. */
    fun ensureEngine(widthPx: Int, heightPx: Int, controlsPx: Int = 0) {
        if (widthPx == 0 || heightPx == 0) return
        scale = minOf(widthPx * GC.ROAD_SCREEN_SHARE / GC.ROAD_W, heightPx / GC.MIN_VIEW_H)
        val w = widthPx / scale
        val h = heightPx / scale
        val e = engine ?: saved?.let { GameEngine.restore(it) } ?: GameEngine(w, h, level = level, route = route, mode = mode)
        e.resize(w, h, controlsPx / scale)
        engine = e
    }

    /** Coins earned since the last call, to put in the wallet. */
    fun takeNewCoins(): Int {
        val earned = engine?.stats?.coins ?: saved?.stats?.coins ?: 0
        return (earned - coinsBanked).also { coinsBanked = earned }
    }

    /** What missions count, so far in this run. */
    val progress: RunProgress
        get() = engine?.let { RunProgress(it.distance.toInt(), it.stats.coins, it.stats.nearMisses, it.combo, it.stats.healthPacks) }
            ?: saved?.let { RunProgress(it.distance.toInt(), it.stats.coins, it.stats.nearMisses, it.combo, it.stats.healthPacks) }
            ?: RunProgress()

    /** The run as it is now, or null when there is nothing to continue. */
    fun save(): SavedRun? = engine?.takeUnless { it.isGameOver }?.let { SavedRun(startSeason, startTime, it.snapshot(), coinsBanked) }

    fun releaseInput() {
        input.accelerate = false
        controls.releaseAll()
    }

    /** Call when driving (re)starts, so the first frame after a pause doesn't jump. */
    fun resume() {
        lastFrameNanos = 0L
    }

    /** 3-2-1 before a resumed run moves again. At the start of a run its own countdown is still going. */
    fun countDownToResume() {
        val started = engine?.let { it.stats.elapsedSeconds >= it.trafficStartsAt }
            ?: saved?.let { it.stats.elapsedSeconds >= GC.TRAFFIC_START_DELAY_S } ?: return
        if (started) resumeFramesLeft = GC.RESUME_COUNTDOWN_S * 60
    }

    /** True while the resume countdown holds the run. */
    private fun waiting(frames: Float): Boolean {
        if (goFramesLeft > 0) goFramesLeft -= frames
        if (resumeFramesLeft <= 0) return false
        resumeFramesLeft -= frames
        if (resumeFramesLeft <= 0) goFramesLeft = GC.COUNTDOWN_GO_S * 60
        return true
    }

    /** Advances one display frame. [nowNanos] is the frame clock (e.g. withFrameNanos). */
    fun onFrame(nowNanos: Long) {
        val engine = engine
        if (lastFrameNanos != 0L && engine != null && !engine.isGameOver) {
            val dt = ((nowNanos - lastFrameNanos) / FRAME_NANOS).coerceAtMost(GC.MAX_DT)
            if (waiting(dt)) {
                fadeCrashEffects(dt)
                lastFrameNanos = nowNanos
                frame++
                return
            }
            // Road Fighter style: the car always drives forward unless braking.
            input.accelerate = !input.brake
            updateGuide(engine, dt)
            val before = engine.distance
            engine.step(input, dt, events)
            if (bestMeters > 0 && before < bestMeters && engine.distance >= bestMeters) announceBest(engine)
            fadeCrashEffects(dt)
            popup?.let { it.life -= dt; if (it.life <= 0) popup = null }
            updateBanner(dt)
            onProgress()
            framesToAutosave -= dt
            if (framesToAutosave <= 0) { framesToAutosave = GC.AUTOSAVE_EVERY_S * 60; onAutosave() }
            if (!engine.isGameOver) audio.setEngine(engine.player.speed, engine.player.usingNitro)
        }
        if (lastFrameNanos != 0L) updateEndScene((nowNanos - lastFrameNanos) / FRAME_NANOS)
        lastFrameNanos = nowNanos
        frame++
    }

    private fun updateGuide(e: GameEngine, dt: Float) {
        val g = guide ?: return
        if (g.practising) {
            g.practise(input, dt / 60)
            // The countdown begins when the last control has been tried.
            e.trafficStartsAt = e.stats.elapsedSeconds + GC.TRAFFIC_START_DELAY_S
            if (!g.practising) onGuideDone()
        } else if (e.stats.elapsedSeconds >= e.trafficStartsAt) {
            g.finish()
            guide = null
        }
    }

    private fun fadeCrashEffects(frames: Float) {
        shakeFrames = maxOf(0f, shakeFrames - frames)
        flashAlpha = maxOf(0f, flashAlpha - GC.FLASH_DECAY * frames)
    }

    fun show(banner: Banner) {
        if (banners.isEmpty()) bannerFramesLeft = GC.BANNER_S * 60
        banners += banner
    }

    private fun updateBanner(dt: Float) {
        if (banners.isEmpty()) return
        bannerFramesLeft -= dt
        if (bannerFramesLeft > 0) return
        banners.removeFirst()
        bannerFramesLeft = GC.BANNER_S * 60
    }

    private fun announceBest(e: GameEngine) {
        if (e.isGameOver) return
        popup = Popup(PopupKind.NewBest, 0, e.player.x, e.player.y)
        audio.heal()
        haptics.play(HapticPattern.Heal)
    }

    private fun updateEndScene(frames: Float) {
        val progress = endProgress ?: return
        if (progress >= 1f) return
        fadeCrashEffects(frames)
        endProgress = minOf(1f, progress + frames / (GC.CRASH_SCENE_S * 60))
        if (endProgress == 1f) onGameOver()
    }

    /** A tap during the end scene. Ignored at first, when the thumbs are still steering. */
    fun skipEndScene() {
        val progress = endProgress ?: return
        if (progress >= 1f || progress * GC.CRASH_SCENE_S < GC.CRASH_SCENE_SKIP_AFTER_S) return
        endProgress = 1f
        onGameOver()
    }

    private val events = object : GameEvents {
        override fun onCrash() {
            audio.crash()
            haptics.play(HapticPattern.Crash)
            shakeFrames = GC.SHAKE_FRAMES
            if (!reduceFlashing) flashAlpha = GC.FLASH_ALPHA
            val p = engine?.player ?: return
            when (mode) {
                GameMode.TimeAttack -> popup = Popup(PopupKind.TimeLost, ModeConfig.CRASH_S.toInt(), p.x, p.y)
                GameMode.FuelRun -> popup = Popup(PopupKind.FuelLost, ModeConfig.CRASH_FUEL.toInt(), p.x, p.y)
                GameMode.Classic, GameMode.RivalRace -> Unit
            }
        }

        override fun onHeal(amount: Int, kind: HealKind) {
            val p = engine?.player ?: return
            val popupKind = when (kind) {
                HealKind.Partial -> PopupKind.Partial
                HealKind.Recovered -> PopupKind.Recovered
                HealKind.Full -> PopupKind.Full
            }
            popup = Popup(popupKind, amount, p.x, p.y)
            if (kind != HealKind.Full) { audio.heal(); haptics.play(HapticPattern.Heal) }
        }

        override fun onCoin() {
            audio.coin()
            onCoinsEarned()
        }

        override fun onSceneReached(zone: Zone) {
            val e = engine ?: return
            show(Banner.Scene(zone, (floor(e.roadPosition / ZoneConfig.ZONE_M) * ZoneConfig.ZONE_M).toInt(), GC.SCENE_COINS * level.coinMult))
            audio.coin()
            onCoinsEarned()
        }

        override fun onReposition() {
            val p = engine?.player ?: return
            popup = Popup(PopupKind.ClearLane, 0, p.x, p.y)
        }

        override fun onNearMiss(bonus: Float) {
            val e = engine ?: return
            val kind = when (mode) {
                GameMode.TimeAttack -> PopupKind.NearMissTime
                GameMode.RivalRace -> PopupKind.NearMissNitro
                GameMode.Classic, GameMode.FuelRun -> PopupKind.NearMiss
            }
            popup = Popup(kind, bonus.toInt(), e.player.x, e.player.y, e.combo * level.coinMult)
            audio.nearMiss(e.combo)
            haptics.play(HapticPattern.NearMiss)
            onCoinsEarned()
        }

        override fun onCheckpoint(seconds: Int) {
            val p = engine?.player ?: return
            popup = Popup(PopupKind.Checkpoint, seconds, p.x, p.y)
            audio.heal()
            haptics.play(HapticPattern.Heal)
        }

        override fun onFuel() {
            val p = engine?.player ?: return
            popup = Popup(PopupKind.Fuel, ModeConfig.CAN_FUEL.toInt(), p.x, p.y)
            audio.heal()
            haptics.play(HapticPattern.Heal)
        }

        override fun onFuelLow() = audio.alert()

        override fun onNarrowAhead() {
            audio.alert()
            haptics.play(HapticPattern.NearMiss)
        }

        override fun onGameOver() {
            if (end == RunEnd.Won) {
                haptics.play(HapticPattern.Heal)
                audio.heal()
            } else {
                haptics.play(HapticPattern.GameOver)
                audio.gameOver()
            }
            endProgress = 0f
            popup = null
            onRunEnded()
        }
    }
}
