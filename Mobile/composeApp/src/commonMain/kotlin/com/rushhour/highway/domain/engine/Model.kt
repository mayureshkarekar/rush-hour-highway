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

enum class TrafficType { Car, Truck, Weaver }

/** Ordinary cars: the colour tells how fast one drives, from slow blue to fast purple. */
enum class CarModel(val color: Long, val minSpeed: Float, val maxSpeed: Float) {
    Blue(0xFF337AB7, 3f, 3.8f),
    Green(0xFF5CB85C, 4f, 4.8f),
    Yellow(0xFFF7E04B, 5f, 5.8f), // clearly lighter than the orange weavers
    Purple(0xFF8E44AD, 6f, 7f),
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
    var nmTracked = false
    var nmAwarded = false
}

class HealthPack(override var x: Float, override var y: Float) : Box2 {
    override val w = GC.PACK_SIZE
    override val h = GC.PACK_SIZE
    var rotation = 0f
}

enum class SceneryType { Tree, Pine, Bush, House, Cottage, Person, Building, Palm, Rock }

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
    fun onNearMiss(bonus: Float) {}
    fun onGameOver() {}
    /** Fired once, [ZoneMap.NARROW_WARN_M] before the road narrows to two lanes. */
    fun onNarrowAhead() {}
    /** Fired when [GC.CRASH_STREAK_COUNT] quick crashes move the car to a clear lane. */
    fun onReposition() {}
}

fun overlaps(a: Box2, b: Box2): Boolean =
    a.x - a.w / 2 < b.x + b.w / 2 && a.x + a.w / 2 > b.x - b.w / 2 &&
        a.y - a.h / 2 < b.y + b.h / 2 && a.y + a.h / 2 > b.y - b.h / 2

fun overlapsPadded(a: Box2, b: Box2, pad: Float): Boolean =
    a.x - a.w / 2 - pad < b.x + b.w / 2 && a.x + a.w / 2 + pad > b.x - b.w / 2 &&
        a.y - a.h / 2 - pad < b.y + b.h / 2 && a.y + a.h / 2 + pad > b.y - b.h / 2
