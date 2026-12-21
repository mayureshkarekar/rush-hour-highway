package com.rushhour.highway.domain.usecase

import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.repository.GameRepository
import com.rushhour.highway.domain.engine.DayTime
import com.rushhour.highway.domain.port.DeviceClock
import com.rushhour.highway.domain.engine.Season
import com.rushhour.highway.domain.engine.seasonForMonth
import com.rushhour.highway.domain.engine.timeForHour

/** How a new run starts: automatic season/time from the device clock, difficulty from settings. */
data class RunSetup(val season: Season, val time: DayTime, val difficulty: Difficulty)

/** Starts a new run and marks it as unfinished, so Home offers Resume. */
class StartRun(private val repo: GameRepository, private val clock: DeviceClock) {
    operator fun invoke(settings: GameSettings): RunSetup {
        // Placeholder: only records that a run exists. The full snapshot comes with the resume feature.
        repo.saveRun("in-progress")
        return RunSetup(seasonForMonth(clock.month()), timeForHour(clock.hour()), settings.difficulty)
    }
}
