package com.rushhour.highway.domain.usecase

import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.repository.GameRepository
import com.rushhour.highway.domain.engine.DayTime
import com.rushhour.highway.domain.port.DeviceClock
import com.rushhour.highway.domain.engine.Season
import com.rushhour.highway.domain.engine.timeForHour
import kotlin.random.Random

/** How a new run starts: a random season and the device's time of day for Automatic, difficulty from settings. */
data class RunSetup(val season: Season, val time: DayTime, val difficulty: Difficulty)

/** Starts a new run and marks it as unfinished, so Home offers Resume. */
class StartRun(
    private val repo: GameRepository,
    private val clock: DeviceClock,
    private val rng: Random = Random.Default,
) {
    private var lastSeason: Season? = null

    operator fun invoke(settings: GameSettings): RunSetup {
        // Placeholder: only records that a run exists. The full snapshot comes with the resume feature.
        repo.saveRun("in-progress")
        // Never the same season twice in a row, so Automatic visibly varies between runs.
        val season = Season.entries.filter { it != lastSeason }.random(rng)
        lastSeason = season
        return RunSetup(season, timeForHour(clock.hour()), settings.difficulty)
    }
}
