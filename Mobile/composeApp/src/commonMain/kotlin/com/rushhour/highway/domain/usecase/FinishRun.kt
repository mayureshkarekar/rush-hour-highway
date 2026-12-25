package com.rushhour.highway.domain.usecase

import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.repository.GameRepository

/** Ends a run: records the distance as the best of its level if it is one and clears the saved run. Returns true on a new best. */
class FinishRun(private val repo: GameRepository) {
    operator fun invoke(level: Difficulty, distanceMeters: Float): Boolean {
        val newBest = repo.submitScore(level, distanceMeters.toLong())
        repo.clearRun()
        return newBest
    }
}
