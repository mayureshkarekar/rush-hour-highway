package com.rushhour.highway.data

import com.rushhour.highway.domain.model.GameSettings

/**
 * Persists settings, best score and whether an unfinished run exists.
 * The full saved-run snapshot is added once the game engine is ported.
 */
class GameRepository(private val store: KeyValueStore) {

    fun loadSettings(): GameSettings {
        val d = GameSettings()
        return GameSettings(
            soundOn = store.getString(K_SOUND)?.toBoolean() ?: d.soundOn,
            vibrationOn = store.getString(K_VIBRATION)?.toBoolean() ?: d.vibrationOn,
            season = enumOr(store.getString(K_SEASON), d.season),
            time = enumOr(store.getString(K_TIME), d.time),
            distanceUnit = enumOr(store.getString(K_UNIT), d.distanceUnit),
            difficulty = enumOr(store.getString(K_DIFFICULTY), d.difficulty),
        )
    }

    fun saveSettings(s: GameSettings) {
        store.putString(K_SOUND, s.soundOn.toString())
        store.putString(K_VIBRATION, s.vibrationOn.toString())
        store.putString(K_SEASON, s.season.name)
        store.putString(K_TIME, s.time.name)
        store.putString(K_UNIT, s.distanceUnit.name)
        store.putString(K_DIFFICULTY, s.difficulty.name)
    }

    /** Best distance in meters. */
    fun bestScore(): Long = store.getString(K_BEST)?.toLongOrNull() ?: 0L

    /** Saves the score if it beats the best. Returns true when it is a new best. */
    fun submitScore(meters: Long): Boolean {
        if (meters <= bestScore()) return false
        store.putString(K_BEST, meters.toString())
        return true
    }

    fun hasSavedRun(): Boolean = store.getString(K_SAVED_RUN) != null
    fun saveRun(snapshot: String) = store.putString(K_SAVED_RUN, snapshot)
    fun loadRun(): String? = store.getString(K_SAVED_RUN)
    fun clearRun() = store.remove(K_SAVED_RUN)

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private companion object {
        const val K_SOUND = "settings.sound"
        const val K_VIBRATION = "settings.vibration"
        const val K_SEASON = "settings.season"
        const val K_TIME = "settings.time"
        const val K_UNIT = "settings.unit"
        const val K_DIFFICULTY = "settings.difficulty"
        const val K_BEST = "highway_highscore"
        const val K_SAVED_RUN = "run.saved"
    }
}
