package com.rushhour.highway.domain.repository

import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.model.SavedRun

/** Settings, best score, coins and the saved run. Implemented in the data layer. */
interface GameRepository {
    fun loadSettings(): GameSettings
    fun saveSettings(s: GameSettings)

    /** Best distance in meters. */
    fun bestScore(): Long
    /** Saves the score if it beats the best. Returns true when it is a new best. */
    fun submitScore(meters: Long): Boolean

    /** Coins in the wallet, to spend on unlocks later. */
    fun coins(): Long
    fun addCoins(count: Int)

    /** True when [loadRun] can restore a run. */
    fun hasSavedRun(): Boolean
    fun saveRun(run: SavedRun)
    /** The unfinished run, or null if there is none or it is unreadable. */
    fun loadRun(): SavedRun?
    fun clearRun()
}
