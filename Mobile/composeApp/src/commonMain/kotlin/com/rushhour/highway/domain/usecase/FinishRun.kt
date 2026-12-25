package com.rushhour.highway.domain.usecase

import com.rushhour.highway.domain.model.RunResult
import com.rushhour.highway.domain.repository.GameRepository

/** Ends a run: records its score as best of the mode if it is one and clears the saved run. Returns true on a new best. */
class FinishRun(private val repo: GameRepository) {
    operator fun invoke(result: RunResult): Boolean {
        val newBest = result.score?.let { repo.submitScore(it, result.mode) } ?: false
        repo.clearRun()
        return newBest
    }
}
