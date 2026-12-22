package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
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
) {

    var worldW = worldW; private set
    var worldH = worldH; private set

    val player = Player(worldW / 2, worldH * GC.START_Y_RATIO).apply { maxSpeed = level.maxSpeed }
    val traffic = mutableListOf<TrafficCar>()
    val packs = mutableListOf<HealthPack>()
    val scenery = mutableListOf<SceneryItem>()
    val stats = RunStats()

    var roadOffset = 0f; private set
    var distance = 0f; private set
    var difficulty = 1f; private set
    var isGameOver = false; private set
    private var lastMilestone = 0
    /** Current zone (City, Village, Jungle, Bridge, Hills). */
    val zone get() = ZoneMap.zoneAt(distance)
    /** 0 = three lanes, 1 = two lanes (Jungle and Bridge), at the player's position. */
    val narrow get() = ZoneMap.narrowAt(distance)
    /** Road distance at screen row [y]: rows above the player are further along the road. */
    fun distanceAtY(y: Float) = distance + (player.y - y) * GC.DIST_MULT
    /** Narrowing at screen row [y]: the right lane tapers off along the road, like a real lane drop. */
    fun narrowAtY(y: Float) = ZoneMap.narrowAt(distanceAtY(y))
    fun roadRightAt(y: Float) = roadLeft + GC.ROAD_W - GC.LANE_W * narrowAtY(y)
    private fun laneClosingAt(y: Float) = narrowAtY(y) > 0f || ZoneMap.narrowAheadMeters(distanceAtY(y)) != null
    /** Meters until the road narrows, while the alert should show. */
    val narrowAheadMeters get() = ZoneMap.narrowAheadMeters(distance)
    /** Lanes traffic may use right now. During the alert and the ramp, the right lane is closing. */
    val activeLanes get() = if (narrow > 0f || narrowAheadMeters != null) 2 else GC.LANES

    val roadW get() = GC.ROAD_W - GC.LANE_W * narrow
    /** The left edge stays put; only the right lane closes. */
    val roadLeft get() = (worldW - GC.ROAD_W) / 2
    val roadRight get() = roadLeft + roadW
    private var narrowWarned = false
    /** Run times (s) of recent crashes, for the reposition rule. */
    private val recentCrashes = ArrayDeque<Float>()
    private var repositionDue = false
    /** Cars and weavers spawned since the last truck; starts high enough to allow one straight away. */
    private var spawnsSinceTruck = GC.TRUCK_MIN_VEHICLES_BETWEEN

    fun laneCenter(lane: Int) = roadLeft + lane * GC.LANE_W + GC.LANE_W / 2

    /** Keeps the player in place relative to the road when the screen size changes. */
    fun resize(w: Float, h: Float) {
        if (w == worldW && h == worldH) return
        val dx = (w - worldW) / 2
        player.x += dx
        player.y = h * GC.START_Y_RATIO
        traffic.forEach { it.x += dx; it.targetX += dx }
        packs.forEach { it.x += dx }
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

        roadOffset += player.speed * dt
        if (roadOffset >= GC.DASH_PERIOD) roadOffset = 0f
        distance += player.speed * GC.DIST_MULT * dt

        val milestone = floor(distance / GC.PACK_INTERVAL_M).toInt()
        if (milestone > lastMilestone) {
            lastMilestone = milestone
            packs += HealthPack(laneCenter(rng.nextInt(activeLanes)), GC.PACK_SPAWN_Y)
        }

        val z = ZoneMap.zoneAt(distanceAtY(GC.S_SPAWN_Y)) // zone where new scenery appears
        val dense = if (z == Zone.Jungle) 3f else 1f
        val cap = if (z == Zone.Jungle) GC.MAX_SCENERY * 2 else GC.MAX_SCENERY
        if (z != Zone.Bridge && scenery.size < cap && rng.nextFloat() < GC.SCENERY_CHANCE * dense * dt) spawnScenery(z)

        val tCap = min(GC.MAX_TRAFFIC_CAP, GC.BASE_TRAFFIC_CAP + floor(difficulty).toInt())
        val trafficStarted = stats.elapsedSeconds >= GC.TRAFFIC_START_DELAY_S
        if (trafficStarted && traffic.size < tCap && rng.nextFloat() < GC.TRAFFIC_CHANCE * level.trafficMult * difficulty * dt) spawnTraffic()

        if (narrowAheadMeters != null) {
            if (!narrowWarned) { narrowWarned = true; events.onNarrowAhead() }
        } else narrowWarned = false

        updateScenery(dt)
        updatePacks(dt, events)
        updateTraffic(dt, events)
    }

    // --- Player (web Car.ts) ---

    private fun updateNitro(pressed: Boolean, dt: Float) = with(player) {
        if (pressed && nitro > 0 && speed > GC.NITRO_MIN_SPEED && !nitroLock) {
            usingNitro = true
            maxSpeed = level.maxSpeed * GC.NITRO_MAX_MULT
            nitro -= GC.NITRO_DRAIN * dt
            if (nitro <= 0) { nitro = 0f; nitroLock = true }
        } else {
            usingNitro = false
            maxSpeed = level.maxSpeed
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
        if (left) x -= GC.SIDE_SPEED * dt
        if (right) x += GC.SIDE_SPEED * dt
        x = x.coerceIn(roadLeft + w / 2, roadRight - w / 2)
    }

    // --- Spawning (web Track.ts, scenerySpawn.ts) ---

    private fun spawnTraffic() {
        val lane = rng.nextInt(activeLanes)
        val y = GC.T_SPAWN_Y
        if (traffic.any { it.lane == lane && abs(it.y - y) < GC.T_OVERLAP }) return
        // When a truck isn't allowed yet, roll only among cars and weavers so the spawn isn't wasted.
        val roll = if (truckAllowed(y)) rng.nextFloat() else GC.TRUCK_CHANCE + rng.nextFloat() * (1 - GC.TRUCK_CHANCE)
        val car = when {
            roll < GC.TRUCK_CHANCE -> TrafficCar(
                laneCenter(lane), y, lane, TrafficType.Truck, GC.TRUCK_W, GC.TRUCK_H, GC.TRUCK_SPEED, GC.TRUCK_COLOR, 0f,
            )
            roll > GC.WEAVER_CHANCE -> TrafficCar(
                laneCenter(lane), y, lane, TrafficType.Weaver, GC.P_W, GC.P_H,
                trafficSpeed(GC.WEAVER_SPEED_MIN, GC.WEAVER_SPEED_RANGE, GC.WEAVER_DIFF_SCALE),
                GC.WEAVER_COLOR,
                GC.WEAVER_INIT_MIN + rng.nextFloat() * GC.WEAVER_INIT_RANGE,
            )
            else -> TrafficCar(
                laneCenter(lane), y, lane, TrafficType.Car, GC.P_W, GC.P_H,
                trafficSpeed(GC.CAR_SPEED_MIN, GC.CAR_SPEED_RANGE, GC.CAR_DIFF_SCALE),
                GC.TRAFFIC_COLORS[rng.nextInt(GC.TRAFFIC_COLORS.size)],
                0f,
            )
        }
        traffic += car
        if (car.type == TrafficType.Truck) spawnsSinceTruck = 0 else spawnsSinceTruck++
    }

    /** Trucks come one at a time: other vehicles in between, and no truck close by in any lane. */
    private fun truckAllowed(y: Float) = spawnsSinceTruck >= GC.TRUCK_MIN_VEHICLES_BETWEEN &&
        traffic.none { it.type == TrafficType.Truck && abs(it.y - y) < GC.TRUCK_SPACING }

    /**
     * Random speed for a new car or weaver. Grows with distance, but stays below the player's speed
     * (see [GC.TRAFFIC_MAX_SPEED_RATIO]) and never drops under truck speed.
     */
    private fun trafficSpeed(base: Float, range: Float, diffScale: Float): Float {
        // Limit the growth, not the result, so speeds still vary late in a run.
        val maxGrowth = level.maxSpeed * GC.TRAFFIC_MAX_SPEED_RATIO / (base + range)
        val growth = min(1 + (difficulty - 1) * diffScale, maxGrowth)
        val speed = (base + rng.nextFloat() * range) * growth
        // After a crash the player is slow for a moment, so match that too.
        return max(GC.TRUCK_SPEED, min(speed, player.speed * GC.TRAFFIC_MAX_SPEED_RATIO))
    }

    /**
     * Roadside scenery. Weights: round tree 28%, pine 20%, bush 18%, house 12%, cottage 10%, person 12%.
     * Big items may hang up to ~35% off the screen edge so they fit beside the road on phones.
     */
    private fun pickScenery(zone: Zone): SceneryType {
        val roll = rng.nextFloat()
        return when (zone) {
            Zone.City -> when {
                roll < 0.55f -> SceneryType.Building
                roll < 0.70f -> SceneryType.Bush
                else -> SceneryType.Person
            }
            Zone.Village -> when {
                roll < 0.28f -> SceneryType.Tree
                roll < 0.40f -> SceneryType.Pine
                roll < 0.52f -> SceneryType.Bush
                roll < 0.68f -> SceneryType.House
                roll < 0.84f -> SceneryType.Cottage
                else -> SceneryType.Person
            }
            Zone.Jungle -> when {
                roll < 0.35f -> SceneryType.Tree
                roll < 0.60f -> SceneryType.Palm
                roll < 0.80f -> SceneryType.Bush
                else -> SceneryType.Pine
            }
            Zone.Hills -> when {
                roll < 0.40f -> SceneryType.Rock
                roll < 0.75f -> SceneryType.Pine
                else -> SceneryType.Bush
            }
            Zone.Bridge -> SceneryType.Bush
        }
    }

    private fun spawnScenery(zone: Zone = Zone.Village) {
        repeat(GC.S_RETRIES) {
            val type = pickScenery(zone)
            val (w, h) = when (type) {
                SceneryType.Tree -> (40 + rng.nextFloat() * 16).let { it to it }
                SceneryType.Pine -> (26 + rng.nextFloat() * 8) to (44 + rng.nextFloat() * 12)
                SceneryType.Bush -> (25 + rng.nextFloat() * 15) to (20 + rng.nextFloat() * 10)
                SceneryType.House -> (56 + rng.nextFloat() * 14) to (46 + rng.nextFloat() * 12)
                SceneryType.Cottage -> (46 + rng.nextFloat() * 10) to (40 + rng.nextFloat() * 8)
                SceneryType.Person -> 10f to 18f
                SceneryType.Building -> (60 + rng.nextFloat() * 20) to (90 + rng.nextFloat() * 60)
                SceneryType.Palm -> (40 + rng.nextFloat() * 14) to (48 + rng.nextFloat() * 12)
                SceneryType.Rock -> (22 + rng.nextFloat() * 22) to (16 + rng.nextFloat() * 14)
            }
            val left = rng.nextBoolean()
            val overhang = if (type == SceneryType.Person) 0f else w * 0.35f
            val gap = if (type == SceneryType.Person) 6f else GC.S_SIDE_PADDING_MOBILE
            val minX: Float
            val maxX: Float
            if (left) {
                minX = w / 2 - overhang + GC.S_EDGE_MARGIN_MOBILE
                maxX = roadLeft - GC.CURB - gap - w / 2
            } else {
                minX = roadRightAt(GC.S_SPAWN_Y) + GC.CURB + gap + w / 2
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
                SceneryType.Person -> GC.SHIRT_COLORS[rng.nextInt(GC.SHIRT_COLORS.size)]
                else -> 0L
            }
            scenery += SceneryItem(x, y, type, w, h, color, GC.ROOF_COLORS[rng.nextInt(GC.ROOF_COLORS.size)]).apply {
                if (type == SceneryType.Person) {
                    walkSpeed = (0.4f + rng.nextFloat() * 0.5f) * (if (rng.nextBoolean()) 1 else -1)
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
            if (s.type == SceneryType.Person) s.anim += dt
            if (s.y > worldH + GC.S_OFF_BOTTOM) it.remove()
        }
    }

    private fun updatePacks(dt: Float, events: GameEvents) {
        val it = packs.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.y += player.speed * GC.PACK_SCROLL * dt
            p.rotation += GC.PACK_ROT_SPEED * dt
            p.x = p.x.coerceIn(roadLeft + p.w / 2, roadRightAt(p.y) - p.w / 2)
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

    private fun updateTraffic(dt: Float, events: GameEvents) {
        val it = traffic.iterator()
        while (it.hasNext()) {
            val t = it.next()
            // Right lane closing: merge left. Lanes also follow the road as it narrows.
            val lanesHere = if (laneClosingAt(t.y - t.h)) 2 else GC.LANES
            if (t.lane >= lanesHere) t.lane = lanesHere - 1
            t.targetX = laneCenter(t.lane)
            t.y += (player.speed - t.speed) * dt

            if (t.type == TrafficType.Weaver) {
                t.laneTimer -= dt
                if (t.laneTimer <= 0) {
                    val choices = buildList { if (t.lane > 0) add(-1); if (t.lane < (if (laneClosingAt(t.y - t.h)) 1 else GC.LANES - 1)) add(1) }
                    if (choices.isNotEmpty()) {
                        t.lane += choices[rng.nextInt(choices.size)]
                        t.targetX = laneCenter(t.lane)
                    }
                    t.laneTimer = GC.WEAVER_TIMER_MIN + rng.nextFloat() * GC.WEAVER_TIMER_RANGE
                }
            }
            if (t.type != TrafficType.Truck && t.x == t.targetX) overtakeTruck(t, lanesHere)
            if (t.x != t.targetX) {
                val dx = t.targetX - t.x
                if (abs(dx) < GC.T_LANE_SNAP) t.x = t.targetX else t.x += sign(dx) * GC.T_LANE_CHANGE_SPEED * dt
            }

            if (t.y > worldH + GC.T_OFF_BOTTOM || t.y < GC.T_OFF_TOP) { it.remove(); continue }

            if (processNearMiss(t)) {
                stats.nearMisses++
                stats.nearMissBonus += GC.NM_BONUS
                distance += GC.NM_BONUS
                events.onNearMiss(GC.NM_BONUS)
            }

            if (overlaps(player, t)) {
                if (player.invuln <= 0) {
                    val damage = max(GC.MIN_DAMAGE, floor(abs(player.speed - t.speed) * GC.DAMAGE_SPEED_FACTOR)) * level.damageMult
                    player.health -= damage
                    player.invuln = GC.INVULN_FRAMES
                    player.speed = max(GC.POST_CRASH_MIN_SPEED, t.speed - GC.CRASH_SPEED_REDUCTION)
                    stats.crashes++
                    events.onCrash()
                    recordCrash()
                    if (player.health <= 0) {
                        player.health = 0f
                        isGameOver = true
                        events.onGameOver()
                    }
                }
                t.y -= GC.T_PUSHBACK * dt
            }
        }
        separateTraffic()
        if (repositionDue && !isGameOver) reposition(events)
        repositionDue = false
    }

    private fun recordCrash() {
        val now = stats.elapsedSeconds
        recentCrashes.addLast(now)
        while (recentCrashes.first() < now - GC.CRASH_STREAK_WINDOW_S) recentCrashes.removeFirst()
        if (recentCrashes.size >= GC.CRASH_STREAK_COUNT) repositionDue = true
    }

    /** Moves the car to the clearest lane (nearest first), clears space around it and protects it briefly. */
    private fun reposition(events: GameEvents) {
        val current = ((player.x - roadLeft) / GC.LANE_W).toInt().coerceIn(0, activeLanes - 1)
        fun busy(lane: Int) = traffic.count {
            it.lane == lane && it.y > player.y - GC.REPOSITION_LOOKAHEAD && it.y < player.y + player.h
        }
        val lane = (0 until activeLanes).minWith(compareBy({ busy(it) }, { abs(it - current) }))
        player.x = laneCenter(lane)
        traffic.removeAll { overlapsPadded(player, it, GC.REPOSITION_CLEAR_PAD) }
        player.invuln = GC.REPOSITION_INVULN_FRAMES
        recentCrashes.clear()
        events.onReposition()
    }

    /** Cars and weavers pull into a free neighbouring lane (left first) to pass a slower truck ahead. */
    private fun overtakeTruck(t: TrafficCar, lanes: Int) {
        traffic.firstOrNull {
            it !== t && it.type == TrafficType.Truck && it.lane == t.lane && it.y < t.y && it.speed < t.speed &&
                t.y - it.y < (t.h + it.h) / 2 + GC.OVERTAKE_LOOKAHEAD
        } ?: return
        for (lane in intArrayOf(t.lane - 1, t.lane + 1)) {
            if (lane !in 0 until lanes || !laneClearFor(t, lane)) continue
            t.lane = lane
            t.targetX = laneCenter(lane)
            return
        }
    }

    /** True when [lane] has room beside [t]: no traffic there, and the player isn't alongside. */
    private fun laneClearFor(t: TrafficCar, lane: Int): Boolean {
        fun alongside(o: Box2) = abs(o.y - t.y) < (o.h + t.h) / 2 + GC.OVERTAKE_CLEARANCE
        if (traffic.any { it !== t && it.lane == lane && alongside(it) }) return false
        val playerLane = ((player.x - roadLeft) / GC.LANE_W).toInt()
        return !(playerLane == lane && alongside(player))
    }

    private fun processNearMiss(t: TrafficCar): Boolean {
        if (t.nmAwarded) return false
        if (!overlaps(player, t)) {
            val gapX = abs(player.x - t.x) - (player.w + t.w) / 2
            val gapY = abs(player.y - t.y) - (player.h + t.h) / 2
            if (hypot(max(0f, gapX), max(0f, gapY)) <= GC.NM_MAX_GAP) t.nmTracked = true
        }
        if (!t.nmTracked || t.y <= player.y + player.h / 2 + GC.NM_PASS_OFFSET) return false
        t.nmAwarded = true
        return true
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

    // Test hooks
    internal fun addTraffic(car: TrafficCar) { traffic += car }
    internal fun setDistance(d: Float) { distance = d }
}
