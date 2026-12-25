package com.rushhour.highway.domain.music

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TuneTest {
    private val rate = 22_050

    @Test fun theTuneIsWholeBarsWithBassUnderEveryStep() {
        assertEquals(16 * RetroTune.STEPS_PER_BAR, RetroTune.melody.size)
        assertEquals(RetroTune.melody.size, RetroTune.bass.size)
        assertEquals(RetroTune.melody.size, RetroTune.starts.size)
        assertTrue(RetroTune.melody.all { it == 0.0 || it in 350.0..900.0 }, "clear on a phone speaker")
    }

    @Test fun noteNamesBecomePitches() {
        assertEquals(440.0, RetroTune.hz("A4"), 0.01)
        assertEquals(261.63, RetroTune.hz("C4"), 0.01)
        assertEquals(415.30, RetroTune.hz("G#4"), 0.01)
    }

    @Test fun wholeLoopIsAudibleButStaysQuiet() {
        val p = TunePlayer(rate)
        val samples = List((RetroTune.melody.size * RetroTune.STEP_S * rate * 1.1).toInt()) { abs(p.next(on = true)) }
        assertTrue(samples.max() in 0.08..0.2, "peak ${samples.max()}")
        for (second in samples.drop(rate).chunked(rate)) assertTrue(second.max() > 0.02, "no gaps")
    }

    @Test fun switchedOffItFadesToSilence() {
        val p = TunePlayer(rate)
        repeat(rate) { p.next(on = true) }
        assertTrue(p.next(on = false) != 0.0 || p.next(on = false) != 0.0, "no hard cut")
        repeat(rate * 3) { p.next(on = false) }
        assertEquals(0.0, p.next(on = false))
    }
}
