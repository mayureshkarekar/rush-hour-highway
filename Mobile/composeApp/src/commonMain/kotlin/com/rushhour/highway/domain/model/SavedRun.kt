package com.rushhour.highway.domain.model

import com.rushhour.highway.domain.engine.DayTime
import com.rushhour.highway.domain.engine.RunSnapshot
import com.rushhour.highway.domain.engine.Season

/**
 * An unfinished run: where Automatic season and time started, plus the full state of the road.
 * [coinsBanked] of the run's coins are already in the wallet.
 */
data class SavedRun(val startSeason: Season, val startTime: DayTime, val engine: RunSnapshot, val coinsBanked: Int = 0) {
    val coinsToBank get() = engine.stats.coins - coinsBanked
}
