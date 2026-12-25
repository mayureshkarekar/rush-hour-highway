package com.rushhour.highway.presentation

import com.rushhour.highway.domain.engine.GameInput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HeldControlsTest {
    private val input = GameInput()
    private val held = HeldControls(input)

    @Test fun everyControlIsHeldUntilTheFingerLifts() {
        val read = mapOf<Control, () -> Boolean>(
            Control.Left to { input.left }, Control.Brake to { input.brake },
            Control.Nitro to { input.nitro }, Control.Right to { input.right },
        )
        for (c in Control.entries) {
            held.down(1, c)
            held.move(1, null) // the thumb slips off the button
            for ((other, on) in read) assertEquals(other == c, on(), "$other while holding $c")
            held.up(1)
            assertFalse(read.getValue(c)(), "$c released")
        }
    }

    @Test fun slidingToTheOtherArrowChangesDirection() {
        held.down(1, Control.Left)
        held.move(1, Control.Brake)
        assertTrue(input.left && !input.brake, "passing over BRK does not brake")
        held.move(1, Control.Right)
        assertTrue(input.right && !input.left)
    }

    @Test fun brakeAndNitroNeverTurnIntoSteering() {
        held.down(1, Control.Nitro)
        held.move(1, Control.Right)
        assertTrue(input.nitro && !input.right)
    }

    @Test fun twoFingersWorkIndependently() {
        held.down(1, Control.Left); held.down(2, Control.Nitro)
        assertTrue(input.left && input.nitro)
        held.up(1)
        assertTrue(!input.left && input.nitro)
    }

    @Test fun touchesOutsideTheButtonsDoNothing() {
        held.down(1, null); held.move(1, Control.Left)
        assertFalse(input.left)
    }

    @Test fun nothingStaysPressedAfterAPause() {
        held.down(1, Control.Left)
        held.releaseAll()
        held.move(1, Control.Left)
        assertFalse(input.left, "press again after resuming")
    }
}
