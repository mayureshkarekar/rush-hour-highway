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
    /** Road actually driven. Near-miss bonus counts for the score but must not make the road itself jump. */
    val roadPosition get() = distance - stats.nearMissBonus
    /** Current zone (City, Village, Jungle, Bridge, Hills). */
    val zone get() = ZoneMap.zoneAt(roadPosition)
    /** 0 = three lanes, 1 = two lanes, at the player's position. */
    val narrow get() = ZoneMap.narrowAt(roadPosition)
    /** Road position at screen row [y]: rows above the player are further along the road. */
    fun distanceAtY(y: Float) = roadPosition + (player.y - y) * GC.DIST_MULT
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
    private var narrowWarned = false
    /** Run times (s) of recent crashes, for the reposition rule. */
    private val recentCrashes = ArrayDeque<Float>()
    private var repositionDue = false
    /** Cars and weavers spawned since the last truck; starts high enough to allow one straight away. */
    private var spawnsSinceTruck = GC.TRUCK_MIN_VEHICLES_BETWEEN

    /** When the next ambulance or fire truck may come (run time in seconds). */
    private var nextEmergencyAt = GC.EMERGENCY_FIRST_S
    private var emergencyGivesUpAt = Float.MAX_VALUE
    /** They take turns, starting with either. */
    private var nextEmergency = if (rng.nextBoolean()) TrafficType.Ambulance else TrafficType.FireTruck
    /** True while an ambulance or fire truck is around. */
    val sirenOn get() = traffic.any { it.type.emergency }

    fun laneCenter(lane: Int) = laneOrigin + lane * GC.LANE_W + GC.LANE_W / 2

    private fun laneOf(x: Float) = ((x - laneOrigin) / GC.LANE_W).toInt().coerceIn(0, GC.LANES - 1)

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
        roadOffset %= GC.DASH_PERIOD // keep the remainder so markings scroll exactly with the road
        distance += player.speed * GC.DIST_MULT * dt

        val milestone = floor(distance / GC.PACK_INTERVAL_M).toInt()
        if (milestone > lastMilestone) {
            lastMilestone = milestone
            packs += HealthPack(laneCenter(openLanesAtY(GC.PACK_SPAWN_Y).random(rng)), GC.PACK_SPAWN_Y)
        }

        val z = ZoneMap.zoneAt(distanceAtY(GC.S_SPAWN_Y)) // zone where new scenery appears
        val dense = if (z == Zone.Jungle) 3f else 1f
        val cap = if (z == Zone.Jungle) GC.MAX_SCENERY * 2 else GC.MAX_SCENERY
        if (z != Zone.Bridge && scenery.size < cap && rng.nextFloat() < GC.SCENERY_CHANCE * dense * dt) spawnScenery(z)

        val tCap = min(GC.MAX_TRAFFIC_CAP, GC.BASE_TRAFFIC_CAP + floor(difficulty).toInt())
        val trafficStarted = stats.elapsedSeconds >= GC.TRAFFIC_START_DELAY_S
        if (trafficStarted && traffic.count { !it.type.emergency } < tCap && rng.nextFloat() < GC.TRAFFIC_CHANCE * level.trafficMult * difficulty * dt) spawnTraffic()
        updateEmergency()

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
        val y = GC.T_SPAWN_Y
        val type = pickType(y)
        val open = openLanesAtY(y)
        val edge = if (type == TrafficType.Tractor) Side.entries.random(rng) else null
        val lane = when (edge) { Side.Left -> open.first; Side.Right -> open.last; null -> open.random(rng) }
        if (traffic.any { abs(it.y - y) < if (it.lane == lane) GC.SPAWN_GAP_SAME_LANE else GC.SPAWN_GAP_OTHER_LANE }) return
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
            it.weight > 0f && (!it.heavy || heavyAllowed(y)) && !(it == TrafficType.Tractor && tractorAround)
        }
        var roll = rng.nextFloat() * types.sumOf { it.weight.toDouble() }.toFloat()
        return types.firstOrNull { roll -= it.weight; roll < 0f } ?: types.last()
    }

    /** Trucks and buses come one at a time: other vehicles in between, and none close by in any lane. */
    private fun heavyAllowed(y: Float) = spawnsSinceTruck >= GC.TRUCK_MIN_VEHICLES_BETWEEN &&
        traffic.none { it.type.heavy && abs(it.y - y) < GC.TRUCK_SPACING }

    /** Where [t] drives within its lane: the middle, or along the road edge for tractors. */
    private fun laneX(t: TrafficCar): Float {
        val offset = (GC.LANE_W - t.w) / 2 - GC.TRACTOR_EDGE_GAP
        return laneCenter(t.lane) + when (t.edgeSide) { Side.Left -> -offset; Side.Right -> offset; null -> 0f }
    }

    /** Sends an ambulance or fire truck from behind now and then, in a lane the player isn't using. */
    private fun updateEmergency() {
        if (stats.elapsedSeconds < nextEmergencyAt || traffic.any { it.type.emergency }) return
        val type = nextEmergency
        val y = worldH + type.h / 2 + 20f
        val lane = openLanes(roadPosition).filter { l ->
            !inLane(player, l) && traffic.none { inLane(it, l) && abs(it.y - y) < GC.SPAWN_GAP_SAME_LANE }
        }.randomOrNull(rng) ?: return // try again next frame
        val speed = emergencyPace(y - type.h / 2)
        // Only the player's own overtaking counts as a near miss.
        traffic += TrafficCar(laneCenter(lane), y, lane, type, type.w, type.h, speed, type.color, 0f).apply { nmAwarded = true }
        emergencyGivesUpAt = stats.elapsedSeconds + GC.EMERGENCY_GIVE_UP_S
        nextEmergency = if (type == TrafficType.Ambulance) TrafficType.FireTruck else TrafficType.Ambulance
        nextEmergencyAt = stats.elapsedSeconds + GC.EMERGENCY_EVERY_MIN_S +
            rng.nextFloat() * (GC.EMERGENCY_EVERY_MAX_S - GC.EMERGENCY_EVERY_MIN_S)
    }

    /**
     * Random speed for a new vehicle within its range. All ranges are scaled by the same factor, so the
     * order (trucks, blue, green, yellow, purple) holds at any distance and difficulty.
     */
    private fun trafficSpeed(min: Float, max: Float): Float {
        val maxGrowth = level.maxSpeed * GC.TRAFFIC_MAX_SPEED_RATIO / TrafficType.Weaver.maxSpeed
        val growth = min(1 + (difficulty - 1) * GC.TRAFFIC_GROWTH, maxGrowth)
        val pace = (player.speed / level.maxSpeed).coerceIn(GC.TRAFFIC_MIN_PACE, 1f)
        return (min + rng.nextFloat() * (max - min)) * growth * pace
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

    private fun spawnScenery(zone: Zone) {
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
            if (s.type == SceneryType.Person) {
                s.anim += dt
                // Walk along the curb, also where a lane closes and the road edge slants.
                val fromEdge = GC.CURB + GC.PERSON_CURB_GAP + s.w / 2
                s.x = if (s.x < worldW / 2) roadLeftAt(s.y) - fromEdge else roadRightAt(s.y) + fromEdge
            }
            if (s.y > worldH + GC.S_OFF_BOTTOM) it.remove()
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
            if (t.type.emergency) { driveEmergency(t, dt); continue }
            val ahead = traffic.filter { it !== t && it.lane == t.lane && it.y < t.y }.maxByOrNull { it.y }
            val gap = ahead?.let { t.y - it.y - (t.h + it.h) / 2 }
            if (gap != null && gap < GC.FOLLOW_GAP) {
                val closeness = 1 - max(0f, gap) / GC.FOLLOW_GAP
                t.speed = min(t.speed, max(0f, ahead.speed - GC.FOLLOW_EASE * closeness))
            } else {
                t.speed = min(t.cruiseSpeed, t.speed + GC.TRAFFIC_ACC * dt)
            }
        }
    }

    private fun updateTraffic(dt: Float, events: GameEvents) {
        val it = traffic.iterator()
        while (it.hasNext()) {
            val t = it.next()
            // Outer lane closing: merge into the next one.
            val lanesHere = openLanesAtY(t.y - t.h)
            val merged = t.lane.coerceIn(lanesHere)
            // An emergency vehicle waits for room (see driveEmergency) rather than merge into the player.
            if (!t.type.emergency || hasRoom(t, merged)) t.lane = merged
            // Tractors go back to the edge once a closed lane has reopened.
            val edgeLane = when (t.edgeSide) { Side.Left -> lanesHere.first; Side.Right -> lanesHere.last; null -> t.lane }
            if (edgeLane != t.lane && laneClearFor(t, edgeLane)) t.lane = edgeLane
            t.targetX = laneX(t)
            t.y += (player.speed - t.speed) * dt

            if (t.type == TrafficType.Weaver) {
                t.laneTimer -= dt
                if (t.laneTimer <= 0) {
                    val choices = listOf(-1, 1).filter { t.lane + it in lanesHere && laneFreeOfTraffic(t, t.lane + it) }
                    if (choices.isNotEmpty()) {
                        t.lane += choices[rng.nextInt(choices.size)]
                        t.targetX = laneCenter(t.lane)
                    }
                    t.laneTimer = GC.WEAVER_TIMER_MIN + rng.nextFloat() * GC.WEAVER_TIMER_RANGE
                }
            }
            when {
                t.type.emergency -> if (t.x == t.targetX) dodge(t, lanesHere)
                t.edgeSide != null -> {}
                t.x == t.targetX -> if (!yieldToEmergency(t, lanesHere) && !t.type.heavy) overtakeSlow(t, lanesHere)
            }
            if (t.x != t.targetX) {
                val dx = t.targetX - t.x
                if (abs(dx) < GC.T_LANE_SNAP) t.x = t.targetX else {
                    val step = (if (t.type.emergency) GC.EMERGENCY_LANE_CHANGE_SPEED else GC.T_LANE_CHANGE_SPEED) * dt
                    t.x += sign(dx) * min(step, abs(dx))
                }
            }

            val offBottom = when {
                !t.type.emergency -> GC.T_OFF_BOTTOM
                stats.elapsedSeconds > emergencyGivesUpAt -> t.h / 2
                else -> GC.EMERGENCY_OFF_BOTTOM
            }
            if (t.y > worldH + offBottom || t.y < GC.T_OFF_TOP) { it.remove(); continue }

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
                    // Never faster than before, e.g. after touching a speeding ambulance.
                    player.speed = max(GC.POST_CRASH_MIN_SPEED, min(player.speed, t.speed - GC.CRASH_SPEED_REDUCTION))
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
        keepDistance(dt)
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

    /** Moves [t] into a free neighbouring lane, left first. Returns false when both are taken. */
    private fun changeLane(t: TrafficCar, lanes: IntRange): Boolean {
        val lane = intArrayOf(t.lane - 1, t.lane + 1).firstOrNull { it in lanes && laneClearFor(t, it) } ?: return false
        t.lane = lane
        t.targetX = laneX(t)
        return true
    }

    /** Lighter vehicles pull out to pass a slower truck, bus or tractor ahead. */
    private fun overtakeSlow(t: TrafficCar, lanes: IntRange) {
        val blocked = traffic.any {
            it !== t && it.type.slow && it.lane == t.lane && it.y < t.y && it.speed < t.cruiseSpeed &&
                t.y - it.y < (t.h + it.h) / 2 + GC.OVERTAKE_LOOKAHEAD
        }
        if (blocked) changeLane(t, lanes)
    }

    /** Makes way when an ambulance or fire truck comes up behind in the same lane. */
    private fun yieldToEmergency(t: TrafficCar, lanes: IntRange): Boolean {
        val chased = traffic.any { it.type.emergency && it.lane == t.lane && it.y > t.y && it.y - t.y < GC.YIELD_DISTANCE }
        return chased && changeLane(t, lanes)
    }

    /** True when [o] takes up part of [lane], e.g. while changing lanes. */
    private fun inLane(o: Box2, lane: Int) = abs(o.x - laneCenter(lane)) < (GC.LANE_W + o.w) / 2 - 12f

    /** Everything an emergency vehicle has to steer around, the player included. */
    private fun obstacles(t: TrafficCar): List<Box2> = traffic.filter { it !== t } + player

    private fun aheadIn(t: TrafficCar, lane: Int) = obstacles(t).filter { it.y <= t.y && inLane(it, lane) }.maxByOrNull { it.y }

    private fun gapTo(t: TrafficCar, ahead: Box2) = t.y - ahead.y - (t.h + ahead.h) / 2

    /** Free road ahead of [t] in [lane], bumper to bumper. */
    private fun freeAhead(t: TrafficCar, lane: Int) = aheadIn(t, lane)?.let { gapTo(t, it) } ?: Float.MAX_VALUE

    /** Free-road speed of an emergency vehicle at [top] (its front): a bit faster than the player once in sight. */
    private fun emergencyPace(top: Float) =
        if (top > worldH) player.speed + GC.EMERGENCY_CATCH_UP_SPEED
        else (player.speed + GC.EMERGENCY_OVERTAKE_SPEED)
            .coerceIn(level.maxSpeed * GC.EMERGENCY_MIN_SPEED_RATIO, level.maxSpeed * GC.EMERGENCY_SPEED_RATIO)

    /** The speed emergency vehicle [t] can keep behind [ahead]: full speed on a free road, less as it gets close. */
    private fun speedBehind(t: TrafficCar, ahead: Box2?): Float {
        val gap = ahead?.let { gapTo(t, it) } ?: return emergencyPace(t.y - t.h / 2)
        if (gap >= GC.EMERGENCY_BRAKE_GAP) return emergencyPace(t.y - t.h / 2)
        val aheadSpeed = if (ahead is TrafficCar) ahead.speed else player.speed
        return min(emergencyPace(t.y - t.h / 2), max(0f, aheadSpeed + (gap - GC.FOLLOW_GAP) * GC.EMERGENCY_BRAKE_RATE))
    }

    /** How fast [t] will be going shortly after moving into [lane]: no faster than traffic it is about to reach there. */
    private fun speedSoon(t: TrafficCar, lane: Int): Float {
        val ahead = aheadIn(t, lane) as? TrafficCar
        val now = speedBehind(t, ahead)
        return if (ahead != null && gapTo(t, ahead) < GC.EMERGENCY_LOOKAHEAD) min(now, ahead.speed) else now
    }

    /** True when emergency vehicle [t] can move into [lane] without touching or cutting off anyone. */
    private fun hasRoom(t: TrafficCar, lane: Int) = obstacles(t).none {
        val room = if (it === player && t.y < it.y) {
            GC.EMERGENCY_CUT_IN_GAP + max(0f, player.speed - speedSoon(t, lane)) * GC.EMERGENCY_CUT_IN_FRAMES
        } else GC.EMERGENCY_SIDE_GAP
        inLane(it, lane) && abs(it.y - t.y) < (it.h + t.h) / 2 + room
    }

    /** Emergency vehicles weave into whichever neighbouring lane has clearly more room ahead. */
    private fun dodge(t: TrafficCar, lanes: IntRange) {
        val here = freeAhead(t, t.lane)
        if (here > GC.EMERGENCY_LOOKAHEAD) return
        val best = listOf(t.lane - 1, t.lane + 1).filter { l ->
            l in lanes && hasRoom(t, l)
        }.maxByOrNull { freeAhead(t, it) } ?: return
        if (freeAhead(t, best) < here + 80f) return
        t.lane = best
        t.targetX = laneX(t)
    }

    /** Brakes early and smoothly for traffic and the player, so it never runs into anyone. */
    private fun driveEmergency(t: TrafficCar, dt: Float) {
        val ahead = obstacles(t).filter { it.y < t.y && (inLane(it, t.lane) || abs(it.x - t.x) < (it.w + t.w) / 2 + 6f) }.maxByOrNull { it.y }
        var speed = min(speedBehind(t, ahead), t.speed + GC.EMERGENCY_ACC * dt)
        // Its lane is ending but the next one is taken: drop back, then merge behind.
        if (t.lane !in openLanesAtY(t.y - t.h)) speed = min(speed, max(0f, player.speed - GC.EMERGENCY_DROP_BACK))
        t.speed = speed
    }

    private fun alongside(t: TrafficCar, o: Box2) = abs(o.y - t.y) < (o.h + t.h) / 2 + GC.OVERTAKE_CLEARANCE

    private fun laneFreeOfTraffic(t: TrafficCar, lane: Int) = traffic.none { it !== t && it.lane == lane && alongside(t, it) }

    /** True when [lane] has room beside [t]: no traffic there, and the player isn't alongside. */
    private fun laneClearFor(t: TrafficCar, lane: Int) =
        laneFreeOfTraffic(t, lane) && !(laneOf(player.x) == lane && alongside(t, player))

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
