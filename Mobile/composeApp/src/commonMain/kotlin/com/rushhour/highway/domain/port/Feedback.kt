package com.rushhour.highway.domain.port

/** Synth sounds from GAME_SPEC §10. Each platform supplies an implementation. */
interface GameAudio {
    /** Continuous engine/nitro tone. Call every frame while playing. */
    fun setEngine(speed: Float, nitro: Boolean)
    /** Silences the continuous tones (pause, menus, sound off). One-shots still respect [setEnabled]. */
    fun setMuted(muted: Boolean)
    fun setEnabled(enabled: Boolean)
    /** Background music; has its own setting, apart from [setEnabled]. */
    fun setMusic(on: Boolean) {}
    fun crash()
    fun heal()
    fun gameOver()
    /** Short double-beep warning (road narrows ahead). */
    fun alert() {}
    fun coin() {}
    /** Whoosh that gets higher with the [combo]. */
    fun nearMiss(combo: Int) {}
}

enum class HapticPattern(val timingsMs: LongArray) {
    // Pairs of on/off durations, GAME_SPEC §11.
    Crash(longArrayOf(70, 40, 90)),
    Heal(longArrayOf(35)),
    NearMiss(longArrayOf(22)),
    GameOver(longArrayOf(100, 60, 120)),
}

interface Haptics {
    fun play(pattern: HapticPattern)
}

object NoAudio : GameAudio {
    override fun setEngine(speed: Float, nitro: Boolean) {}
    override fun setMuted(muted: Boolean) {}
    override fun setEnabled(enabled: Boolean) {}
    override fun crash() {}
    override fun heal() {}
    override fun gameOver() {}
}

object NoHaptics : Haptics {
    override fun play(pattern: HapticPattern) {}
}
