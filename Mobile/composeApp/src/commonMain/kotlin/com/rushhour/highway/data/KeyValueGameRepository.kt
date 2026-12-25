package com.rushhour.highway.data

import com.rushhour.highway.domain.model.Difficulty
import com.rushhour.highway.domain.model.GameMode
import com.rushhour.highway.domain.model.GameSettings
import com.rushhour.highway.domain.model.Garage
import com.rushhour.highway.domain.model.MissionBoard
import com.rushhour.highway.domain.model.SavedRun
import com.rushhour.highway.domain.model.Scene
import com.rushhour.highway.domain.model.ShopItem
import com.rushhour.highway.domain.repository.GameRepository

/** [GameRepository] backed by the platform key-value store. */
class KeyValueGameRepository(private val store: KeyValueStore) : GameRepository {

    init {
        // One version kept a best per level; the highest of them stays.
        for (key in Difficulty.entries.map { "best.${it.name}" }) store.getString(key)?.let { old ->
            submitScore(old.toLongOrNull() ?: 0L)
            store.remove(key)
        }
    }

    override fun loadSettings(): GameSettings {
        val d = GameSettings()
        return GameSettings(
            soundOn = store.getString(K_SOUND)?.toBoolean() ?: d.soundOn,
            // Whoever switched the sound off before there was music wants a silent game.
            musicOn = (store.getString(K_MUSIC) ?: store.getString(K_SOUND))?.toBoolean() ?: d.musicOn,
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
        store.putString(K_MUSIC, s.musicOn.toString())
        store.putString(K_VIBRATION, s.vibrationOn.toString())
        store.putString(K_SEASON, s.season.name)
        store.putString(K_TIME, s.time.name)
        store.putString(K_UNIT, s.distanceUnit.name)
        store.putString(K_DIFFICULTY, s.difficulty.name)
        store.putString(K_REDUCE_FLASHING, s.reduceFlashing.toString())
    }

    private fun bestKey(mode: GameMode) = if (mode == GameMode.Classic) K_BEST else "best.mode.${mode.name}"

    override fun bestScore(mode: GameMode): Long = store.getString(bestKey(mode))?.toLongOrNull() ?: 0L

    override fun submitScore(score: Long, mode: GameMode): Boolean {
        if (!mode.beats(score, bestScore(mode))) return false
        store.putString(bestKey(mode), score.toString())
        return true
    }

    override fun guideSeen(): Boolean = store.getString(K_GUIDE_SEEN).toBoolean()
    override fun markGuideSeen() = store.putString(K_GUIDE_SEEN, "true")

    override fun coins(): Long = store.getString(K_COINS)?.toLongOrNull() ?: 0L
    override fun addCoins(count: Int) = store.putString(K_COINS, (coins() + count).toString())

    override fun spendCoins(count: Int): Boolean {
        val left = coins() - count
        if (left < 0) return false
        store.putString(K_COINS, left.toString())
        return true
    }

    /** Unknown or unowned items are ignored. */
    override fun garage(): Garage {
        val free = Garage(bought = names(K_OWNED).mapNotNull { n -> ShopItem.all.firstOrNull { it.name == n && it.price > 0 } }.toSet())
        val inUse = listOf(enumOr(store.getString(K_VEHICLE), free.vehicle), enumOr(store.getString(K_PAINT), free.paint)) +
            Scene.entries.filter { it.name in names(K_SCENES) }
        return inUse.fold(free) { g, item -> g.using(item) }
    }

    override fun saveGarage(garage: Garage) {
        store.putString(K_OWNED, garage.bought.joinToString(",") { it.name })
        store.putString(K_VEHICLE, garage.vehicle.name)
        store.putString(K_PAINT, garage.paint.name)
        store.putString(K_SCENES, garage.scenes.joinToString(",") { it.name })
    }

    private fun names(key: String) = store.getString(key).orEmpty().split(",")

    override fun loadMissions(): MissionBoard? = store.getString(K_MISSIONS)?.let(MissionsCodec::decode)
    override fun saveMissions(board: MissionBoard) = store.putString(K_MISSIONS, MissionsCodec.encode(board))

    override fun hasSavedRun(): Boolean = loadRun() != null
    override fun saveRun(run: SavedRun) = store.putString(K_SAVED_RUN, SavedRunCodec.encode(run))
    override fun loadRun(): SavedRun? = store.getString(K_SAVED_RUN)?.let(SavedRunCodec::decode)
    override fun clearRun() = store.remove(K_SAVED_RUN)

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private companion object {
        const val K_SOUND = "settings.sound"
        const val K_MUSIC = "settings.music"
        const val K_VIBRATION = "settings.vibration"
        const val K_SEASON = "settings.season"
        const val K_TIME = "settings.time"
        const val K_UNIT = "settings.unit"
        const val K_DIFFICULTY = "settings.difficulty"
        const val K_REDUCE_FLASHING = "settings.reduceFlashing"
        const val K_BEST = "highway_highscore"
        const val K_GUIDE_SEEN = "guide.seen"
        const val K_COINS = "wallet.coins"
        const val K_OWNED = "garage.owned"
        const val K_VEHICLE = "garage.vehicle"
        const val K_PAINT = "garage.paint"
        const val K_SCENES = "garage.scenes"
        const val K_MISSIONS = "missions"
        const val K_SAVED_RUN = "run.saved"
    }
}
