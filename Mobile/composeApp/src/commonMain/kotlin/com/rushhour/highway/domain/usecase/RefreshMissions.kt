package com.rushhour.highway.domain.usecase

import com.rushhour.highway.domain.engine.MissionConfig
import com.rushhour.highway.domain.model.Goal
import com.rushhour.highway.domain.model.Mission
import com.rushhour.highway.domain.model.MissionBoard
import com.rushhour.highway.domain.port.Calendar
import com.rushhour.highway.domain.repository.GameRepository
import kotlin.random.Random

/** Brings the missions up to date: a new daily challenge every day and, between runs, new missions for the done ones. */
class RefreshMissions(
    private val repo: GameRepository,
    private val calendar: Calendar,
    private val rng: Random = Random.Default,
) {
    /** [board] is null when there are no missions yet. [replaceDone] is off during a run, so its done missions stay ticked. */
    operator fun invoke(board: MissionBoard?, replaceDone: Boolean): MissionBoard {
        val today = calendar.today()
        var next = board ?: MissionBoard(emptyList(), daily(today), today)
        if (next.day != today) next = next.copy(daily = daily(today), day = today)
        if (replaceDone) next = next.copy(active = replaceDone(next))
        if (next != board) repo.saveMissions(next)
        return next
    }

    private fun replaceDone(board: MissionBoard): List<Mission> {
        val tier = (board.completed / MissionConfig.PER_TIER).coerceAtMost(MissionConfig.REWARDS.lastIndex)
        val slots = List(MissionConfig.ACTIVE) { board.active.getOrNull(it) }
        val used = slots.mapNotNull { it?.goal }.toMutableSet()
        return slots.map { old ->
            if (old != null && !old.done) return@map old
            val goal = (Goal.entries - used).random(rng)
            used += goal
            Mission(goal, MissionConfig.TARGETS.getValue(goal)[tier], MissionConfig.REWARDS[tier])
        }
    }

    /** The same for everyone on the same day. */
    private fun daily(day: Long): Mission {
        val goal = Goal.entries.random(Random(day))
        return Mission(goal, MissionConfig.DAILY_TARGETS.getValue(goal), MissionConfig.DAILY_REWARD)
    }
}
