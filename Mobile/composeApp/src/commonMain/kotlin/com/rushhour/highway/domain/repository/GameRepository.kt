package com.rushhour.highway.domain.repository

import com.rushhour.highway.domain.model.GameSettings

/** Settings, best score and the saved run. Implemented in the data layer. */
interface GameRepository {
    fun loadSettings(): GameSettings
    fun saveSettings(s: GameSettings)

    /** Best distance in meters. */
    fun bestScore(): Long
    /** Saves the score if it beats the best. Returns true when it is a new best. */
    fun submitScore(meters: Long): Boolean

    fun hasSavedRun(): Boolean
    fun saveRun(snapshot: String)
    fun loadRun(): String?
    fun clearRun()
}
