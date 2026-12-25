package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.Goal

/** Ordinary cars: the colour tells how fast one drives, from slow blue to fast purple. */
enum class CarModel(val color: Long, val minSpeed: Float, val maxSpeed: Float) {
    Blue(0xFF337AB7, 3f, 3.8f),
    Green(0xFF5CB85C, 4f, 4.8f),
    Yellow(0xFFF7E04B, 5f, 5.8f), // clearly lighter than the orange weavers
    Purple(0xFF8E44AD, 6f, 7f),
}

/**
 * Every vehicle: size (spec px), speed range before growth with distance, how often it spawns ([weight],
 * relative to the others) and colour. Cars take speed and colour from [CarModel].
 */
enum class TrafficType(
    val w: Float, val h: Float, val minSpeed: Float, val maxSpeed: Float, val weight: Float, val color: Long,
    /** Trucks and buses: long, slow and spaced out. */
    val heavy: Boolean = false,
) {
    Car(30f, 55f, CarModel.Blue.minSpeed, CarModel.Purple.maxSpeed, 0.38f, 0xFF337AB7),
    Weaver(30f, 55f, 5.5f, 8f, 0.17f, 0xFFF39C12),
    Taxi(30f, 55f, 4.2f, 5.6f, 0.13f, 0xFF1C1C1C),
    Truck(36f, 100f, 1.8f, 2.8f, 0.14f, 0xFFDDDDDD, heavy = true),
    Bus(36f, 112f, 2f, 2.9f, 0.11f, 0xFFD6402B, heavy = true),
    Tractor(32f, 50f, 1f, 1.5f, 0.07f, 0xFFC62828);

    /** Vehicles others overtake. */
    val slow get() = heavy || this == Tractor
}

/**
 * Obstacles on the lane dividers, with the health they cost (times the difficulty's damage). All are wide enough
 * that a car squeezing past is within reach of the traffic in the lane, so there is no safe gap in between.
 */
enum class ObstacleType(val w: Float, val h: Float, val damage: Float) {
    Cones(44f, 16f, 12f),
    Barrels(44f, 22f, 18f),
    Barrier(46f, 14f, 24f),
}

/** Roadside items: smallest size (spec px) and how much bigger they can randomly get. */
enum class SceneryType(val minW: Float, val extraW: Float, val minH: Float, val extraH: Float) {
    Tree(40f, 16f, 40f, 16f), // always as wide as it is tall
    Pine(26f, 8f, 44f, 12f),
    Bush(25f, 15f, 20f, 10f),
    House(56f, 14f, 46f, 12f),
    Cottage(46f, 10f, 40f, 8f),
    Person(10f, 0f, 18f, 0f),
    Building(60f, 20f, 90f, 60f),
    Palm(40f, 14f, 48f, 12f),
    Rock(22f, 22f, 16f, 14f),
    Cactus(22f, 8f, 34f, 12f),
    CoconutPalm(38f, 12f, 48f, 12f),
    Umbrella(30f, 8f, 30f, 8f),
    CherryTree(42f, 16f, 42f, 16f), // as wide as it is tall
}

/** What grows or stands beside the road in each zone, and how often (shares add up to 1). Nothing on the bridge. */
val SCENERY_MIX: Map<Zone, List<Pair<SceneryType, Float>>> = mapOf(
    Zone.City to listOf(SceneryType.Building to 0.55f, SceneryType.Bush to 0.15f, SceneryType.Person to 0.30f),
    Zone.Village to listOf(
        SceneryType.Tree to 0.28f, SceneryType.Pine to 0.12f, SceneryType.Bush to 0.12f,
        SceneryType.House to 0.16f, SceneryType.Cottage to 0.16f, SceneryType.Person to 0.16f,
    ),
    Zone.Jungle to listOf(SceneryType.Tree to 0.35f, SceneryType.Palm to 0.25f, SceneryType.Bush to 0.20f, SceneryType.Pine to 0.20f),
    Zone.Hills to listOf(SceneryType.Rock to 0.40f, SceneryType.Pine to 0.35f, SceneryType.Bush to 0.25f),
    Zone.Desert to listOf(SceneryType.Cactus to 0.60f, SceneryType.Rock to 0.40f),
    Zone.Beach to listOf(SceneryType.CoconutPalm to 0.40f, SceneryType.Umbrella to 0.35f, SceneryType.Person to 0.25f),
    Zone.Blossom to listOf(SceneryType.CherryTree to 0.60f, SceneryType.Cottage to 0.15f, SceneryType.Bush to 0.10f, SceneryType.Person to 0.15f),
)

/** Scenes and lane closures along the road, in meters. */
object ZoneConfig {
    /** Every scene lasts this long. */
    const val ZONE_M = 3_500f
    /** Colours fade between zones over this many meters. */
    const val BLEND_M = 60f
    /** The closing lane tapers away (and later reopens) over this many meters, like a real lane drop. */
    const val NARROW_RAMP_M = 30f
    /** The "road narrows" alert shows this far before the narrowing starts. */
    const val NARROW_WARN_M = 200f

    /** Two-lane stretches: the first one starts here, then one every [NARROW_EVERY_M], each [NARROW_LENGTH_M] long. */
    const val FIRST_NARROW_M = 1_300f
    /** Divides the zone cycle into an even number of stretches, so the sides keep alternating when it repeats. */
    const val NARROW_EVERY_M = 1_750f
    const val NARROW_LENGTH_M = 350f
}

/** The little street at the bottom of the main menu, in icon pixels and seconds. */
object MenuConfig {
    const val CAR_W = 22f
    const val CAR_GAP = 6f
    const val CARS_PER_LANE = 2
    const val MIN_SPEED = 26f
    const val SPEED_STEP = 5f
    /** Middle of the traffic signal, from the left edge: between the first two buildings. */
    const val SIGNAL_X = 32f
    /** Cars wait this far before it. */
    const val STOP_BEFORE = 7f
    const val GREEN_S = 6f
    const val YELLOW_S = 1f
    const val RED_S = 3f
}

/** Shop prices in coins. */
object ShopConfig {
    const val PICKUP = 500
    const val CONVERTIBLE = 750
    const val MUSCLE = 1_000
    const val RACER = 1_500

    const val WHITE = 200
    const val TURQUOISE = 400
    const val PINK = 600
    const val LIME = 800
    const val GOLD = 1_000

    const val DESERT = 1_500
    const val BEACH = 3_000
    const val BLOSSOM = 4_500
}

/** Missions and the daily challenge. Distances in meters, rewards in coins. */
object MissionConfig {
    /** Missions at a time, besides the daily challenge. */
    const val ACTIVE = 3
    /** After this many done missions the next step of [TARGETS] and [REWARDS] begins. */
    const val PER_TIER = 4
    val REWARDS = listOf(20, 35, 50)
    val TARGETS = mapOf(
        Goal.DriveTotal to listOf(3_000, 6_000, 10_000),
        Goal.DriveInRun to listOf(1_500, 3_000, 5_000),
        Goal.Coins to listOf(15, 30, 50),
        Goal.NearMisses to listOf(3, 6, 10),
        Goal.Combo to listOf(2, 3, 4),
        Goal.HealthPacks to listOf(2, 4, 6),
    )
    const val DAILY_REWARD = 100
    val DAILY_TARGETS = mapOf(
        Goal.DriveTotal to 15_000,
        Goal.DriveInRun to 7_000,
        Goal.Coins to 75,
        Goal.NearMisses to 15,
        Goal.Combo to 5,
        Goal.HealthPacks to 8,
    )
}

/** Time Attack, Fuel Run and Rival Race. Distances in meters. */
object ModeConfig {
    // Time Attack
    const val TIME_START_S = 45f
    const val CHECKPOINT_EVERY_M = 750f
    /** The first checkpoint adds this many seconds, every further one [CHECKPOINT_LESS_S] less, down to the minimum. */
    const val CHECKPOINT_S = 16f
    const val CHECKPOINT_LESS_S = 1f
    const val CHECKPOINT_MIN_S = 8f
    /** A near miss adds this instead of meters. */
    const val NEAR_MISS_S = 1f
    /** Every crash takes this off the clock. */
    const val CRASH_S = 3f
    /** The clock turns red from here on. */
    const val TIME_LOW_S = 10f

    // Fuel Run
    const val FUEL_FULL = 100f
    const val FUEL_PER_S = 2.5f
    const val FUEL_NITRO_MULT = 2f
    const val CAN_FUEL = 45f
    /** Every crash spills this much. */
    const val CRASH_FUEL = 10f
    const val FUEL_LOW = 25f
    const val FIRST_CAN_M = 300f
    const val CAN_EVERY_MIN_M = 200f
    const val CAN_EVERY_MAX_M = 320f
    /** Cans get rarer with distance: this share is added to their spacing at full long-term challenge. */
    const val CAN_RAMP = 1f
    /** As big and as easy to pick up as a repair kit. */
    const val CAN_SIZE = GC.PACK_SIZE
    const val CAN_PADDING = GC.PACK_PADDING

    // Rival Race
    const val RACE_M = 5_000f
    /** Coins for winning, times the difficulty's coins. */
    const val WIN_COINS = 50
    /** A near miss refills this much nitro instead of adding meters. */
    const val NEAR_MISS_NITRO = 20f
    /** The rival's speed on a free road, as a share of the player's top speed without nitro. */
    const val RIVAL_SPEED = 0.80f
    /** Further apart than this, it drives this share slower (when ahead) or faster (when behind), to keep the race close. */
    const val RIVAL_CLOSE_M = 60f
    const val RIVAL_CATCH_UP = 0.12f
    /** It looks this far ahead for a free lane (spec px). */
    const val RIVAL_LOOKAHEAD = 260f
    /** Out of sight it is held up this often and long (s), driving this share of its speed. */
    const val RIVAL_FREE_MIN_S = 3f
    const val RIVAL_FREE_MAX_S = 7f
    const val RIVAL_HELD_S = 1.2f
    const val RIVAL_HELD_SPEED = 0.55f
    /** Bumping into each other costs no health, only this much speed for the one behind. */
    const val BUMP_SLOWER = 1.5f
}

/** Season and time of day. Visual only: physics never reads this (GAME_SPEC §16). */
object EnvConfig {
    /** Automatic: the time of day changes this often (Morning → Evening → Night). */
    const val TIME_PHASE_M = 5_000f
    /** Automatic: the season changes this often (Summer → Rainy → Autumn → Winter). */
    const val SEASON_M = 10_000f
    /** Each change fades in over this distance, finishing exactly at the boundary. */
    const val BLEND_M = 500f
    /** Automatic: this share of runs starts on a summer day; the rest start in any other season and time. */
    const val SUMMER_DAY_CHANCE = 0.65f
}

/** Tuning values, 1:1 with GAME_SPEC §4 (web src/game/gameConfig.ts). Units: spec px, 60fps frames. */
object GC {
    // Road
    const val ROAD_W = 400f
    const val LANES = 3
    const val LANE_W = ROAD_W / LANES
    const val DASH_PERIOD = 60f
    const val CURB = 8f

    // View
    /** Share of the screen width the road takes, leaving room for scenery beside it ... */
    const val ROAD_SCREEN_SHARE = 0.70f
    /** ... unless that would show less road than this from top to bottom (spec px), e.g. on tablets. */
    const val MIN_VIEW_H = 700f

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

    // Near miss: a close cut around a vehicle. Either swerving out from right behind it and passing,
    // or cutting in right in front of it after passing. Driving along beside it earns nothing.
    /** Bumper to bumper distance (spec px) at which the player must leave or enter the vehicle's path. */
    const val NM_CUT_GAP = 90f
    /** The player counts as heading for a vehicle from this far away. */
    const val NM_APPROACH = 250f
    /** The pass must follow the swerve, and the cut in the pass, within this time. */
    const val NM_CUT_S = 1.2f
    const val NM_BONUS = 15f
    /** Another near miss within this time raises the combo; each near miss pays as many coins as the combo. */
    const val COMBO_S = 8f
    const val COMBO_MAX = 5

    // Effects
    const val SHAKE_FRAMES = 22f
    const val SHAKE_INTENSITY = 9f
    /** Red glow at the screen edges on a crash; the road stays visible. */
    const val FLASH_ALPHA = 0.8f
    const val FLASH_DECAY = 0.035f
    /** The glow reaches this share of the screen width in from each edge, in this many pixel steps. */
    const val FLASH_REACH = 0.14f
    const val FLASH_STEPS = 7
    /** How solid the protected car looks when it fades instead of blinking. */
    const val GHOST_ALPHA = 0.5f
    /** The wreck spins, burns and zooms in this long before Game Over; a tap skips it after the first moment. */
    const val CRASH_SCENE_S = 2f
    const val CRASH_SCENE_SKIP_AFTER_S = 0.5f
    const val CRASH_SCENE_ZOOM = 0.6f
    const val CRASH_SCENE_SPIN = 200f
    /** Game Over says how close it was when the run got within this share of the best distance. */
    const val NEAR_BEST_SHARE = 0.2f
    const val POPUP_FRAMES = 50f
    const val POPUP_RISE = 48f
    const val POPUP_OFFSET_Y = -20f
    /** Reaching a new scene pays this many coins. */
    const val SCENE_COINS = 5
    /** Banners (new scene, mission done) stay this long. */
    const val BANNER_S = 3f
    /** Checkered line across the road at the best distance. */
    const val BEST_LINE_H = 20f

    // Difficulty & spawn
    const val DIFF_DIVISOR = 250f
    /**
     * Long-term challenge: rises from 0 towards 1 and never stops, passing one half at this distance.
     * At full strength it adds the shares below; the first kilometer's ramp is [DIFF_DIVISOR].
     */
    const val RAMP_HALF_M = 6_000f
    /** Easy has less traffic and damage; by this distance both have grown to what Normal has. Its lower top speed stays. */
    const val KINDNESS_FADES_M = 4_000f
    /** Added to the player's top speed, which also speeds up traffic and shortens the time to react. */
    const val RAMP_TOP_SPEED = 0.45f
    /** Added to how often weavers appear. */
    const val RAMP_WEAVERS = 1.2f
    /** More vehicles on the road at once. */
    const val RAMP_TRAFFIC_CAP = 3
    const val MAX_SCENERY = 25
    const val SCENERY_CHANCE = 0.08f
    const val BASE_TRAFFIC_CAP = 4
    const val MAX_TRAFFIC_CAP = 7
    const val TRAFFIC_CHANCE = 0.015f
    /** The 3-2-1 countdown at the start of a run: no traffic or obstacles until it ends. */
    const val TRAFFIC_START_DELAY_S = 3f
    /** Countdown after a pause; everything stands still until it ends. */
    const val RESUME_COUNTDOWN_S = 3f
    /** "GO!" stays this long after the countdown. */
    const val COUNTDOWN_GO_S = 0.7f

    // Guided first run
    /** A step is done once its control was held this long ... */
    const val GUIDE_HOLD_S = 0.4f
    /** ... but it can be read for at least this long, and ends by itself after the longer time. */
    const val GUIDE_STEP_MIN_S = 1.5f
    const val GUIDE_STEP_MAX_S = 6f

    // Traffic
    /** A vehicle spawns at least this far from others in its lane, and from those in other lanes (centre to centre). */
    const val SPAWN_GAP_SAME_LANE = 220f
    const val SPAWN_GAP_OTHER_LANE = 150f
    const val T_SPAWN_Y = -150f
    const val T_LANE_CHANGE_SPEED = 3f
    const val T_LANE_SNAP = 2f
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
     * ... until the fastest vehicle does this share of the player's top speed. Traffic spawns ahead, so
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

    // Collision
    const val MIN_DAMAGE = 6f
    const val DAMAGE_SPEED_FACTOR = 2f
    /** Blinking and unhurt after a crash (2 s): long enough to pull through the longest vehicle from a crawl. */
    const val INVULN_FRAMES = 120f
    const val POST_CRASH_MIN_SPEED = 1f
    const val CRASH_SPEED_REDUCTION = 2f

    // Obstacles on the lane dividers, where no traffic drives
    /** Road between two obstacles (meters), random within the range; each stands on a random divider. */
    const val OBSTACLE_EVERY_MIN_M = 150f
    const val OBSTACLE_EVERY_MAX_M = 300f
    const val OBSTACLE_SPAWN_Y = -120f
    const val OBSTACLE_OFF_BOTTOM = 60f
    /** Share of its speed the car keeps after hitting one. */
    const val OBSTACLE_SPEED_KEPT = 0.5f

    // Reposition after repeated crashes
    /** This many crashes within [CRASH_STREAK_WINDOW_S] moves the car to a clear lane. */
    const val CRASH_STREAK_COUNT = 3
    const val CRASH_STREAK_WINDOW_S = 5f
    /** Invulnerability after being repositioned (frames). */
    const val REPOSITION_INVULN_FRAMES = 120f
    /** Traffic within this margin of the car's new spot is removed (spec px). */
    const val REPOSITION_CLEAR_PAD = 60f
    /** A lane counts as busy if traffic is this far ahead of the car or closer (spec px). */
    const val REPOSITION_LOOKAHEAD = 300f

    // Coins: small groups in the middle of a lane. They go into the wallet right away.
    /** Road between two groups (meters), random within the range. */
    const val COINS_EVERY_MIN_M = 80f
    const val COINS_EVERY_MAX_M = 200f
    /** Coins in a group and how often it comes up (shares add up to 1). */
    val COIN_GROUPS = listOf(1 to 0.70f, 3 to 0.22f, 5 to 0.08f)
    const val COIN_GAP = 50f
    const val COIN_SIZE = 20f
    /** Collected from this much further away, so grazing one counts. */
    const val COIN_PADDING = 10f
    const val COIN_SPAWN_Y = -60f
    const val COIN_OFF_BOTTOM = 40f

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
    /** Big items may hang off the screen edge by this share of their width, so they fit beside the road on phones. */
    const val S_OVERHANG = 0.35f
    /** The jungle grows this much faster, up to this many times the usual number of items. */
    const val JUNGLE_DENSITY = 3f
    const val JUNGLE_CAP_MULT = 2
    /** Walking speed of pedestrians (spec px per frame), up or down the road. */
    const val PERSON_WALK_MIN = 0.4f
    const val PERSON_WALK_RANGE = 0.5f
    /** Pedestrians keep this far from the curb. */
    const val PERSON_CURB_GAP = 6f

    const val MAX_DT = 3f
    /** The run is saved this often while driving, besides on every pause. */
    const val AUTOSAVE_EVERY_S = 5f

    val HOUSE_COLORS = longArrayOf(0xFFCC6666, 0xFF6699CC, 0xFFCC9966, 0xFF99CC99)
    val ROOF_COLORS = longArrayOf(0xFF9C3A3A, 0xFF4A4A4A, 0xFF3E5C8A, 0xFF6B4226)
    val BUILDING_COLORS = longArrayOf(0xFF7A8794, 0xFF9C6B4E, 0xFF5E6B8A, 0xFFB0A48A, 0xFF6E7F6A)
    val SHIRT_COLORS = longArrayOf(0xFFE63946, 0xFF3D85C6, 0xFFFFD23F, 0xFF6AA84F, 0xFF8E44AD, 0xFFFF8A3D)
}
