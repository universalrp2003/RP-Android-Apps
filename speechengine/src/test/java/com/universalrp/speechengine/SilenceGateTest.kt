package com.universalrp.speechengine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SilenceGateTest {
    @Test fun waitsForSpeechAndRestartsAfterAnotherWord() {
        val gate = SilenceGate(true)
        assertFalse(gate.finished(32_000, 0))
        assertFalse(gate.finished(33_600, 700))
        assertFalse(gate.finished(56_000, 0))
        assertFalse(gate.finished(57_600, 900))
        assertFalse(gate.finished(81_599, 600))
        assertTrue(gate.finished(81_600, 0))
    }

    @Test fun manualModeDoesNotStopOnQuiet() {
        val gate = SilenceGate(false)
        assertFalse(gate.finished(1600, 900))
        assertFalse(gate.finished(128_000, 0))
    }
}
