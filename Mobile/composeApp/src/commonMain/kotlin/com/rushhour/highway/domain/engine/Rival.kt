package com.rushhour.highway.domain.engine

/** The computer driver of Rival Race. Drives by itself also when it is out of sight; see GameEngine.updateRival. */
class Rival(override var x: Float, var lane: Int, /** Road position in meters. */ var position: Float = 0f) : Box2 {
    override var y = 0f
    override val w = GC.P_W
    override val h = GC.P_H
    var speed = GC.START_SPEED
    /** Out of sight no traffic is simulated, so it is held up now and then: seconds to the next time, then of this one. */
    var freeFor = ModeConfig.RIVAL_FREE_MIN_S
    var heldFor = 0f
}
