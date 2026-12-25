package com.rushhour.highway.domain.engine

interface Box2 { val x: Float; val y: Float; val w: Float; val h: Float }

class Player(
    override var x: Float,
    override var y: Float,
) : Box2 {
    override val w = GC.P_W
    override val h = GC.P_H
    var speed = GC.START_SPEED
    var maxSpeed = GC.BASE_MAX_SPEED
    var health = GC.MAX_HEALTH
    var nitro = GC.MAX_NITRO
    var usingNitro = false
    var nitroLock = false
    var invuln = 0f
}

class TrafficCar(
    override var x: Float,
    override var y: Float,
    var lane: Int,
    val type: TrafficType,
    override val w: Float,
    override val h: Float,
    var speed: Float,
    val color: Long,
    var laneTimer: Float,
) : Box2 {
    var targetX = x
    /** The speed this driver returns to when nobody is in the way. */
    val cruiseSpeed = speed
    /** Tractors only: the side of the road they keep to. */
    var edgeSide: Side? = null
    /** Already hit the player, who now drives through it; can hit again once the two are apart. */
    var ghost = false
    /** Near miss (see GameEngine.isNearMiss): paid out already, or impossible because the two touched. */
    var nmAwarded = false
    /** The player is past it. */
    var nmPassed = false
    /** The player was heading straight for it. */
    var nmAimedAt = false
    var nmWasInPath = false
    /** Seconds left to complete the cut. */
    var nmTimeLeft = 0f
}

/** Stands still on a lane divider. */
class Obstacle(override var x: Float, override var y: Float, val type: ObstacleType) : Box2 {
    override val w = type.w
    override val h = type.h
}

class HealthPack(override var x: Float, override var y: Float) : Box2 {
    override val w = GC.PACK_SIZE
    override val h = GC.PACK_SIZE
    var rotation = 0f
}

class Coin(override var x: Float, override var y: Float) : Box2 {
    override val w = GC.COIN_SIZE
    override val h = GC.COIN_SIZE
}

class SceneryItem(
    override var x: Float,
    override var y: Float,
    val type: SceneryType,
    override val w: Float,
    override val h: Float,
    val color: Long,
    val roofColor: Long,
) : Box2 {
    /** Pedestrians only: own walking speed (spec px per frame, negative = walking up the screen). */
    var walkSpeed = 0f
    /** Pedestrians only: walk-cycle clock, in frames. */
    var anim = 0f
}

class RunStats {
    var crashes = 0
    var healthPacks = 0
    var coins = 0
    var nearMisses = 0
    var nearMissBonus = 0f
    var maxSpeed = 0f
    var elapsedSeconds = 0f
}

class GameInput {
    var accelerate = false
    var brake = false
    var left = false
    var right = false
    var nitro = false
}

enum class HealKind { Partial, Recovered, Full }

interface GameEvents {
    fun onCrash() {}
    fun onHeal(amount: Int, kind: HealKind) {}
    /** [bonus] is in meters, seconds or nitro, depending on the mode. */
    fun onNearMiss(bonus: Float) {}
    fun onCoin() {}
    fun onGameOver() {}
    /** Fired when a new scene starts; it pays [GC.SCENE_COINS]. */
    fun onSceneReached(zone: Zone) {}
    /** Fired once, [ZoneConfig.NARROW_WARN_M] before the road narrows to two lanes. */
    fun onNarrowAhead() {}
    /** Time Attack: a checkpoint added [seconds]. */
    fun onCheckpoint(seconds: Int) {}
    /** Fuel Run: picked up a can; the tank is getting empty. */
    fun onFuel() {}
    fun onFuelLow() {}
    /** Fired when [GC.CRASH_STREAK_COUNT] quick crashes move the car to a clear lane. */
    fun onReposition() {}
}

fun overlaps(a: Box2, b: Box2): Boolean =
    a.x - a.w / 2 < b.x + b.w / 2 && a.x + a.w / 2 > b.x - b.w / 2 &&
        a.y - a.h / 2 < b.y + b.h / 2 && a.y + a.h / 2 > b.y - b.h / 2

fun overlapsPadded(a: Box2, b: Box2, pad: Float): Boolean =
    a.x - a.w / 2 - pad < b.x + b.w / 2 && a.x + a.w / 2 + pad > b.x - b.w / 2 &&
        a.y - a.h / 2 - pad < b.y + b.h / 2 && a.y + a.h / 2 + pad > b.y - b.h / 2
