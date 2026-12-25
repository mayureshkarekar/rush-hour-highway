package com.rushhour.highway.domain.engine

import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameMode

/** Everything needed to continue a run exactly where it was. Immutable copies, safe to keep while driving on. */
data class RunSnapshot(
    val worldW: Float, val worldH: Float,
    val level: Difficulty,
    val distance: Float, val roadOffset: Float,
    val lastMilestone: Int, val nextObstacleAt: Float, val nextCoinsAt: Float, val spawnsSinceTruck: Int, val narrowWarned: Boolean,
    val combo: Int, val comboLeft: Float,
    val recentCrashes: List<Float>,
    val player: PlayerState,
    val stats: StatsState,
    val traffic: List<VehicleState>,
    val obstacles: List<ObstacleState>,
    val packs: List<PackState>,
    val coins: List<CoinState>,
    val scenery: List<SceneryState>,
    val route: List<Zone>,
    val modeState: ModeState = ModeState(),
)

/** The mode and what only it has: time left, fuel, the rival. Zero, empty or null in the other modes. */
data class ModeState(
    val mode: GameMode = GameMode.Classic,
    val timeLeft: Float = 0f, val checkpoints: Int = 0,
    val fuel: Float = 0f, val nextCanAt: Float = 0f, val cans: List<CoinState> = emptyList(),
    val rival: RivalState? = null,
)

data class RivalState(val x: Float, val lane: Int, val position: Float, val speed: Float, val freeFor: Float, val heldFor: Float)

data class PlayerState(
    val x: Float, val speed: Float, val health: Float, val nitro: Float, val nitroLock: Boolean, val invuln: Float,
)

data class StatsState(
    val crashes: Int, val healthPacks: Int, val coins: Int, val nearMisses: Int,
    val nearMissBonus: Float, val maxSpeed: Float, val elapsedSeconds: Float,
)

data class VehicleState(
    val x: Float, val y: Float, val targetX: Float, val lane: Int, val type: TrafficType,
    val speed: Float, val cruiseSpeed: Float, val color: Long, val laneTimer: Float, val edgeSide: Side?,
    val ghost: Boolean, val nmPassed: Boolean, val nmAwarded: Boolean,
)

data class ObstacleState(val x: Float, val y: Float, val type: ObstacleType)

data class PackState(val x: Float, val y: Float, val rotation: Float)

data class CoinState(val x: Float, val y: Float)

data class SceneryState(
    val x: Float, val y: Float, val type: SceneryType, val w: Float, val h: Float,
    val color: Long, val roofColor: Long, val walkSpeed: Float, val anim: Float,
)

// --- Entities to state and back ---

internal fun Player.state() = PlayerState(x, speed, health, nitro, nitroLock, invuln)
internal fun Player.apply(s: PlayerState) {
    x = s.x; speed = s.speed; health = s.health; nitro = s.nitro; nitroLock = s.nitroLock; invuln = s.invuln
}

internal fun RunStats.state() = StatsState(crashes, healthPacks, coins, nearMisses, nearMissBonus, maxSpeed, elapsedSeconds)
internal fun RunStats.apply(s: StatsState) {
    crashes = s.crashes; healthPacks = s.healthPacks; coins = s.coins; nearMisses = s.nearMisses
    nearMissBonus = s.nearMissBonus; maxSpeed = s.maxSpeed; elapsedSeconds = s.elapsedSeconds
}

internal fun TrafficCar.state() =
    VehicleState(x, y, targetX, lane, type, speed, cruiseSpeed, color, laneTimer, edgeSide, ghost, nmPassed, nmAwarded)
internal fun VehicleState.toEntity() = TrafficCar(x, y, lane, type, type.w, type.h, cruiseSpeed, color, laneTimer).also {
    it.speed = speed; it.targetX = targetX; it.edgeSide = edgeSide
    it.ghost = ghost; it.nmPassed = nmPassed; it.nmAwarded = nmAwarded
}

internal fun Obstacle.state() = ObstacleState(x, y, type)
internal fun ObstacleState.toEntity() = Obstacle(x, y, type)

internal fun HealthPack.state() = PackState(x, y, rotation)
internal fun PackState.toEntity() = HealthPack(x, y).also { it.rotation = rotation }

internal fun Coin.state() = CoinState(x, y)
internal fun CoinState.toEntity() = Coin(x, y)

internal fun Rival.state() = RivalState(x, lane, position, speed, freeFor, heldFor)
internal fun RivalState.toEntity() = Rival(x, lane, position).also { it.speed = speed; it.freeFor = freeFor; it.heldFor = heldFor }

internal fun SceneryItem.state() = SceneryState(x, y, type, w, h, color, roofColor, walkSpeed, anim)
internal fun SceneryState.toEntity() =
    SceneryItem(x, y, type, w, h, color, roofColor).also { it.walkSpeed = walkSpeed; it.anim = anim }
