package com.rushhour.highway.domain.model

/** Ways to play, in menu order. Each keeps its own best. */
enum class GameMode(
    val label: String,
    /** The best is a time to beat instead of a distance. */
    val fastestWins: Boolean = false,
) {
    Classic("Classic"),
    TimeAttack("Time Attack"),
    FuelRun("Fuel Run"),
    RivalRace("Rival Race", fastestWins = true);

    /** Whether [score] beats [best]; 0 means there is no best yet. */
    fun beats(score: Long, best: Long) = score > 0 && (best == 0L || if (fastestWins) score < best else score > best)
}

/** Why a run ended. */
enum class RunEnd { Wrecked, TimeUp, OutOfFuel, Won, Lost }

/** What a finished run achieved. */
data class RunResult(val mode: GameMode, val meters: Float, val seconds: Float, val end: RunEnd) {
    /** Meters, or milliseconds for a won race. Null when there is nothing to record: a race that wasn't won. */
    val score: Long? get() = when {
        !mode.fastestWins -> meters.toLong()
        end == RunEnd.Won -> (seconds * 1000).toLong()
        else -> null
    }
}
