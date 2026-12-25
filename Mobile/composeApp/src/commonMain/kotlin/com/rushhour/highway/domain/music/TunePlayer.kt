package com.rushhour.highway.domain.music

import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.PI
import kotlin.random.Random

/**
 * Plays [RetroTune] sample by sample: pulse-wave melody, triangle bass, and a soft kick and hi-hat.
 * It fades in and out, and goes on from where it stopped. Platforms mix [next] into their sound output.
 */
class TunePlayer(sampleRate: Int) {
    private companion object {
        // Below the engine and the effects, so warnings stay clear.
        const val MELODY_GAIN = 0.035
        const val BASS_GAIN = 0.07
        const val KICK_GAIN = 0.08
        const val HAT_GAIN = 0.012
        const val FADE_S = 0.25
        const val SILENT = 0.001
        /** Share of each cycle the pulse wave is up; a quarter gives the thin 8-bit sound. */
        const val PULSE = 0.25
    }

    private val dt = 1.0 / sampleRate
    private val fade = 1 - exp(-dt / FADE_S)
    private var gain = 0.0
    private var step = 0
    private var inStep = 0.0
    private var sinceNote = 0.0
    private var melodyPhase = 0.0
    private var bassPhase = 0.0
    private var kickPhase = 0.0

    /** The next sample, about -0.2..0.2. */
    fun next(on: Boolean): Double {
        gain += ((if (on) 1.0 else 0.0) - gain) * fade
        if (!on && gain < SILENT) return 0.0
        val sample = melody() + bass() + drums()
        inStep += dt
        sinceNote += dt
        if (inStep >= RetroTune.STEP_S) {
            inStep -= RetroTune.STEP_S
            step = (step + 1) % RetroTune.melody.size
            if (RetroTune.starts[step]) sinceNote = 0.0
        }
        return sample * gain
    }

    private fun melody(): Double {
        val hz = RetroTune.melody[step]
        if (hz == 0.0) return 0.0
        melodyPhase = (melodyPhase + hz * dt) % 1.0
        return MELODY_GAIN * attack(sinceNote) * exp(-sinceNote * 2.2) * if (melodyPhase < PULSE) 1.0 else -1.0
    }

    private fun bass(): Double {
        bassPhase = (bassPhase + RetroTune.bass[step] * dt) % 1.0
        val triangle = if (bassPhase < 0.5) 4 * bassPhase - 1 else 3 - 4 * bassPhase
        return BASS_GAIN * attack(inStep) * exp(-inStep * 5) * triangle
    }

    /** Kick on the first and third beat, hi-hat between the beats. */
    private fun drums(): Double = when (step % 4) {
        0 -> {
            kickPhase = if (inStep == 0.0) 0.0 else (kickPhase + (45 + 90 * exp(-inStep * 30)) * dt) % 1.0
            KICK_GAIN * attack(inStep) * exp(-inStep * 18) * sin(2 * PI * kickPhase)
        }
        1, 3 -> HAT_GAIN * exp(-inStep * 60) * (Random.nextDouble() * 2 - 1)
        else -> 0.0
    }

    /** A few milliseconds of rise, so notes don't click. */
    private fun attack(t: Double) = minOf(1.0, t / 0.004)
}
