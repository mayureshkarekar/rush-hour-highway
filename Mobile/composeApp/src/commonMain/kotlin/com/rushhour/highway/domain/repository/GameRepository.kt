package com.rushhour.highway.domain.repository

import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.model.Garage
import com.rushhour.highway.domain.model.SavedRun

/** Settings, best score, coins, unlocks and the saved run. Implemented in the data layer. */
interface GameRepository {
    fun loadSettings(): GameSettings
    fun saveSettings(s: GameSettings)

    /** Best distance on [level], in meters. */
    fun bestScore(level: Difficulty): Long
    /** Saves the score if it beats the best. Returns true when it is a new best. */
    fun submitScore(level: Difficulty, meters: Long): Boolean

    /** Coins in the wallet, to spend in the shop. */
    fun coins(): Long
    fun addCoins(count: Int)
    /** Takes [count] coins out of the wallet. Returns false, and takes nothing, when there are too few. */
    fun spendCoins(count: Int): Boolean

    /** Unlocked shop items and the ones in use. */
    fun garage(): Garage
    fun saveGarage(garage: Garage)

    /** True when [loadRun] can restore a run. */
    fun hasSavedRun(): Boolean
    fun saveRun(run: SavedRun)
    /** The unfinished run, or null if there is none or it is unreadable. */
    fun loadRun(): SavedRun?
    fun clearRun()
}
