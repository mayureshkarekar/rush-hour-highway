package com.rushhour.highway.ui.theme

import kotlin.test.Test
import kotlin.test.assertEquals

class UiScaleTest {
    @Test fun ordinaryPhonesStayAsDesigned() {
        for ((w, h) in listOf(360f to 780f, 393f to 851f, 411f to 914f, 432f to 960f)) assertEquals(1f, uiScale(w, h))
    }

    @Test fun smallPhonesShrinkOnlyALittle() {
        assertEquals(0.889f, uiScale(360f, 640f), 0.001f)
        assertEquals(0.85f, uiScale(320f, 533f))
    }

    @Test fun tabletsGrowInBothDirectionsOfHolding() {
        assertEquals(1.6f, uiScale(800f, 1280f))
        assertEquals(1.2f, uiScale(600f, 960f), 0.001f)
        assertEquals(1f, uiScale(1280f, 800f), "limited by the height")
    }
}
