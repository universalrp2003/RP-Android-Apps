package com.universalrp.vocalremover.audio

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.pow

class WavPlaybackControllerTest {
    @Test
    fun playbackStateDefaultsMatchSpec() {
        val defaults = WavPlaybackState()
        assertEquals(WavPlaybackStatus.STOPPED, defaults.status)
        assertEquals(0, defaults.positionMs)
        assertEquals(0, defaults.durationMs)
        assertEquals(1.0f, defaults.speed, 1e-6f)
        assertEquals(0, defaults.pitchSemitones)
    }

    @Test
    fun pitchRatioFollowsTwelveToneEqualTemperamentWithinBounds() {
        assertEquals(1.0f, WavPlaybackController.semitonesToPitchRatio(0), 1e-6f)
        assertEquals(2.0.pow(2.0 / 12.0).toFloat(), WavPlaybackController.semitonesToPitchRatio(2), 1e-6f)
        assertEquals(2.0.pow(-3.0 / 12.0).toFloat(), WavPlaybackController.semitonesToPitchRatio(-3), 1e-6f)
        assertEquals(2.0.pow(4.0 / 12.0).toFloat(), WavPlaybackController.semitonesToPitchRatio(9), 1e-6f)
        assertEquals(2.0.pow(-4.0 / 12.0).toFloat(), WavPlaybackController.semitonesToPitchRatio(-10), 1e-6f)
    }

    @Test
    fun speedClampsSafelyToRange() {
        assertEquals(WavPlaybackController.MIN_SPEED, WavPlaybackController.clampSpeed(0.4f), 1e-6f)
        assertEquals(WavPlaybackController.MAX_SPEED, WavPlaybackController.clampSpeed(1.8f), 1e-6f)
        assertEquals(1.1f, WavPlaybackController.clampSpeed(1.1f), 1e-6f)
        assertEquals(1.0f, WavPlaybackController.clampSpeed(Float.NaN), 1e-6f)
    }

    @Test
    fun durationFormattingProducesMmSs() {
        assertEquals("00:00", WavPlaybackController.formatDurationMs(-500))
        assertEquals("00:00", WavPlaybackController.formatDurationMs(0))
        assertEquals("00:09", WavPlaybackController.formatDurationMs(9_900))
        assertEquals("03:45", WavPlaybackController.formatDurationMs(225_000))
    }
}
