package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameMode
import com.rushhour.highway.domain.model.RunEnd
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.random.Random

/**
 * Pure simulation, ported from web src/game/GameEngine.ts (+ Car, Track, scoring, combat,
 * nearMiss, trafficCollision). Works in spec px; [worldW]/[worldH] is the visible area in spec px.
 * See GAME_SPEC §7 for the per-frame order.
 */
class GameEngine(
    worldW: Float,
    worldH: Float,
    private val rng: Random = Random.Default,
    val level: Difficulty = Difficulty.Normal,
    /** Scenes in driving order. Visual only. */
    val route: List<Zone> = ZoneMap.ORDER,
    val mode: GameMode = GameMode.Classic,
) {

    var worldW = worldW; private set
    var worldH = worldH; private set

    val player = Player(worldW / 2, worldH * GC.START_Y_RATIO).apply { maxSpeed = level.maxSpeed }
    val traffic = mutableListOf<TrafficCar>()
    val packs = mutableListOf<HealthPack>()
    val obstacles = mutableListOf<Obstacle>()
    val coins = mutableListOf<Coin>()
    val scenery = mutableListOf<SceneryItem>()
    val stats = RunStats()
    /** Near misses in quick succession, up to [GC.COMBO_MAX]; 0 when none is running. A crash ends it. */
    var combo = 0; private set
    private var comboLeft = 0f
    /** How far the player moved sideways in this frame. */
    private var sideStep = 0f

    var roadOffset = 0f; private set
    var distance = 0f; private set
    var difficulty = 1f; private set
    /** Why the run is over, or null while it goes on. */
    var end: RunEnd? = null; private set
    val isGameOver get() = end != null
    /** Each only in its own mode, else null. */
    var clock: TimeAttackClock? = if (mode == GameMode.TimeAttack) TimeAttackClock() else null; private set
    var tank: FuelTank? = if (mode == GameMode.FuelRun) FuelTank() else null; private set
    var rival: Rival? = if (mode == GameMode.RivalRace) Rival(worldW / 2 + GC.LANE_W, GC.LANES - 1) else null; private set
    /** How many meters the player is ahead of the rival (negative: behind). */
    val raceLead: Float? get() = rival?.let { roadPosition - it.position }
    /** Run time (s) at which traffic, obstacles and coins start; the guided first run puts it off. */
    var trafficStartsAt = GC.TRAFFIC_START_DELAY_S
    /** Long-term challenge, 0 at the start and ever closer to 1. */
    private val ramp get() = roadPosition / (roadPosition + GC.RAMP_HALF_M)
    /** Extra kindness of the easy level wears off along the road; harder levels stay as they are. */
    private fun fading(mult: Float) = if (mult < 1f) mult + (1 - mult) * min(1f, roadPosition / GC.KINDNESS_FADES_M) else mult
    private val trafficMult get() = fading(level.trafficMult)
    private val damageMult get() = fading(level.damageMult)
    /** Top speed without nitro at this point of the run. */
    private val topSpeed get() = level.maxSpeed * (1 + GC.RAMP_TOP_SPEED * ramp)
    private var lastMilestone = 0
    /** Road actually driven. Near-miss bonus counts for the score but must not make the road itself jump. */
    val roadPosition get() = distance - stats.nearMissBonus
    /** Current scene. */
    val zone get() = ZoneMap.zoneAt(roadPosition, route)
    /** 0 = three lanes, 1 = two lanes, at the player's position. */
    val narrow get() = ZoneMap.narrowAt(roadPosition)
    /** Road position at screen row [y]: rows above the player are further along the road. */
    fun distanceAtY(y: Float) = roadPosition + (player.y - y) * GC.DIST_MULT
    /** Screen row of road position [d]. */
    fun yAt(d: Float) = player.y - (d - roadPosition) / GC.DIST_MULT
    /** Narrowing at screen row [y]: the outer lane tapers off along the road, like a real lane drop. */
    fun narrowAtY(y: Float) = ZoneMap.narrowAt(distanceAtY(y))
    /** Which lane is closed at screen row [y], or null on the three-lane road. */
    fun narrowSideAtY(y: Float) = ZoneMap.narrowingAt(distanceAtY(y))?.side
    fun roadLeftAt(y: Float) = laneOrigin + if (narrowSideAtY(y) == Side.Left) GC.LANE_W * narrowAtY(y) else 0f
    fun roadRightAt(y: Float) = laneOrigin + GC.ROAD_W - if (narrowSideAtY(y) == Side.Right) GC.LANE_W * narrowAtY(y) else 0f
    /** Meters until the road narrows, while the alert should show, and the lane that will end. */
    val narrowAheadMeters get() = ZoneMap.narrowAheadMeters(roadPosition)
    val narrowAheadSide get() = ZoneMap.narrowingAhead(roadPosition)?.side

    /** Lanes traffic may use at [d]. A lane counts as closed from the alert until the road reopens. */
    private fun openLanes(d: Float): IntRange = when (ZoneMap.closingSideAt(d)) {
        Side.Left -> 1 until GC.LANES
        Side.Right -> 0 until GC.LANES - 1
        null -> 0 until GC.LANES
    }
    private fun openLanesAtY(y: Float) = openLanes(distanceAtY(y))
    /** Number of usable lanes at the player's position. */
    val activeLanes get() = openLanes(roadPosition).count()

    /** Left edge of the full three-lane road. Lanes never move; only the outer ones close. */
    private val laneOrigin get() = (worldW - GC.ROAD_W) / 2
    val roadLeft get() = roadLeftAt(player.y)
    val roadRight get() = roadRightAt(player.y)
    val roadW get() = roadRight - roadLeft
    /** Road position from which the next obstacle may appear. */
    private var nextObstacleAt = 0f
    /** Road position from which the next row of coins may appear. */
    private var nextCoinsAt = 0f
    private var narrowWarned = false
    /** Run times (s) of recent crashes, for the reposition rule. */
    private val recentCrashes = ArrayDeque<Float>()
    private var repositionDue = false
    /** Other vehicles spawned since the last truck or bus; starts high enough to allow one straight away. */
    private var spawnsSinceTruck = GC.TRUCK_MIN_VEHICLES_BETWEEN

    fun laneCenter(lane: Int) = laneOrigin + lane * GC.LANE_W + GC.LANE_W / 2

    private fun laneOf(x: Float) = ((x - laneOrigin) / GC.LANE_W).toInt().coerceIn(0, GC.LANES - 1)

    /**
     * Keeps everything in place relative to the road when the screen size changes.
     * The player stays above the lowest [roomBelow] of the screen, where the controls are.
     */
    fun resize(w: Float, h: Float, roomBelow: Float = 0f) {
        val dx = (w - worldW) / 2
        player.x += dx
        player.y = min(h * GC.START_Y_RATIO, h - roomBelow - player.h / 2)
        traffic.forEach { it.x += dx; it.targetX += dx }
        packs.forEach { it.x += dx }
        obstacles.forEach { it.x += dx }
        coins.forEach { it.x += dx }
        scenery.forEach { it.x += dx }
        tank?.cans?.forEach { it.x += dx }
        rival?.let { it.x += dx }
        worldW = w; worldH = h
    }

    fun step(input: GameInput, rawDt: Float, events: GameEvents) {
        if (isGameOver) return
        val dt = rawDt.coerceIn(0f, GC.MAX_DT)

        difficulty = 1 + distance / GC.DIFF_DIVISOR
        updateNitro(input.nitro, dt)
        // Mobile: holding NOS also accelerates, so it works from low speed (web needs GAS until speed > 2).
        updateSpeed(input.accelerate || input.nitro || player.usingNitro, input.brake, dt)
        updateSteering(input.left, input.right, dt)

        stats.maxSpeed = max(stats.maxSpeed, player.speed)
        stats.elapsedSeconds += dt / 60f
        if (player.invuln > 0) player.invuln -= dt
        if (combo > 0) { comboLeft -= dt / 60f; if (comboLeft <= 0) combo = 0 }

        roadOffset += player.speed * dt
        roadOffset %= GC.DASH_PERIOD // keep the remainder so markings scroll exactly with the road
        val scene = floor(roadPosition / ZoneConfig.ZONE_M)
        distance += player.speed * GC.DIST_MULT * dt
        if (floor(roadPosition / ZoneConfig.ZONE_M) > scene) {
            stats.coins += GC.SCENE_COINS * level.coinMult
            events.onSceneReached(zone)
        }

        val milestone = floor(distance / GC.PACK_INTERVAL_M).toInt()
        if (milestone > lastMilestone) {
            lastMilestone = milestone
            packs += HealthPack(laneCenter(openLanesAtY(GC.PACK_SPAWN_Y).random(rng)), GC.PACK_SPAWN_Y)
        }

        val z = ZoneMap.zoneAt(distanceAtY(GC.S_SPAWN_Y), route) // zone where new scenery appears
        val dense = if (z == Zone.Jungle) GC.JUNGLE_DENSITY else 1f
        val cap = if (z == Zone.Jungle) GC.MAX_SCENERY * GC.JUNGLE_CAP_MULT else GC.MAX_SCENERY
        if (z != Zone.Bridge && scenery.size < cap && rng.nextFloat() < GC.SCENERY_CHANCE * dense * dt) spawnScenery(z)

        val tCap = min(GC.MAX_TRAFFIC_CAP + (GC.RAMP_TRAFFIC_CAP * ramp).toInt(), GC.BASE_TRAFFIC_CAP + floor(difficulty).toInt())
        val trafficStarted = stats.elapsedSeconds >= trafficStartsAt
        if (trafficStarted && traffic.size < tCap && rng.nextFloat() < GC.TRAFFIC_CHANCE * trafficMult * difficulty * dt) spawnTraffic()

        if (trafficStarted && roadPosition >= nextObstacleAt) spawnObstacle()
        if (trafficStarted && roadPosition >= nextCoinsAt) spawnCoins()

        if (narrowAheadMeters != null) {
            if (!narrowWarned) { narrowWarned = true; events.onNarrowAhead() }
        } else narrowWarned = false

        updateScenery(dt)
        updatePacks(dt, events)
        updateCoins(dt, events)
        updateObstacles(dt, events)
        if (isGameOver) return
        updateTraffic(dt, events)
        if (!isGameOver) updateMode(dt, trafficStarted, events)
    }

    // --- Modes ---

    private fun updateMode(dt: Float, started: Boolean, events: GameEvents) {
        if (started) clock?.let { c ->
            c.step(dt / 60f, roadPosition)?.let { events.onCheckpoint(it.toInt()) }
            if (c.isOver) finish(RunEnd.TimeUp, events)
        }
        if (started) tank?.let { updateFuel(it, dt, events) }
        rival?.let { r ->
            updateRival(r, dt)
            if (roadPosition >= ModeConfig.RACE_M) {
                stats.coins += ModeConfig.WIN_COINS * level.coinMult
                finish(RunEnd.Won, events)
            } else if (r.position >= ModeConfig.RACE_M) finish(RunEnd.Lost, events)
        }
    }

    private fun updateFuel(tank: FuelTank, dt: Float, events: GameEvents) {
        if (roadPosition >= tank.nextCanAt) {
            // Not on top of coins, and in a lane that stays open.
            val free = openLanesAtY(GC.COIN_SPAWN_Y).filter { lane -> coins.none { it.y < GC.PACK_SIZE && laneOf(it.x) == lane } }
            tank.cans += FuelCan(laneCenter((free.ifEmpty { openLanesAtY(GC.COIN_SPAWN_Y).toList() }).random(rng)), GC.COIN_SPAWN_Y)
            val spacing = ModeConfig.CAN_EVERY_MIN_M + rng.nextFloat() * (ModeConfig.CAN_EVERY_MAX_M - ModeConfig.CAN_EVERY_MIN_M)
            tank.nextCanAt = roadPosition + spacing * (1 + ModeConfig.CAN_RAMP * ramp)
        }
        tank.cans.forEach { it.y += player.speed * dt; it.rotation += GC.PACK_ROT_SPEED * dt }
        tank.cans.removeAll { it.y > worldH + GC.COIN_OFF_BOTTOM }
        if (tank.cans.removeAll { overlapsPadded(player, it, ModeConfig.CAN_PADDING) }) {
            tank.refill()
            events.onFuel()
        }
        if (tank.burn(dt / 60f, player.usingNitro)) events.onFuelLow()
        if (tank.isEmpty) finish(RunEnd.OutOfFuel, events)
    }

    /** The rival looks for the free lane, waits behind what it can't pass and is held up now and then when out of sight. */
    private fun updateRival(r: Rival, dt: Float) {
        r.y = yAt(r.position)
        val lead = r.position - roadPosition
        val catchUp = when { lead > ModeConfig.RIVAL_CLOSE_M -> 1 - ModeConfig.RIVAL_CATCH_UP; lead < -ModeConfig.RIVAL_CLOSE_M -> 1 + ModeConfig.RIVAL_CATCH_UP; else -> 1f }
        val free = topSpeed * ModeConfig.RIVAL_SPEED * catchUp
        var wanted = free
        val open = openLanesAtY(r.y - r.h)
        r.lane = r.lane.coerceIn(open)
        val inSight = r.y > GC.T_OFF_TOP && r.y < worldH + GC.T_OFF_BOTTOM
        if (inSight) {
            val room = rivalRoom(r, r.lane)
            if (room < ModeConfig.RIVAL_LOOKAHEAD && r.x == laneCenter(r.lane)) {
                listOf(r.lane - 1, r.lane + 1).filter { it in open && rivalMayEnter(r, it) }.maxByOrNull { rivalRoom(r, it) }
                    ?.takeIf { rivalRoom(r, it) > room }?.let { r.lane = it }
            }
            val ahead = aheadOfRival(r)
            if (ahead != null && r.y - ahead.y - (r.h + ahead.h) / 2 < GC.FOLLOW_GAP) wanted = min(free, speedOf(ahead))
        } else if (r.heldFor > 0) {
            r.heldFor -= dt / 60f
            wanted = free * ModeConfig.RIVAL_HELD_SPEED
        } else {
            r.freeFor -= dt / 60f
            if (r.freeFor <= 0) {
                r.heldFor = ModeConfig.RIVAL_HELD_S
                r.freeFor = ModeConfig.RIVAL_FREE_MIN_S + rng.nextFloat() * (ModeConfig.RIVAL_FREE_MAX_S - ModeConfig.RIVAL_FREE_MIN_S)
            }
        }
        r.speed = if (r.speed < wanted) min(wanted, r.speed + GC.ACC * dt) else max(wanted, r.speed - GC.ACC * GC.BRAKE_MULT * dt)
        val dx = laneCenter(r.lane) - r.x
        if (abs(dx) <= GC.SIDE_SPEED * dt) r.x += dx else r.x += sign(dx) * GC.SIDE_SPEED * dt
        r.position += r.speed * GC.DIST_MULT * dt
        r.y = yAt(r.position)
        if (inSight) {
            aheadOfRival(r)?.let { stopBehind(r, it) }
            bump(r)
        }
    }

    private fun speedOf(b: Box2) = if (b is TrafficCar) b.speed else player.speed

    private fun besideRival() = traffic + player

    /** The nearest vehicle the rival would run into. */
    private fun aheadOfRival(r: Rival) =
        besideRival().filter { it.y < r.y && abs(it.x - r.x) < (it.w + r.w) / 2 }.maxByOrNull { it.y }

    /** Free road ahead of the rival in [lane] (spec px). */
    private fun rivalRoom(r: Rival, lane: Int): Float {
        val x = laneCenter(lane)
        val ahead = besideRival().filter { it.y < r.y && abs(it.x - x) < (it.w + r.w) / 2 }.maxByOrNull { it.y } ?: return Float.MAX_VALUE
        return r.y - ahead.y - (r.h + ahead.h) / 2
    }

    private fun rivalMayEnter(r: Rival, lane: Int): Boolean {
        val divider = dividerX(min(r.lane, lane))
        val reach = r.speed * GC.LANE_W / GC.SIDE_SPEED + r.h
        return besideRival().none { abs(it.x - laneCenter(lane)) < (it.w + r.w) / 2 && abs(it.y - r.y) < (it.h + r.h) / 2 + GC.MIN_CAR_GAP } &&
            obstacles.none { abs(it.x - divider) < 1f && it.y > r.y - reach && it.y < r.y + r.h }
    }

    /** Traffic is never driven through; the player is handled by [bump]. */
    private fun stopBehind(r: Rival, ahead: Box2) {
        if (ahead === player || !overlaps(r, ahead)) return
        r.y = ahead.y + (ahead.h + r.h) / 2
        r.position = distanceAtY(r.y)
        r.speed = min(r.speed, speedOf(ahead))
    }

    /** The two cars touch: the one behind loses some speed, or both are pushed apart sideways. */
    private fun bump(r: Rival) {
        if (!overlaps(player, r)) return
        val deepX = (player.w + r.w) / 2 - abs(player.x - r.x)
        val deepY = (player.h + r.h) / 2 - abs(player.y - r.y)
        if (deepY < deepX) {
            if (r.y < player.y) {
                player.speed = max(0f, min(player.speed, r.speed - ModeConfig.BUMP_SLOWER))
                r.position += deepY * GC.DIST_MULT
            } else {
                r.speed = max(0f, min(r.speed, player.speed - ModeConfig.BUMP_SLOWER))
                r.position -= deepY * GC.DIST_MULT
            }
            r.y = yAt(r.position)
        } else {
            val away = if (r.x < player.x) -1 else 1
            r.x = (r.x + away * deepX).coerceIn(roadLeftAt(r.y) + r.w / 2, roadRightAt(r.y) - r.w / 2)
            val left = (player.w + r.w) / 2 - abs(player.x - r.x)
            if (left > 0) player.x -= away * left
        }
    }

    // --- Player (web Car.ts) ---

    private fun updateNitro(pressed: Boolean, dt: Float) = with(player) {
        if (pressed && nitro > 0 && speed > GC.NITRO_MIN_SPEED && !nitroLock) {
            usingNitro = true
            maxSpeed = topSpeed * GC.NITRO_MAX_MULT
            nitro -= GC.NITRO_DRAIN * dt
            if (nitro <= 0) { nitro = 0f; nitroLock = true }
        } else {
            usingNitro = false
            maxSpeed = topSpeed
            if (nitro < GC.MAX_NITRO) nitro = min(GC.MAX_NITRO, nitro + GC.NITRO_RECHARGE * dt)
            if (nitro >= GC.NITRO_LOCK) nitroLock = false
        }
    }

    private fun updateSpeed(accelerating: Boolean, braking: Boolean, dt: Float) = with(player) {
        when {
            accelerating || usingNitro -> if (speed < maxSpeed) speed += GC.ACC * (if (usingNitro) GC.NITRO_ACC_MULT else 1f) * dt
            braking -> if (speed > 0) speed = max(0f, speed - GC.ACC * GC.BRAKE_MULT * dt)
            speed > GC.COAST_MIN -> speed -= GC.DECEL * dt
        }
        if (speed > maxSpeed) speed -= GC.OVER_MAX_CLAMP * dt
    }

    private fun updateSteering(left: Boolean, right: Boolean, dt: Float) = with(player) {
        val from = x
        if (left) x -= GC.SIDE_SPEED * dt
        if (right) x += GC.SIDE_SPEED * dt
        x = x.coerceIn(roadLeft + w / 2, roadRight - w / 2)
        sideStep = x - from
    }

    private fun endRunIfDead(events: GameEvents) {
        if (player.health > 0) return
        player.health = 0f
        finish(RunEnd.Wrecked, events)
    }

    private fun finish(why: RunEnd, events: GameEvents) {
        end = why
        events.onGameOver()
    }

    // --- Spawning (web Track.ts, scenerySpawn.ts) ---

    private fun spawnTraffic() {
        val y = GC.T_SPAWN_Y
        val type = pickType(y)
        val open = openLanesAtY(y)
        val edge = if (type == TrafficType.Tractor) Side.entries.random(rng) else null
        val lane = when (edge) { Side.Left -> open.first; Side.Right -> open.last; null -> open.random(rng) }
        if (traffic.any { abs(it.y - y) < if (it.lane == lane) GC.SPAWN_GAP_SAME_LANE else GC.SPAWN_GAP_OTHER_LANE }) return
        if (rival?.let { it.lane == lane && abs(it.y - y) < GC.SPAWN_GAP_SAME_LANE } == true) return
        val model = if (type == TrafficType.Car) CarModel.entries.random(rng) else null
        val speed = trafficSpeed(model?.minSpeed ?: type.minSpeed, model?.maxSpeed ?: type.maxSpeed)
        val timer = if (type == TrafficType.Weaver) GC.WEAVER_INIT_MIN + rng.nextFloat() * GC.WEAVER_INIT_RANGE else 0f
        val car = TrafficCar(laneCenter(lane), y, lane, type, type.w, type.h, speed, model?.color ?: type.color, timer)
        car.edgeSide = edge
        car.x = laneX(car)
        car.targetX = car.x
        traffic += car
        if (type.heavy) spawnsSinceTruck = 0 else spawnsSinceTruck++
    }

    /** Weighted random type. When a truck, bus or second tractor isn't allowed, another vehicle takes its place. */
    private fun pickType(y: Float): TrafficType {
        val tractorAround = traffic.any { it.type == TrafficType.Tractor }
        val types = TrafficType.entries.filter {
            (!it.heavy || heavyAllowed(y)) && !(it == TrafficType.Tractor && tractorAround)
        }
        fun weight(t: TrafficType) = if (t == TrafficType.Weaver) t.weight * (1 + GC.RAMP_WEAVERS * ramp) else t.weight
        var roll = rng.nextFloat() * types.sumOf { weight(it).toDouble() }.toFloat()
        return types.firstOrNull { roll -= weight(it); roll < 0f } ?: types.last()
    }

    /** Trucks and buses come one at a time: other vehicles in between, and none close by in any lane. */
    private fun heavyAllowed(y: Float) = spawnsSinceTruck >= GC.TRUCK_MIN_VEHICLES_BETWEEN &&
        traffic.none { it.type.heavy && abs(it.y - y) < GC.TRUCK_SPACING }

    /** Where [t] drives within its lane: the middle, or along the road edge for tractors. */
    private fun laneX(t: TrafficCar): Float {
        val offset = (GC.LANE_W - t.w) / 2 - GC.TRACTOR_EDGE_GAP
        return laneCenter(t.lane) + when (t.edgeSide) { Side.Left -> -offset; Side.Right -> offset; null -> 0f }
    }

    /**
     * Random speed for a new vehicle within its range. All ranges are scaled by the same factor, so the
     * order (trucks, blue, green, yellow, purple) holds at any distance and difficulty.
     */
    private fun trafficSpeed(min: Float, max: Float): Float {
        val maxGrowth = topSpeed * GC.TRAFFIC_MAX_SPEED_RATIO / TrafficType.Weaver.maxSpeed
        val growth = min(1 + (difficulty - 1) * GC.TRAFFIC_GROWTH, maxGrowth)
        val pace = (player.speed / topSpeed).coerceIn(GC.TRAFFIC_MIN_PACE, 1f)
        return (min + rng.nextFloat() * (max - min)) * growth * pace
    }

    /** Puts an obstacle on a divider between two open lanes. */
    private fun spawnObstacle() {
        val y = GC.OBSTACLE_SPAWN_Y
        val open = openLanesAtY(y)
        // Someone changing lanes could run into it; try again next frame.
        if (traffic.any { it.x != it.targetX }) return
        obstacles += Obstacle(dividerX((open.first until open.last).random(rng)), y, ObstacleType.entries.random(rng))
        nextObstacleAt = roadPosition + GC.OBSTACLE_EVERY_MIN_M + rng.nextFloat() * (GC.OBSTACLE_EVERY_MAX_M - GC.OBSTACLE_EVERY_MIN_M)
    }

    /** A group of coins in a lane that is open along the whole group. */
    private fun spawnCoins() {
        val rows = List(pickShare(GC.COIN_GROUPS)) { GC.COIN_SPAWN_Y - it * GC.COIN_GAP }
        val open = (0 until GC.LANES).filter { lane -> rows.all { lane in openLanesAtY(it) } }
        val x = laneCenter(open.random(rng))
        rows.forEach { coins += Coin(x, it) }
        nextCoinsAt = roadPosition + GC.COINS_EVERY_MIN_M + rng.nextFloat() * (GC.COINS_EVERY_MAX_M - GC.COINS_EVERY_MIN_M)
    }

    /** The line between [lane] and the next one to the right. */
    private fun dividerX(lane: Int) = laneCenter(lane) + GC.LANE_W / 2

    private fun pickScenery(zone: Zone): SceneryType? = SCENERY_MIX[zone]?.let(::pickShare)

    /** Picks one option at random; the shares add up to 1. */
    private fun <T> pickShare(options: List<Pair<T, Float>>): T {
        val roll = rng.nextFloat()
        var upTo = 0f
        return (options.firstOrNull { upTo += it.second; roll < upTo } ?: options.last()).first
    }

    private fun randomSize(min: Float, extra: Float) = if (extra > 0f) min + rng.nextFloat() * extra else min

    private fun spawnScenery(zone: Zone) {
        repeat(GC.S_RETRIES) {
            val type = pickScenery(zone) ?: return
            val w = randomSize(type.minW, type.extraW)
            val h = if (type == SceneryType.Tree || type == SceneryType.CherryTree) w else randomSize(type.minH, type.extraH)
            val left = rng.nextBoolean()
            val overhang = if (type == SceneryType.Person) 0f else w * GC.S_OVERHANG
            val gap = if (type == SceneryType.Person) GC.PERSON_CURB_GAP else GC.S_SIDE_PADDING_MOBILE
            val minX: Float
            val maxX: Float
            if (left) {
                minX = w / 2 - overhang + GC.S_EDGE_MARGIN_MOBILE
                // Clear of the road along the item's whole height, also where a lane closes or reopens.
                maxX = minOf(roadLeftAt(GC.S_SPAWN_Y - h), roadLeftAt(GC.S_SPAWN_Y + h)) - GC.CURB - gap - w / 2
            } else {
                minX = maxOf(roadRightAt(GC.S_SPAWN_Y - h), roadRightAt(GC.S_SPAWN_Y + h)) + GC.CURB + gap + w / 2
                maxX = worldW - w / 2 + overhang - GC.S_EDGE_MARGIN_MOBILE
            }
            if (maxX < minX) return@repeat
            // People walk on the verge right next to the curb.
            val x = if (type == SceneryType.Person) (if (left) maxX else minX) else minX + rng.nextFloat() * (maxX - minX)
            val y = GC.S_SPAWN_Y
            val clash = scenery.any {
                abs(it.x - x) < (it.w + w) / 2 + GC.S_MIN_SPACING_X && abs(it.y - y) < (it.h + h) / 2 + GC.S_MIN_SPACING_Y
            }
            if (clash) return@repeat
            val color = when (type) {
                SceneryType.Building -> GC.BUILDING_COLORS[rng.nextInt(GC.BUILDING_COLORS.size)]
                SceneryType.House, SceneryType.Cottage -> GC.HOUSE_COLORS[rng.nextInt(GC.HOUSE_COLORS.size)]
                SceneryType.Person, SceneryType.Umbrella -> GC.SHIRT_COLORS[rng.nextInt(GC.SHIRT_COLORS.size)]
                else -> 0L
            }
            scenery += SceneryItem(x, y, type, w, h, color, GC.ROOF_COLORS[rng.nextInt(GC.ROOF_COLORS.size)]).apply {
                if (type == SceneryType.Person) {
                    walkSpeed = (GC.PERSON_WALK_MIN + rng.nextFloat() * GC.PERSON_WALK_RANGE) * (if (rng.nextBoolean()) 1 else -1)
                    anim = rng.nextFloat() * 20
                }
            }
            return
        }
    }

    // --- Updates (web GameEngine.ts) ---

    private fun updateScenery(dt: Float) {
        val it = scenery.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s.y += (player.speed + s.walkSpeed) * dt
            if (s.type == SceneryType.Person) {
                s.anim += dt
                // Walk along the curb, also where a lane closes and the road edge slants.
                val fromEdge = GC.CURB + GC.PERSON_CURB_GAP + s.w / 2
                s.x = if (s.x < worldW / 2) roadLeftAt(s.y) - fromEdge else roadRightAt(s.y) + fromEdge
            }
            if (s.y > worldH + GC.S_OFF_BOTTOM) it.remove()
        }
    }

    private fun updateObstacles(dt: Float, events: GameEvents) {
        obstacles.forEach { it.y += player.speed * dt }
        obstacles.removeAll { it.y > worldH + GC.OBSTACLE_OFF_BOTTOM }
        val hit = obstacles.firstOrNull { overlaps(player, it) } ?: return
        obstacles -= hit // knocked away
        if (player.invuln > 0) return
        player.health -= hit.type.damage * damageMult
        player.speed *= GC.OBSTACLE_SPEED_KEPT
        crash(events)
    }

    /** What every crash has in common, once its damage and slowdown are applied. */
    private fun crash(events: GameEvents) {
        player.invuln = GC.INVULN_FRAMES
        combo = 0
        stats.crashes++
        clock?.lose(ModeConfig.CRASH_S)
        val low = tank?.lose(ModeConfig.CRASH_FUEL) ?: false
        events.onCrash()
        if (low) events.onFuelLow()
        recordCrash()
        endRunIfDead(events)
    }

    private fun updateCoins(dt: Float, events: GameEvents) {
        val it = coins.iterator()
        while (it.hasNext()) {
            val c = it.next()
            c.y += player.speed * dt
            if (c.y > worldH + GC.COIN_OFF_BOTTOM) { it.remove(); continue }
            if (overlapsPadded(player, c, GC.COIN_PADDING)) {
                it.remove()
                stats.coins += level.coinMult
                events.onCoin()
            }
        }
    }

    private fun updatePacks(dt: Float, events: GameEvents) {
        val it = packs.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.y += player.speed * GC.PACK_SCROLL * dt
            p.rotation += GC.PACK_ROT_SPEED * dt
            p.x = p.x.coerceIn(roadLeftAt(p.y) + p.w / 2, roadRightAt(p.y) - p.w / 2)
            if (p.y > worldH + GC.PACK_OFF_BOTTOM) { it.remove(); continue }
            if (overlapsPadded(player, p, GC.PACK_PADDING)) {
                val before = player.health
                player.health = min(GC.MAX_HEALTH, player.health + GC.PACK_HEAL)
                val healed = (player.health - before).toInt()
                stats.healthPacks++
                events.onHeal(
                    healed,
                    when {
                        healed == 0 -> HealKind.Full
                        player.health >= GC.MAX_HEALTH -> HealKind.Recovered
                        else -> HealKind.Partial
                    },
                )
                it.remove()
            }
        }
    }

    /** Drivers keep [GC.FOLLOW_GAP] to the vehicle ahead in their lane and speed up again when it's clear. */
    private fun keepDistance(dt: Float) {
        for (t in traffic) {
            val ahead = traffic.filter { it !== t && it.lane == t.lane && it.y < t.y }.maxByOrNull { it.y }
            val gap = ahead?.let { t.y - it.y - (t.h + it.h) / 2 }
            if (gap != null && gap < GC.FOLLOW_GAP) {
                val closeness = 1 - max(0f, gap) / GC.FOLLOW_GAP
                t.speed = min(t.speed, max(0f, ahead.speed - GC.FOLLOW_EASE * closeness))
            } else {
                t.speed = min(t.cruiseSpeed, t.speed + GC.TRAFFIC_ACC * dt)
            }
            val r = rival ?: continue
            if (r.y < t.y && t.y - r.y < (t.h + r.h) / 2 + GC.FOLLOW_GAP && abs(r.x - t.x) < (t.w + r.w) / 2) t.speed = min(t.speed, r.speed)
        }
    }

    private fun updateTraffic(dt: Float, events: GameEvents) {
        val it = traffic.iterator()
        while (it.hasNext()) {
            val t = it.next()
            // Outer lane closing: merge into the next one.
            val lanesHere = openLanesAtY(t.y - t.h)
            t.lane = t.lane.coerceIn(lanesHere)
            // Tractors go back to the edge once a closed lane has reopened.
            val edgeLane = when (t.edgeSide) { Side.Left -> lanesHere.first; Side.Right -> lanesHere.last; null -> t.lane }
            if (edgeLane != t.lane && laneClearFor(t, edgeLane)) t.lane = edgeLane
            t.targetX = laneX(t)
            t.y += (player.speed - t.speed) * dt

            if (t.type == TrafficType.Weaver) {
                t.laneTimer -= dt
                if (t.laneTimer <= 0) {
                    val choices = listOf(-1, 1).filter { t.lane + it in lanesHere && laneFree(t, t.lane + it) }
                    if (choices.isNotEmpty()) {
                        t.lane += choices[rng.nextInt(choices.size)]
                        t.targetX = laneCenter(t.lane)
                    }
                    t.laneTimer = GC.WEAVER_TIMER_MIN + rng.nextFloat() * GC.WEAVER_TIMER_RANGE
                }
            }
            if (!t.type.slow && t.x == t.targetX) overtakeSlow(t, lanesHere)
            if (t.x != t.targetX) {
                val dx = t.targetX - t.x
                if (abs(dx) < GC.T_LANE_SNAP) t.x = t.targetX else t.x += sign(dx) * GC.T_LANE_CHANGE_SPEED * dt
            }

            if (t.y > worldH + GC.T_OFF_BOTTOM || t.y < GC.T_OFF_TOP) { it.remove(); continue }

            if (isNearMiss(t, dt)) {
                stats.nearMisses++
                combo = min(combo + 1, GC.COMBO_MAX)
                comboLeft = GC.COMBO_S
                stats.coins += combo * level.coinMult
                events.onNearMiss(rewardNearMiss())
            }

            if (overlaps(player, t)) {
                if (player.invuln <= 0 && !t.ghost) {
                    val damage = max(GC.MIN_DAMAGE, floor(abs(player.speed - t.speed) * GC.DAMAGE_SPEED_FACTOR)) * damageMult
                    player.health -= damage
                    // Never faster than before, e.g. when a slow player touches a quick weaver.
                    player.speed = max(GC.POST_CRASH_MIN_SPEED, min(player.speed, t.speed - GC.CRASH_SPEED_REDUCTION))
                    crash(events)
                }
                t.ghost = true
                t.nmAwarded = true // driving through it is no near miss
            } else t.ghost = false
        }
        separateTraffic()
        keepDistance(dt)
        if (repositionDue && !isGameOver) reposition(events)
        repositionDue = false
    }

    /** Meters, except where these would be worth nothing: seconds in Time Attack, nitro in a race. */
    private fun rewardNearMiss(): Float = when (mode) {
        GameMode.TimeAttack -> ModeConfig.NEAR_MISS_S.also { clock?.add(it) }
        GameMode.RivalRace -> ModeConfig.NEAR_MISS_NITRO.also { player.nitro = min(GC.MAX_NITRO, player.nitro + it) }
        GameMode.Classic, GameMode.FuelRun -> GC.NM_BONUS.also { stats.nearMissBonus += it; distance += it }
    }

    private fun recordCrash() {
        val now = stats.elapsedSeconds
        recentCrashes.addLast(now)
        while (recentCrashes.first() < now - GC.CRASH_STREAK_WINDOW_S) recentCrashes.removeFirst()
        if (recentCrashes.size >= GC.CRASH_STREAK_COUNT) repositionDue = true
    }

    /** Moves the car to the clearest lane (nearest first), clears space around it and protects it briefly. */
    private fun reposition(events: GameEvents) {
        val lanes = openLanes(roadPosition)
        val current = laneOf(player.x)
        fun busy(lane: Int) = traffic.count {
            it.lane == lane && it.y > player.y - GC.REPOSITION_LOOKAHEAD && it.y < player.y + player.h
        }
        val lane = lanes.minWith(compareBy({ busy(it) }, { abs(it - current) }))
        player.x = laneCenter(lane)
        traffic.removeAll { overlapsPadded(player, it, GC.REPOSITION_CLEAR_PAD) }
        player.invuln = GC.REPOSITION_INVULN_FRAMES
        recentCrashes.clear()
        events.onReposition()
    }

    /** Lighter vehicles pull into a free neighbouring lane (left first) to pass a slower truck, bus or tractor ahead. */
    private fun overtakeSlow(t: TrafficCar, lanes: IntRange) {
        val blocked = traffic.any {
            it !== t && it.type.slow && it.lane == t.lane && it.y < t.y && it.speed < t.cruiseSpeed &&
                t.y - it.y < (t.h + it.h) / 2 + GC.OVERTAKE_LOOKAHEAD
        }
        if (!blocked) return
        t.lane = intArrayOf(t.lane - 1, t.lane + 1).firstOrNull { it in lanes && laneClearFor(t, it) } ?: return
        t.targetX = laneX(t)
    }

    private fun alongside(t: TrafficCar, o: Box2) = abs(o.y - t.y) < (o.h + t.h) / 2 + GC.OVERTAKE_CLEARANCE

    /** True when no traffic is beside [t] in the neighbouring [lane] and no obstacle stands in the way there. */
    private fun laneFree(t: TrafficCar, lane: Int): Boolean {
        val divider = dividerX(min(t.lane, lane))
        // Road covered while crossing, plus some room.
        val reach = t.cruiseSpeed * GC.LANE_W / GC.T_LANE_CHANGE_SPEED + t.h
        return traffic.none { it !== t && it.lane == lane && alongside(t, it) } &&
            rival?.let { it.lane == lane && alongside(t, it) } != true &&
            obstacles.none { abs(it.x - divider) < 1f && it.y > t.y - reach && it.y < t.y + t.h }
    }

    /** True when [lane] has room beside [t]: no traffic or obstacle there, and the player isn't alongside. */
    private fun laneClearFor(t: TrafficCar, lane: Int) =
        laneFree(t, lane) && !(laneOf(player.x) == lane && alongside(t, player))

    /** True in the frame the player completes a close cut around [t]; at most once per vehicle. */
    private fun isNearMiss(t: TrafficCar, dt: Float): Boolean {
        if (t.nmAwarded) return false
        val apart = abs(player.x - t.x)
        val inPath = apart < (player.w + t.w) / 2
        val inLine = apart < (player.w + t.w) / 4 // really heading for it, not just grazing its side
        val ahead = player.y - t.y - (player.h + t.h) / 2 // free road between the two; negative beside or past it
        val behind = t.y - player.y - (player.h + t.h) / 2
        val steering = sideStep != 0f
        t.nmTimeLeft -= dt / 60f

        if (ahead >= 0) {
            t.nmPassed = false
            if (inLine && ahead <= GC.NM_APPROACH) t.nmAimedAt = true
            // Swerving out late: remember it until the pass.
            if (t.nmAimedAt && t.nmWasInPath && !inPath && steering && ahead <= GC.NM_CUT_GAP) t.nmTimeLeft = GC.NM_CUT_S
        }
        t.nmWasInPath = inPath
        if (behind < 0) return false
        val cut = if (t.nmPassed) inLine && steering && behind <= GC.NM_CUT_GAP else !inPath
        val awarded = cut && t.nmTimeLeft > 0
        if (!t.nmPassed) { t.nmPassed = true; t.nmTimeLeft = GC.NM_CUT_S } // cutting in still counts from here
        t.nmAwarded = awarded
        return awarded
    }

    private fun separateTraffic() {
        for (i in traffic.indices) for (j in i + 1 until traffic.size) {
            val a = traffic[i]; val b = traffic[j]
            if (!overlaps(a, b)) continue
            val ahead = if (a.y <= b.y) a else b
            val behind = if (a.y <= b.y) b else a
            val minSep = (ahead.h + behind.h) / 2 + GC.MIN_CAR_GAP
            if (behind.y - ahead.y < minSep) behind.y = ahead.y + minSep
            if (behind.speed > ahead.speed) behind.speed = ahead.speed
        }
    }

    // --- Saving ---

    fun snapshot() = RunSnapshot(
        worldW, worldH, level, distance, roadOffset, lastMilestone, nextObstacleAt, nextCoinsAt, spawnsSinceTruck, narrowWarned, combo, comboLeft,
        recentCrashes.toList(), player.state(), stats.state(),
        traffic.map { it.state() }, obstacles.map { it.state() }, packs.map { it.state() }, coins.map { it.state() }, scenery.map { it.state() }, route,
        ModeState(
            mode, clock?.secondsLeft ?: 0f, clock?.checkpoints ?: 0, tank?.level ?: 0f, tank?.nextCanAt ?: 0f,
            tank?.cans?.map { CoinState(it.x, it.y) }.orEmpty(), rival?.state(),
        ),
    )

    companion object {
        /** Continues a saved run; call [resize] afterwards if the screen has another size now. */
        fun restore(s: RunSnapshot, rng: Random = Random.Default) = GameEngine(s.worldW, s.worldH, rng, s.level, s.route, s.modeState.mode).apply {
            distance = s.distance
            roadOffset = s.roadOffset
            lastMilestone = s.lastMilestone
            nextObstacleAt = s.nextObstacleAt
            nextCoinsAt = s.nextCoinsAt
            spawnsSinceTruck = s.spawnsSinceTruck
            narrowWarned = s.narrowWarned
            combo = s.combo
            comboLeft = s.comboLeft
            recentCrashes += s.recentCrashes
            player.apply(s.player)
            stats.apply(s.stats)
            traffic += s.traffic.map { it.toEntity() }
            obstacles += s.obstacles.map { it.toEntity() }
            packs += s.packs.map { it.toEntity() }
            coins += s.coins.map { it.toEntity() }
            scenery += s.scenery.map { it.toEntity() }
            val m = s.modeState
            if (clock != null) clock = TimeAttackClock(m.timeLeft, m.checkpoints)
            if (tank != null) tank = FuelTank(m.fuel, m.nextCanAt).apply { cans += m.cans.map { FuelCan(it.x, it.y) } }
            if (rival != null && m.rival != null) rival = m.rival.toEntity().also { it.y = yAt(it.position) }
        }
    }

    // Test hooks
    internal fun addTraffic(car: TrafficCar) { traffic += car }
    internal fun setDistance(d: Float) { distance = d }
}
