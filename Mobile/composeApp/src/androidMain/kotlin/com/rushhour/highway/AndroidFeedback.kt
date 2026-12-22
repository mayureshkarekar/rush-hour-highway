package com.rushhour.highway

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.rushhour.highway.domain.port.GameAudio
import com.rushhour.highway.domain.port.HapticPattern
import com.rushhour.highway.domain.port.Haptics
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real-time synth that recreates the web AudioSystem (GAME_SPEC §10):
 * sawtooth engine, triangle nitro, and one-shot crash / heal / game-over tones.
 */
class AndroidSynth : GameAudio {
    private companion object {
        // Engine: a soft hum (sine + two quieter harmonics) with a gentle pulse, instead of the
        // buzzy saw/square. Pitch stays high enough for phone speakers.
        const val ENGINE_BASE_HZ = 70.0
        const val ENGINE_HZ_PER_SPEED = 9.0
        const val ENGINE_GAIN = 0.07
        /** How much the tone pulses (0 = steady); the pulse runs at a quarter of the pitch. */
        const val ENGINE_PULSE_DEPTH = 0.3
        // Nitro: smooth higher whoosh instead of a randomly jumping triangle (that crackled).
        const val NITRO_GAIN = 0.05
        const val NITRO_HZ_OVER_ENGINE = 2.0
        // Siren: two soft alternating tones ("nee-naw"), quiet enough to sit under the other sounds.
        const val SIREN_GAIN = 0.05
        const val SIREN_LOW_HZ = 620.0
        const val SIREN_HIGH_HZ = 830.0
        const val SIREN_TONE_S = 0.45
    }

    private val sampleRate = 22_050
    @Volatile private var running = false
    private var thread: Thread? = null

    @Volatile private var enabled = true
    @Volatile private var muted = true
    @Volatile private var engineTargetFreq = ENGINE_BASE_HZ
    @Volatile private var nitroOn = false
    @Volatile private var sirenOn = false

    private class Voice(
        val wave: Int, // 0 saw, 1 sine, 2 square, 3 noise
        val f0: Double, val f1: Double, val dur: Double,
        val g0: Double, val g1: Double, var delay: Double,
    ) { var t = 0.0; var phase = 0.0 }

    private val pending = java.util.concurrent.ConcurrentLinkedQueue<Voice>()

    fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "rush-hour-synth").apply { isDaemon = true; start() }
    }

    fun stop() {
        running = false
        thread?.join(300)
        thread = null
    }

    override fun setEngine(speed: Float, nitro: Boolean) {
        engineTargetFreq = ENGINE_BASE_HZ + speed * ENGINE_HZ_PER_SPEED
        nitroOn = nitro
    }
    override fun setSiren(on: Boolean) { sirenOn = on }
    override fun setMuted(muted: Boolean) { this.muted = muted }
    override fun setEnabled(enabled: Boolean) { this.enabled = enabled }

    override fun crash() = play(Voice(0, 120.0, 10.0, 0.45, 0.3, 0.01, 0.0))
    override fun heal() = play(Voice(1, 400.0, 800.0, 0.3, 0.2, 0.01, 0.0))
    override fun alert() {
        play(Voice(2, 880.0, 880.0, 0.08, 0.12, 0.01, 0.0))
        play(Voice(2, 880.0, 880.0, 0.08, 0.12, 0.01, 0.14))
    }

    override fun gameOver() {
        listOf(150.0, 120.0, 90.0, 70.0).forEachIndexed { i, f -> play(Voice(2, f, f, 0.18, 0.15, 0.01, i * 0.2)) }
    }

    private fun play(v: Voice) { if (enabled) pending.add(v) }

    private fun loop() {
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(sampleRate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(minBuf, 2048))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track.play()

        val frames = 512
        val buf = ShortArray(frames)
        val dt = 1.0 / sampleRate
        var engineFreq = 40.0; var enginePhase = 0.0; var engineGain = 0.0
        var nitroPhase = 0.0; var nitroGain = 0.0; var nitroFreq = 160.0; var pulsePhase = 0.0
        var sirenPhase = 0.0; var sirenGain = 0.0; var sirenFreq = SIREN_LOW_HZ; var sirenTime = 0.0
        val voices = ArrayList<Voice>()
        // One-pole smoothing equivalent to WebAudio setTargetAtTime.
        val kFreq = 1 - exp(-dt / 0.1)
        val kGain = 1 - exp(-dt / 0.1)
        val kNitro = 1 - exp(-dt / 0.05)

        while (running) {
            while (true) voices.add(pending.poll() ?: break)
            val loopOn = enabled && !muted
            val engineTarget = if (loopOn) ENGINE_GAIN else 0.0
            val nitroTarget = if (loopOn && nitroOn) NITRO_GAIN else 0.0
            val sirenTarget = if (loopOn && sirenOn) SIREN_GAIN else 0.0
            for (i in 0 until frames) {
                engineFreq += (engineTargetFreq - engineFreq) * kFreq
                engineGain += (engineTarget - engineGain) * kGain
                nitroGain += (nitroTarget - nitroGain) * (if (nitroTarget > nitroGain) kNitro else kGain)

                enginePhase = (enginePhase + engineFreq * dt) % 1.0
                pulsePhase = (pulsePhase + engineFreq / 4 * dt) % 1.0
                nitroFreq = engineFreq * NITRO_HZ_OVER_ENGINE
                nitroPhase = (nitroPhase + nitroFreq * dt) % 1.0
                val a = 2 * PI * enginePhase
                val hum = (sin(a) + 0.5 * sin(2 * a) + 0.25 * sin(3 * a)) / 1.75
                val pulse = 1 - ENGINE_PULSE_DEPTH + ENGINE_PULSE_DEPTH * sin(2 * PI * pulsePhase)
                var s = hum * pulse * engineGain
                s += sin(2 * PI * nitroPhase) * nitroGain

                sirenTime = (sirenTime + dt) % (2 * SIREN_TONE_S)
                val sirenTone = if (sirenTime < SIREN_TONE_S) SIREN_LOW_HZ else SIREN_HIGH_HZ
                sirenFreq += (sirenTone - sirenFreq) * kNitro * 4 // glide, so the change doesn't click
                sirenGain += (sirenTarget - sirenGain) * kGain
                sirenPhase = (sirenPhase + sirenFreq * dt) % 1.0
                s += (sin(2 * PI * sirenPhase) + 0.3 * sin(6 * PI * sirenPhase)) / 1.3 * sirenGain

                val it = voices.iterator()
                while (it.hasNext()) {
                    val v = it.next()
                    if (v.delay > 0) { v.delay -= dt; continue }
                    val p = (v.t / v.dur).coerceIn(0.0, 1.0)
                    val f = v.f0 * (v.f1 / v.f0).pow(p)
                    val g = v.g0 * (v.g1 / v.g0).pow(p)
                    v.phase = (v.phase + f * dt) % 1.0
                    s += g * when (v.wave) {
                        0 -> 2 * v.phase - 1
                        1 -> sin(2 * PI * v.phase)
                        3 -> Random.nextDouble() * 2 - 1
                        else -> if (v.phase < 0.5) 1.0 else -1.0
                    }
                    v.t += dt
                    if (v.t >= v.dur) it.remove()
                }
                buf[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.9).toInt().toShort()
            }
            track.write(buf, 0, frames)
        }
        track.stop()
        track.release()
    }
}

class AndroidHaptics(context: Context) : Haptics {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    override fun play(pattern: HapticPattern) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        // Web pattern = on, off, on…; Android waveform = off, on, off, on…
        val timings = longArrayOf(0L) + pattern.timingsMs
        try {
            when {
                // Media usage: follows the phone's "media vibration" setting instead of ringer/touch settings.
                Build.VERSION.SDK_INT >= 33 -> v.vibrate(
                    VibrationEffect.createWaveform(timings, -1),
                    VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA),
                )
                Build.VERSION.SDK_INT >= 26 -> v.vibrate(
                    VibrationEffect.createWaveform(timings, -1),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build(),
                )
                else -> @Suppress("DEPRECATION") v.vibrate(timings, -1)
            }
        } catch (_: Exception) {
        }
    }
}
