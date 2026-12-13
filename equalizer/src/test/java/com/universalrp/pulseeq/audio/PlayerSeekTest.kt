package com.universalrp.pulseeq.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerSeekTest {
    @Test fun targetStaysInsideTheSong() {
        assertEquals(74_000L, PlayerSeek.clampTarget(74_000L, 276_000L))
        assertEquals(0L, PlayerSeek.clampTarget(-5_000L, 276_000L))
        assertEquals(276_000L, PlayerSeek.clampTarget(999_000L, 276_000L))
    }

    @Test fun unknownLengthRefusesTheSeek() {
        assertEquals(-1L, PlayerSeek.clampTarget(10_000L, 0L))
        assertEquals(-1L, PlayerSeek.clampTarget(10_000L, -1L))
    }

    @Test fun landingUsesTheExtractorsRealSampleTime() {
        assertEquals(73_978L, PlayerSeek.landedMs(73_978_666L, 74_000L))
        assertEquals(0L, PlayerSeek.landedMs(0L, 74_000L))
        // Past the last sample the extractor reports -1; fall back to what was asked for.
        assertEquals(276_000L, PlayerSeek.landedMs(-1L, 276_000L))
    }

    @Test fun positionCountsOnFromTheSeekPoint() {
        assertEquals(74_000L, PlayerSeek.positionMs(74_000L, 0L, 44_100))
        assertEquals(75_000L, PlayerSeek.positionMs(74_000L, 44_100L, 44_100))
        assertEquals(74_500L, PlayerSeek.positionMs(74_000L, 24_000L, 48_000))
        // Ten hours at 48 kHz must not overflow.
        assertEquals(36_000_000L, PlayerSeek.positionMs(0L, 36_000L * 48_000L, 48_000))
        assertEquals(74_000L, PlayerSeek.positionMs(74_000L, 1_000L, 0))
    }
}
