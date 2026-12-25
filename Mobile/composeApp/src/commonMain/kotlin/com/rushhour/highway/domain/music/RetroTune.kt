package com.rushhour.highway.domain.music

import kotlin.math.pow

/**
 * The game's own chiptune loop: 16 bars of 8 steps in A minor. One line per bar; a note such as "A4" or "G#4",
 * "." holds the note before it and "-" is silence.
 */
object RetroTune {
    /** 150 beats a minute, two steps a beat. */
    const val STEP_S = 0.2
    const val STEPS_PER_BAR = 8

    private const val MELODY = """
        A4 . C5 . E5 . D5 C5
        A4 . C5 . A4 . G4 .
        G4 . C5 . E5 . G5 E5
        D5 . . . B4 . D5 .
        A4 . C5 . E5 . D5 C5
        F5 . E5 . C5 . A4 .
        G4 . C5 . E5 . D5 C5
        D5 . B4 . A4 . . -
        F5 . E5 . C5 . A4 .
        G5 . F5 . D5 . B4 .
        E5 . C5 . A4 . C5 .
        E5 . . . . . - -
        F5 . E5 . C5 . F5 .
        G5 . A5 . G5 . D5 .
        E5 . . . G5 . E5 .
        E5 . B4 . G#4 . B4 .
    """

    /** Lowest note of each bar's chord; the bass jumps between it and its octave. */
    private const val ROOTS = "A2 F2 C3 G2 A2 F2 C3 G2 F2 G2 A2 A2 F2 G2 C3 E2"

    /** Per step: the pitch in Hz, 0 for silence. */
    val melody: DoubleArray
    /** Per step: true where a new note starts. */
    val starts: BooleanArray
    val bass: DoubleArray

    init {
        val steps = MELODY.split(' ', '\n').filter { it.isNotBlank() }
        melody = DoubleArray(steps.size)
        steps.forEachIndexed { i, s -> melody[i] = when (s) { "." -> melody[i - 1]; "-" -> 0.0; else -> hz(s) } }
        starts = BooleanArray(steps.size) { steps[it] != "." && steps[it] != "-" }
        bass = ROOTS.split(' ').flatMap { root -> List(STEPS_PER_BAR) { hz(root) * if (it % 4 == 2) 2 else 1 } }.toDoubleArray()
    }

    /** Pitch of a note name, with A4 = 440 Hz. */
    fun hz(note: String): Double {
        val semitone = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B").indexOf(note.dropLast(1))
        require(semitone >= 0) { note }
        return 440.0 * 2.0.pow((note.last().digitToInt() - 4) + (semitone - 9) / 12.0)
    }
}
