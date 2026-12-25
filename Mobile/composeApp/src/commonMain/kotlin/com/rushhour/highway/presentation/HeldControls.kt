package com.rushhour.highway.presentation

import com.rushhour.highway.domain.engine.GameInput

/** The on-screen driving buttons. */
enum class Control(val steers: Boolean = false) { Left(steers = true), Brake, Nitro, Right(steers = true) }

/**
 * Which button each finger holds. A button stays held until its finger lifts, even when the thumb slips
 * off it, and sliding from one arrow to the other changes direction.
 */
class HeldControls(private val input: GameInput) {
    private val held = mutableMapOf<Long, Control>()

    fun down(finger: Long, on: Control?) {
        held[finger] = on ?: return
        apply()
    }

    fun move(finger: Long, over: Control?) {
        val current = held[finger] ?: return
        if (over == null || over == current || !current.steers || !over.steers) return
        held[finger] = over
        apply()
    }

    fun up(finger: Long) {
        if (held.remove(finger) != null) apply()
    }

    fun releaseAll() {
        held.clear()
        apply()
    }

    private fun apply() {
        input.left = Control.Left in held.values
        input.brake = Control.Brake in held.values
        input.nitro = Control.Nitro in held.values
        input.right = Control.Right in held.values
    }
}
