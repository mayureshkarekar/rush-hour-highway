package com.rushhour.highway.domain.repository

import com.rushhour.highway.domain.model.GameMode
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.model.Garage
import com.rushhour.highway.domain.model.MissionBoard
import com.rushhour.highway.domain.model.SavedRun

/** Settings, best scores, coins, unlocks, missions and the saved run. Implemented in the data layer. */
interface GameRepository {
    fun loadSettings(): GameSettings
    fun saveSettings(s: GameSettings)

    /** Best of [mode], whatever the level: meters, or milliseconds where the fastest wins. 0 when there is none. */
    fun bestScore(mode: GameMode = GameMode.Classic): Long
    /** Saves the score if it beats the best of [mode]. Returns true when it is a new best. */
    fun submitScore(score: Long, mode: GameMode = GameMode.Classic): Boolean

    /** True once the player has been through the guided first run. */
    fun guideSeen(): Boolean
    fun markGuideSeen()

    /** Coins in the wallet, to spend in the shop. */
    fun coins(): Long
    fun addCoins(count: Int)
    /** Takes [count] coins out of the wallet. Returns false, and takes nothing, when there are too few. */
    fun spendCoins(count: Int): Boolean

    /** Unlocked shop items and the ones in use. */
    fun garage(): Garage
    fun saveGarage(garage: Garage)

    /** Missions and their progress, or null when there are none yet. */
    fun loadMissions(): MissionBoard?
    fun saveMissions(board: MissionBoard)

    /** True when [loadRun] can restore a run. */
    fun hasSavedRun(): Boolean
    fun saveRun(run: SavedRun)
    /** The unfinished run, or null if there is none or it is unreadable. */
    fun loadRun(): SavedRun?
    fun clearRun()
}
