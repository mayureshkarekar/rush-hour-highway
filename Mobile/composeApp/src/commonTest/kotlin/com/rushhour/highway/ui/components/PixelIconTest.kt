package com.rushhour.highway.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PixelIconTest {
    @Test fun everyIconIsAFullSquare() {
        for (icon in PixelIcon.entries) {
            assertEquals(PixelIcon.SIZE, icon.rows.size, "$icon")
            for (row in icon.rows) {
                assertEquals(PixelIcon.SIZE, row.length, "$icon: $row")
                assertTrue(row.all { it in ".#xohs" }, "$icon: $row")
            }
        }
    }
}
