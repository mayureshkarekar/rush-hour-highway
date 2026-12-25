package com.rushhour.highway.domain.engine

import kotlin.math.max
import kotlin.math.min

/** Stands on the road in Fuel Run; driving over it refills part of the tank. */
class FuelCan(override var x: Float, override var y: Float) : Box2 {
    override val w = ModeConfig.CAN_SIZE
    override val h = ModeConfig.CAN_SIZE
    var rotation = 0f
}

/** Fuel Run: a tank that empties all the time, faster with nitro, and the cans on the road. */
class FuelTank(level: Float = ModeConfig.FUEL_FULL, var nextCanAt: Float = ModeConfig.FIRST_CAN_M) {
    var level = level; private set
    val cans = mutableListOf<FuelCan>()
    val isEmpty get() = level <= 0f

    /** Returns true in the moment the tank gets low. */
    fun burn(seconds: Float, nitro: Boolean) = lose(ModeConfig.FUEL_PER_S * (if (nitro) ModeConfig.FUEL_NITRO_MULT else 1f) * seconds)

    /** Like [burn], for an [amount] at once. */
    fun lose(amount: Float): Boolean {
        val before = level
        level = max(0f, level - amount)
        return before > ModeConfig.FUEL_LOW && level <= ModeConfig.FUEL_LOW
    }

    fun refill() { level = min(ModeConfig.FUEL_FULL, level + ModeConfig.CAN_FUEL) }
}
