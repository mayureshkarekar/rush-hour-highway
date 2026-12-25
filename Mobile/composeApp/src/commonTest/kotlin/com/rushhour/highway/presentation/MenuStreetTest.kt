package com.rushhour.highway.presentation

import com.rushhour.highway.domain.engine.MenuConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MenuStreetTest {
    private val dt = 1 / 60f

    @Test fun carsStopAtRedAndNeverTouch() {
        val s = MenuStreet().apply { resize(164f) }
        var waited = false
        repeat(60 * 120) {
            val before = s.cars.associateWith { it.front }
            s.step(dt)
            for (car in s.cars) {
                val line = s.stopLine(car.lane)
                if (s.signal != Signal.Green) assertTrue(!(before.getValue(car) <= line && car.front > line), "drove through ${s.signal}")
                if (s.signal == Signal.Red && line - car.front in 0f..1f) waited = true
            }
            for (lane in s.cars.groupBy { it.lane }.values) for (a in lane) for (b in lane) if (a !== b) {
                assertTrue(kotlin.math.abs(a.front - b.front) >= MenuConfig.CAR_W, "cars overlap")
            }
        }
        assertTrue(waited, "someone waits at the red light")
    }

    @Test fun bothDirectionsStopJustBeforeTheSignal() {
        val s = MenuStreet().apply { resize(164f) }
        val fromLeft = s.stopLine(0)
        val fromRight = 164f - s.stopLine(1)
        assertTrue(fromLeft < MenuConfig.SIGNAL_X && MenuConfig.SIGNAL_X < fromRight)
        assertTrue(fromRight - fromLeft < MenuConfig.CAR_W)
        assertTrue(fromLeft >= MenuConfig.CAR_W, "a waiting car is fully visible")
    }

    @Test fun carsKeepComing() {
        val s = MenuStreet().apply { resize(164f) }
        val rounds = s.cars.associateWith { 0 }.toMutableMap()
        repeat(60 * 120) {
            val before = s.cars.associateWith { it.front }
            s.step(dt)
            s.cars.forEach { if (it.front < before.getValue(it)) rounds[it] = rounds.getValue(it) + 1 }
        }
        assertTrue(rounds.values.all { it >= 3 }, "$rounds")
    }

    @Test fun signalGoesGreenYellowRed() {
        val s = MenuStreet().apply { resize(164f) }
        val seen = mutableListOf(s.signal)
        repeat(60 * 30) { s.step(dt); if (s.signal != seen.last()) seen += s.signal }
        assertEquals(listOf(Signal.Green, Signal.Yellow, Signal.Red, Signal.Green), seen.take(4))
    }
}
