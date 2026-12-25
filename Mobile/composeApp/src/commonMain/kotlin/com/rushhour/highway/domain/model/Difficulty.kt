package com.rushhour.highway.domain.model

/**
 * Chosen in Settings; applies from the next run.
 * Source of truth for per-level tuning; `GC.BASE_MAX_SPEED` reads Normal's max speed.
 */
enum class Difficulty(val label: String, val maxSpeed: Float, val trafficMult: Float, val damageMult: Float, /** Every coin earned counts this often. */ val coinMult: Int = 1) {
    Easy("Easy", 14f, 0.7f, 0.7f),
    Normal("Normal", 17f, 1f, 1f),
    Hard("Hard", 20f, 1.4f, 1.3f, coinMult = 2),
}
