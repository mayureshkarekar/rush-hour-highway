package com.rushhour.highway.domain.usecase

import com.rushhour.highway.domain.engine.DayTime
import com.rushhour.highway.domain.engine.EnvConfig
import com.rushhour.highway.domain.engine.Season
import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.repository.GameRepository
import kotlin.random.Random

/** How a new run starts: season and time of day for Automatic (random), difficulty from settings. */
data class RunSetup(val season: Season, val time: DayTime, val difficulty: Difficulty)

/** Starts a new run and discards any saved one, keeping its coins. */
class StartRun(
    private val repo: GameRepository,
    private val rng: Random = Random.Default,
) {
    operator fun invoke(settings: GameSettings): RunSetup {
        repo.loadRun()?.let { repo.addCoins(it.engine.stats.coins) }
        repo.clearRun()
        val (season, time) = randomStart()
        return RunSetup(season, time, settings.difficulty)
    }

    /** Mostly a summer day; otherwise any other combination, all equally likely. */
    private fun randomStart(): Pair<Season, DayTime> {
        val summerDay = Season.Summer to DayTime.Morning
        if (rng.nextFloat() < EnvConfig.SUMMER_DAY_CHANCE) return summerDay
        return Season.entries.flatMap { s -> DayTime.entries.map { s to it } }.filter { it != summerDay }.random(rng)
    }
}
