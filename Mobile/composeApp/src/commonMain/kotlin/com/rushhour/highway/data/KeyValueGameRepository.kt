package com.rushhour.highway.data

import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.model.SavedRun
import com.rushhour.highway.domain.repository.GameRepository

/** [GameRepository] backed by the platform key-value store. */
class KeyValueGameRepository(private val store: KeyValueStore) : GameRepository {

    override fun loadSettings(): GameSettings {
        val d = GameSettings()
        return GameSettings(
            soundOn = store.getString(K_SOUND)?.toBoolean() ?: d.soundOn,
            vibrationOn = store.getString(K_VIBRATION)?.toBoolean() ?: d.vibrationOn,
            season = enumOr(store.getString(K_SEASON), d.season),
            time = enumOr(store.getString(K_TIME), d.time),
            distanceUnit = enumOr(store.getString(K_UNIT), d.distanceUnit),
            difficulty = enumOr(store.getString(K_DIFFICULTY), d.difficulty),
            reduceFlashing = store.getString(K_REDUCE_FLASHING)?.toBoolean() ?: d.reduceFlashing,
        )
    }

    override fun saveSettings(s: GameSettings) {
        store.putString(K_SOUND, s.soundOn.toString())
        store.putString(K_VIBRATION, s.vibrationOn.toString())
        store.putString(K_SEASON, s.season.name)
        store.putString(K_TIME, s.time.name)
        store.putString(K_UNIT, s.distanceUnit.name)
        store.putString(K_DIFFICULTY, s.difficulty.name)
        store.putString(K_REDUCE_FLASHING, s.reduceFlashing.toString())
    }

    override fun bestScore(): Long = store.getString(K_BEST)?.toLongOrNull() ?: 0L

    override fun submitScore(meters: Long): Boolean {
        if (meters <= bestScore()) return false
        store.putString(K_BEST, meters.toString())
        return true
    }

    override fun coins(): Long = store.getString(K_COINS)?.toLongOrNull() ?: 0L
    override fun addCoins(count: Int) = store.putString(K_COINS, (coins() + count).toString())

    override fun hasSavedRun(): Boolean = loadRun() != null
    override fun saveRun(run: SavedRun) = store.putString(K_SAVED_RUN, SavedRunCodec.encode(run))
    override fun loadRun(): SavedRun? = store.getString(K_SAVED_RUN)?.let(SavedRunCodec::decode)
    override fun clearRun() = store.remove(K_SAVED_RUN)

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private companion object {
        const val K_SOUND = "settings.sound"
        const val K_VIBRATION = "settings.vibration"
        const val K_SEASON = "settings.season"
        const val K_TIME = "settings.time"
        const val K_UNIT = "settings.unit"
        const val K_DIFFICULTY = "settings.difficulty"
        const val K_REDUCE_FLASHING = "settings.reduceFlashing"
        const val K_BEST = "highway_highscore"
        const val K_COINS = "wallet.coins"
        const val K_SAVED_RUN = "run.saved"
    }
}
