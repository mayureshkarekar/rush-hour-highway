package com.rushhour.highway.game

/** Chosen in Settings; applies from the next run. */
enum class Difficulty(val label: String, val maxSpeed: Float, val trafficMult: Float, val damageMult: Float) {
    Easy("Easy", 14f, 0.7f, 0.7f),
    Normal("Normal", GC.BASE_MAX_SPEED, 1f, 1f),
    Hard("Hard", 20f, 1.4f, 1.3f),
}
