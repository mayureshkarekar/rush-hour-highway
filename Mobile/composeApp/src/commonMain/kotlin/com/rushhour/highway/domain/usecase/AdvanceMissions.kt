package com.rushhour.highway.domain.usecase

import com.rushhour.highway.domain.model.Mission
import com.rushhour.highway.domain.model.MissionBoard
import com.rushhour.highway.domain.model.RunProgress
import com.rushhour.highway.domain.repository.GameRepository

/** Counts a stretch of driving towards the missions and pays for each one the moment it is done. */
class AdvanceMissions(private val repo: GameRepository) {
    /** The missions afterwards, and the ones that were done just now. */
    data class Result(val board: MissionBoard, val done: List<Mission> = emptyList())

    operator fun invoke(board: MissionBoard, before: RunProgress, after: RunProgress): Result {
        if (before == after) return Result(board)
        val next = board.advanced(before, after)
        fun newlyDone(old: List<Mission>, new: List<Mission>) = new.filterIndexed { i, m -> m.done && !old[i].done }
        val done = newlyDone(board.all, next.all)
        if (done.isEmpty()) return Result(next)
        val counted = next.copy(completed = board.completed + newlyDone(board.active, next.active).size)
        repo.addCoins(done.sumOf { it.reward })
        repo.saveMissions(counted)
        return Result(counted, done)
    }
}
