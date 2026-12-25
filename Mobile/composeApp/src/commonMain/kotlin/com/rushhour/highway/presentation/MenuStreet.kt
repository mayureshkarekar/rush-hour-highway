package com.rushhour.highway.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import com.rushhour.highway.domain.engine.MenuConfig

enum class Signal { Green, Yellow, Red }

/** [front] is the bumper's distance from the edge the car came in at; lane 0 drives right, lane 1 left. */
class MenuCar(val lane: Int, var front: Float, val speed: Float)

/** Decoration for the main menu: cars driving by that stop at a traffic signal. Positions in icon pixels. */
class MenuStreet {
    var width = 0f; private set
    var cars: List<MenuCar> = emptyList(); private set
    private var time = 0f
    private var lastFrameNanos = 0L
    /** Bumped every frame so Compose redraws. */
    var frame by mutableLongStateOf(0L); private set

    /** Where cars in [lane] wait, measured like [MenuCar.front]. */
    fun stopLine(lane: Int) = (if (lane == 0) MenuConfig.SIGNAL_X else width - MenuConfig.SIGNAL_X) - MenuConfig.STOP_BEFORE

    val signal: Signal
        get() = when (val t = time % (MenuConfig.GREEN_S + MenuConfig.YELLOW_S + MenuConfig.RED_S)) {
            in 0f..<MenuConfig.GREEN_S -> Signal.Green
            else -> if (t < MenuConfig.GREEN_S + MenuConfig.YELLOW_S) Signal.Yellow else Signal.Red
        }

    fun resize(w: Float) {
        if (w <= 0f || w == width) return
        width = w
        cars = (0..1).flatMap { lane ->
            List(MenuConfig.CARS_PER_LANE) { i ->
                MenuCar(lane, w * (0.9f - i * 0.55f - lane * 0.2f), MenuConfig.MIN_SPEED + (i + lane) * MenuConfig.SPEED_STEP)
            }
        }
    }

    fun onFrame(nowNanos: Long) {
        if (lastFrameNanos != 0L) step(((nowNanos - lastFrameNanos) / 1e9f).coerceAtMost(0.1f))
        lastFrameNanos = nowNanos
        frame++
    }

    fun step(seconds: Float) {
        time += seconds
        val spacing = MenuConfig.CAR_W + MenuConfig.CAR_GAP
        for (lane in cars.groupBy { it.lane }.values) {
            val inOrder = lane.sortedByDescending { it.front }
            inOrder.forEachIndexed { i, car ->
                var limit = if (i > 0) inOrder[i - 1].front - spacing else Float.MAX_VALUE
                val stop = stopLine(car.lane)
                if (signal != Signal.Green && car.front <= stop) limit = minOf(limit, stop)
                // Slows down smoothly towards the limit.
                car.front += minOf(car.speed, maxOf(0f, limit - car.front) * 2) * seconds
            }
            val first = inOrder.first()
            if (first.front > width + MenuConfig.CAR_W) first.front = minOf(0f, inOrder.last().front - spacing)
        }
    }
}
