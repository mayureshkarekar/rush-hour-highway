package com.rushhour.highway.domain.usecase

import com.rushhour.highway.domain.engine.DayTime
import com.rushhour.highway.domain.engine.EnvConfig
import com.rushhour.highway.domain.engine.Season
import com.rushhour.highway.domain.engine.Zone
import com.rushhour.highway.domain.engine.ZoneMap
import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameMode
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.repository.GameRepository
import kotlin.random.Random

/** How a new run starts: season and time of day for Automatic (random), difficulty from settings, scenes in driving order, and whether the controls are explained first. */
data class RunSetup(val season: Season, val time: DayTime, val difficulty: Difficulty, val route: List<Zone>, val guided: Boolean = false)

/** Starts a new run and discards any saved one, keeping its coins. */
class StartRun(
    private val repo: GameRepository,
    private val rng: Random = Random.Default,
) {
    operator fun invoke(settings: GameSettings, mode: GameMode = GameMode.Classic): RunSetup {
        repo.loadRun()?.let { repo.addCoins(it.coinsToBank) }
        repo.clearRun()
        val (season, time) = randomStart()
        // Bought scenes come first, in turns, so they are seen even on short runs.
        val route = repo.garage().scenes.map { it.zone }.shuffled(rng) + ZoneMap.ORDER
        // Players from before the guide existed have a best distance and know how to drive.
        val guided = mode == GameMode.Classic && !repo.guideSeen() && repo.bestScore() == 0L
        return RunSetup(season, time, settings.difficulty, route, guided)
    }

    /** Mostly a summer day; otherwise any other combination, all equally likely. */
    private fun randomStart(): Pair<Season, DayTime> {
        val summerDay = Season.Summer to DayTime.Morning
        if (rng.nextFloat() < EnvConfig.SUMMER_DAY_CHANCE) return summerDay
        return Season.entries.flatMap { s -> DayTime.entries.map { s to it } }.filter { it != summerDay }.random(rng)
    }
}
