package com.rushhour.highway.domain.usecase

import com.rushhour.highway.domain.repository.GameRepository

/** Ends a run: records the distance as best if it is one, and clears the saved run. Returns true on a new best. */
class FinishRun(private val repo: GameRepository) {
    operator fun invoke(distanceMeters: Float): Boolean {
        val newBest = repo.submitScore(distanceMeters.toLong())
        repo.clearRun()
        return newBest
    }
}
