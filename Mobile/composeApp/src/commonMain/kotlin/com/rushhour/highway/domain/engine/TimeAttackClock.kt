package com.rushhour.highway.domain.engine

import kotlin.math.floor
import kotlin.math.max

/** Time Attack: a clock that runs down, and checkpoints that add time, a little less each time. */
class TimeAttackClock(var secondsLeft: Float = ModeConfig.TIME_START_S, checkpoints: Int = 0) {
    var checkpoints = checkpoints; private set
    /** Road position of the next checkpoint, and the seconds it adds. */
    val nextAt get() = (checkpoints + 1) * ModeConfig.CHECKPOINT_EVERY_M
    val nextBonus get() = max(ModeConfig.CHECKPOINT_MIN_S, ModeConfig.CHECKPOINT_S - checkpoints * ModeConfig.CHECKPOINT_LESS_S)
    val isOver get() = secondsLeft <= 0f

    /** Returns the seconds added when a checkpoint was reached at [road], else null. */
    fun step(seconds: Float, road: Float): Float? {
        val bonus = if (road >= nextAt) nextBonus.also { checkpoints = floor(road / ModeConfig.CHECKPOINT_EVERY_M).toInt() } else null
        secondsLeft = max(0f, secondsLeft - seconds + (bonus ?: 0f))
        return bonus
    }

    fun add(seconds: Float) { secondsLeft += seconds }
    fun lose(seconds: Float) { secondsLeft = max(0f, secondsLeft - seconds) }
}
