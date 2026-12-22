package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty

/** Ordinary cars: the colour tells how fast one drives, from slow blue to fast purple. */
enum class CarModel(val color: Long, val minSpeed: Float, val maxSpeed: Float) {
    Blue(0xFF337AB7, 3f, 3.8f),
    Green(0xFF5CB85C, 4f, 4.8f),
    Yellow(0xFFF7E04B, 5f, 5.8f), // clearly lighter than the orange weavers
    Purple(0xFF8E44AD, 6f, 7f),
}

/**
 * Every vehicle: size (spec px), speed range before growth with distance, how often it spawns ([weight],
 * relative to the others) and colour. Cars take speed and colour from [CarModel]; emergency vehicles
 * have their own timer and speed, so their weight is 0.
 */
enum class TrafficType(
    val w: Float, val h: Float, val minSpeed: Float, val maxSpeed: Float, val weight: Float, val color: Long,
    /** Trucks and buses: long, slow and spaced out. */
    val heavy: Boolean = false,
    val emergency: Boolean = false,
) {
    Car(30f, 55f, CarModel.Blue.minSpeed, CarModel.Purple.maxSpeed, 0.38f, 0xFF337AB7),
    Weaver(30f, 55f, 5.5f, 8f, 0.17f, 0xFFF39C12),
    Taxi(30f, 55f, 4.2f, 5.6f, 0.13f, 0xFF1C1C1C),
    Truck(36f, 100f, 1.8f, 2.8f, 0.14f, 0xFFDDDDDD, heavy = true),
    Bus(36f, 112f, 2f, 2.9f, 0.11f, 0xFFD6402B, heavy = true),
    Tractor(32f, 50f, 1f, 1.5f, 0.07f, 0xFF2E8B3D),
    Ambulance(34f, 66f, 0f, 0f, 0f, 0xFFF5F5F5, emergency = true),
    FireTruck(36f, 96f, 0f, 0f, 0f, 0xFFD32F2F, emergency = true);

    /** Vehicles others overtake. */
    val slow get() = heavy || this == Tractor
}

/** Tuning values, 1:1 with GAME_SPEC §4 (web src/game/gameConfig.ts). Units: spec px, 60fps frames. */
object GC {
    // Road
    const val ROAD_W = 400f
    const val LANES = 3
    const val LANE_W = ROAD_W / LANES
    const val DASH_PERIOD = 60f
    const val CURB = 8f

    // Player
    const val P_W = 30f
    const val P_H = 55f
    const val START_SPEED = 10f
    /** Normal difficulty max speed; per-level values live in [Difficulty]. */
    val BASE_MAX_SPEED = Difficulty.Normal.maxSpeed
    const val ACC = 0.1f
    const val DECEL = 0.05f
    const val SIDE_SPEED = 5.5f
    const val START_Y_RATIO = 0.75f
    const val MAX_HEALTH = 100f
    const val MAX_NITRO = 100f
    const val COAST_MIN = 2f

    // Nitro
    const val NITRO_MAX_MULT = 1.6f
    const val NITRO_DRAIN = 0.6f
    const val NITRO_RECHARGE = 0.15f
    const val NITRO_LOCK = 25f
    const val NITRO_MIN_SPEED = 2f
    const val NITRO_ACC_MULT = 2.5f

    // Speed
    const val OVER_MAX_CLAMP = 0.2f
    const val BRAKE_MULT = 3f

    // Scoring
    const val DIST_MULT = 0.05f
    const val PACK_INTERVAL_M = 1000f
    const val PACK_HEAL = 50f

    // Near miss
    const val NM_MAX_GAP = 16f
    const val NM_BONUS = 15f
    const val NM_PASS_OFFSET = 8f

    // Effects
    const val SHAKE_FRAMES = 22f
    const val SHAKE_INTENSITY = 9f
    const val FLASH_ALPHA = 0.38f
    const val FLASH_DECAY = 0.045f
    const val POPUP_FRAMES = 50f
    const val POPUP_RISE = 48f
    const val POPUP_OFFSET_Y = -20f

    // Difficulty & spawn
    const val DIFF_DIVISOR = 250f
    const val MAX_SCENERY = 25
    const val SCENERY_CHANCE = 0.08f
    const val BASE_TRAFFIC_CAP = 4
    const val MAX_TRAFFIC_CAP = 7
    const val TRAFFIC_CHANCE = 0.015f
    /** No traffic spawns until the run has lasted this long, so the start is calm. */
    const val TRAFFIC_START_DELAY_S = 4f

    // Traffic
    /** A vehicle spawns at least this far from others in its lane, and from those in other lanes (centre to centre). */
    const val SPAWN_GAP_SAME_LANE = 220f
    const val SPAWN_GAP_OTHER_LANE = 150f
    const val T_SPAWN_Y = -150f
    const val T_LANE_CHANGE_SPEED = 3f
    const val T_LANE_SNAP = 2f
    const val T_PUSHBACK = 35f
    const val WEAVER_TIMER_MIN = 120f
    const val WEAVER_TIMER_RANGE = 120f
    const val WEAVER_INIT_MIN = 80f
    const val WEAVER_INIT_RANGE = 100f
    // Trucks and buses ("heavy" vehicles) come one at a time.
    /** At least this many other vehicles spawn between two heavy ones. */
    const val TRUCK_MIN_VEHICLES_BETWEEN = 2
    /** No heavy vehicle spawns within this distance of another one, in any lane (spec px; about half a screen or more). */
    const val TRUCK_SPACING = 500f
    /** Traffic gets faster with difficulty, by this share per level ... */
    const val TRAFFIC_GROWTH = 0.2f
    /**
     * ... until the fastest ordinary vehicle does this share of the player's top speed. Traffic spawns ahead, so
     * anything faster than the player drives off the top unseen and only slow vehicles are left.
     */
    const val TRAFFIC_MAX_SPEED_RATIO = 0.7f
    /** While the player is slow (after a crash), new traffic is slower too, down to this share. */
    const val TRAFFIC_MIN_PACE = 0.4f
    const val T_OFF_BOTTOM = 150f
    const val T_OFF_TOP = -400f
    /** Bumper-to-bumper gap that is always enforced, even right after a forced merge. */
    const val MIN_CAR_GAP = 12f
    /** Drivers slow down to keep this gap to the vehicle ahead (spec px; more than a car length). */
    const val FOLLOW_GAP = 70f
    /** How much slower than the vehicle ahead a driver goes when right behind it, to open the gap again. */
    const val FOLLOW_EASE = 2f
    /** Speed regained per frame once the lane ahead is clear. */
    const val TRAFFIC_ACC = 0.05f
    /** A car starts overtaking a slow vehicle when the gap between them is under this (spec px). */
    const val OVERTAKE_LOOKAHEAD = 110f
    /** Free space needed in the target lane, beyond the two vehicles' half-lengths (spec px). */
    const val OVERTAKE_CLEARANCE = 70f
    /** Tractors leave this much room between them and the road edge. */
    const val TRACTOR_EDGE_GAP = 4f

    // Ambulances and fire trucks: they come from behind, pass everyone and never ram the player.
    /** Seconds until the first one, and between two of them (random within the range). */
    const val EMERGENCY_FIRST_S = 20f
    const val EMERGENCY_EVERY_MIN_S = 30f
    const val EMERGENCY_EVERY_MAX_S = 55f
    /** They drive this much faster than the player, so they glide past at any speed ... */
    const val EMERGENCY_OVERTAKE_SPEED = 3f
    /** ... within these shares of the player's top speed (the lower one keeps them faster than most traffic). */
    const val EMERGENCY_MIN_SPEED_RATIO = 0.6f
    const val EMERGENCY_SPEED_RATIO = 1.12f
    /** Out of sight behind the player they catch up this much faster, or traffic would hold them back for minutes. */
    const val EMERGENCY_CATCH_UP_SPEED = 9f
    /** After this long, one that is out of sight behind the player turns off, so the siren doesn't drag on. */
    const val EMERGENCY_GIVE_UP_S = 15f
    const val EMERGENCY_LANE_CHANGE_SPEED = 9f
    const val EMERGENCY_ACC = 0.4f
    /** They look for a freer lane when something is this close ahead (spec px). */
    const val EMERGENCY_LOOKAHEAD = 450f
    /** From this gap on they brake smoothly for what is ahead, this much speed per px. */
    const val EMERGENCY_BRAKE_GAP = 260f
    const val EMERGENCY_BRAKE_RATE = 0.07f
    /** How much slower than the player they go to merge behind when their lane ends. */
    const val EMERGENCY_DROP_BACK = 5f
    const val EMERGENCY_SIDE_GAP = 30f
    /** They only cut in ahead of the player with at least this much room. */
    const val EMERGENCY_CUT_IN_GAP = 220f
    /** ... plus the distance the player gains on them in this many frames, so there is time to react. */
    const val EMERGENCY_CUT_IN_FRAMES = 60f
    /** When held up they may drop this far behind the screen and still catch up again. */
    const val EMERGENCY_OFF_BOTTOM = 700f
    /** Vehicles this close ahead of one pull over when a neighbouring lane is free. */
    const val YIELD_DISTANCE = 500f

    // Collision
    const val MIN_DAMAGE = 6f
    const val DAMAGE_SPEED_FACTOR = 2f
    const val INVULN_FRAMES = 45f
    const val POST_CRASH_MIN_SPEED = 1f
    const val CRASH_SPEED_REDUCTION = 2f

    // Reposition after repeated crashes
    /** This many crashes within [CRASH_STREAK_WINDOW_S] moves the car to a clear lane. */
    const val CRASH_STREAK_COUNT = 3
    const val CRASH_STREAK_WINDOW_S = 5f
    /** Invulnerability after being repositioned (frames). */
    const val REPOSITION_INVULN_FRAMES = 90f
    /** Traffic within this margin of the car's new spot is removed (spec px). */
    const val REPOSITION_CLEAR_PAD = 60f
    /** A lane counts as busy if traffic is this far ahead of the car or closer (spec px). */
    const val REPOSITION_LOOKAHEAD = 300f

    // Health pack
    const val PACK_SIZE = 32f
    const val PACK_SPAWN_Y = -320f
    const val PACK_SCROLL = 0.5f
    const val PACK_PADDING = 12f
    const val PACK_ROT_SPEED = 0.03f
    const val PACK_OFF_BOTTOM = 80f

    // Scenery (mobile: narrower margins than web so bushes fit beside the road)
    const val S_SPAWN_Y = -120f
    const val S_OFF_BOTTOM = 150f
    const val S_SIDE_PADDING_MOBILE = 10f
    const val S_EDGE_MARGIN_MOBILE = 4f
    const val S_MIN_SPACING_X = 24f
    const val S_MIN_SPACING_Y = 80f
    const val S_RETRIES = 10
    /** Pedestrians keep this far from the curb. */
    const val PERSON_CURB_GAP = 6f

    const val MAX_DT = 3f

    const val PLAYER_COLOR = 0xFFFF3333
    val HOUSE_COLORS = longArrayOf(0xFFCC6666, 0xFF6699CC, 0xFFCC9966, 0xFF99CC99)
    val ROOF_COLORS = longArrayOf(0xFF9C3A3A, 0xFF4A4A4A, 0xFF3E5C8A, 0xFF6B4226)
    val BUILDING_COLORS = longArrayOf(0xFF7A8794, 0xFF9C6B4E, 0xFF5E6B8A, 0xFFB0A48A, 0xFF6E7F6A)
    val SHIRT_COLORS = longArrayOf(0xFFE63946, 0xFF3D85C6, 0xFFFFD23F, 0xFF6AA84F, 0xFF8E44AD, 0xFFFF8A3D)
}
