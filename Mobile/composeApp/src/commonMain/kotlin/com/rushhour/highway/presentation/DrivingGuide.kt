package com.rushhour.highway.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rushhour.highway.domain.engine.GC
import com.rushhour.highway.domain.engine.GameInput

/** What the guided first run asks for, and the buttons it points at. */
enum class GuideStep(vararg val controls: Control) {
    Steer(Control.Left, Control.Right), Brake(Control.Brake), Boost(Control.Nitro),
    /** Shown during the countdown; the traffic comes next. */
    Dodge,
}

/**
 * The guided first run: try each control once on an empty road. A step ends when its control has been held for
 * a moment, or by itself after a while, so nobody gets stuck.
 */
class DrivingGuide {
    /** Null once the guide is over. */
    var step by mutableStateOf<GuideStep?>(GuideStep.Steer); private set
    /** The road stays empty while the controls are tried. */
    val practising get() = step != null && step != GuideStep.Dodge
    private var shown = 0f
    private var held = 0f

    fun practise(input: GameInput, seconds: Float) {
        if (!practising) return
        shown += seconds
        val pressed = when (step) {
            GuideStep.Steer -> input.left || input.right
            GuideStep.Brake -> input.brake
            else -> input.nitro
        }
        if (pressed) held += seconds
        val done = held >= GC.GUIDE_HOLD_S && shown >= GC.GUIDE_STEP_MIN_S
        if (!done && shown < GC.GUIDE_STEP_MAX_S) return
        step = GuideStep.entries[step!!.ordinal + 1]
        shown = 0f
        held = 0f
    }

    fun finish() { step = null }
}
