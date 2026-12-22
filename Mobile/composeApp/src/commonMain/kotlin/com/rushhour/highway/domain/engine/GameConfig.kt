package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty

/** Tuning values, 1:1 with GAME_SPEC §4 (web src/game/gameConfig.ts). Units: spec px, 60fps frames. */
object GC {
    // Road
    const val ROAD_W = 400f
    const val LANES = 3
    const val LANE_W = ROAD_W / LANES
    const val DASH_PERIOD = 60f
    const val CURB = 8f
    /** Pavement between the curb and the buildings in the City. */
    const val SIDEWALK_W = 22f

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
    const val T_OVERLAP = 220f
    const val T_SPAWN_Y = -150f
    const val T_LANE_CHANGE_SPEED = 3f
    const val T_LANE_SNAP = 2f
    const val T_PUSHBACK = 35f
    const val WEAVER_TIMER_MIN = 120f
    const val WEAVER_TIMER_RANGE = 120f
    const val WEAVER_INIT_MIN = 80f
    const val WEAVER_INIT_RANGE = 100f
    const val TRUCK_CHANCE = 0.25f
    const val WEAVER_CHANCE = 0.8f
    const val TRUCK_SPEED = 2f
    /** At least this many cars or weavers spawn between two trucks. */
    const val TRUCK_MIN_VEHICLES_BETWEEN = 2
    /** No truck spawns within this distance of another one, in any lane (spec px; about half a screen or more). */
    const val TRUCK_SPACING = 500f
    const val CAR_SPEED_MIN = 3f
    const val CAR_SPEED_RANGE = 3f
    const val WEAVER_SPEED_MIN = 5f
    const val WEAVER_SPEED_RANGE = 3f
    const val CAR_DIFF_SCALE = 0.2f
    const val WEAVER_DIFF_SCALE = 0.15f
    /**
     * Fastest a car or weaver may go, as a share of the player's speed. Traffic spawns ahead, so anything
     * faster than the player drives off the top unseen and only trucks are left.
     */
    const val TRAFFIC_MAX_SPEED_RATIO = 0.7f
    const val T_OFF_BOTTOM = 150f
    const val T_OFF_TOP = -400f
    const val MIN_CAR_GAP = 12f
    /** A car starts overtaking a truck when the gap between them is under this (spec px). */
    const val OVERTAKE_LOOKAHEAD = 60f
    /** Free space needed in the target lane, beyond the two vehicles' half-lengths (spec px). */
    const val OVERTAKE_CLEARANCE = 40f
    const val TRUCK_W = 36f
    const val TRUCK_H = 100f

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

    // City buildings: one continuous row on each side of the road
    const val BUILDING_GAP = 6f
    /** Buildings are placed so their front edge is above this row, i.e. still off screen. */
    const val BUILDING_SPAWN_Y = -60f
    /** Chance of a pedestrian per frame in the City. */
    const val CITY_PERSON_CHANCE = 0.03f

    const val MAX_DT = 3f

    val TRAFFIC_COLORS = longArrayOf(0xFF337AB7, 0xFF5CB85C, 0xFFF0AD4E, 0xFF8E44AD)
    const val TRUCK_COLOR = 0xFFDDDDDD
    const val WEAVER_COLOR = 0xFFF39C12
    const val PLAYER_COLOR = 0xFFFF3333
    val HOUSE_COLORS = longArrayOf(0xFFCC6666, 0xFF6699CC, 0xFFCC9966, 0xFF99CC99)
    val ROOF_COLORS = longArrayOf(0xFF9C3A3A, 0xFF4A4A4A, 0xFF3E5C8A, 0xFF6B4226)
    val BUILDING_COLORS = longArrayOf(0xFF7A8794, 0xFF9C6B4E, 0xFF5E6B8A, 0xFFB0A48A, 0xFF6E7F6A)
    val SHIRT_COLORS = longArrayOf(0xFFE63946, 0xFF3D85C6, 0xFFFFD23F, 0xFF6AA84F, 0xFF8E44AD, 0xFFFF8A3D)
}
