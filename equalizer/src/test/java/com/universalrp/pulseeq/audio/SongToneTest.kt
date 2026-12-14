package com.universalrp.pulseeq.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SongToneTest {

    @Test fun rangesCoverAllTwentyFadersExactlyOnce() {
        val seen = IntArray(Bands.COUNT)
        for (range in SongTone.RANGES) {
            for (band in range.firstBand..range.lastBand) seen[band]++
        }
        assertTrue(seen.all { it == 1 })
        for (band in 0 until Bands.COUNT) {
            val range = SongTone.RANGES[SongTone.rangeOfBand(band)]
            assertTrue(band >= range.firstBand && band <= range.lastBand)
        }
        assertEquals(-1, SongTone.rangeOfBand(Bands.COUNT))
        assertEquals("63–180", SongTone.RANGES[1].faders)
    }

    @Test fun aMiddleToneIsReportedAsTheMiddleRange() {
        val tone = SongTone()
        tone.start(44_100)
        play(tone, 44_100, seconds = 6f) { t -> 0.5 * sin(2.0 * PI * 1_000.0 * t) }

        val snapshot = requireNotNull(tone.snapshot)
        assertEquals("Middle", SongTone.RANGES[snapshot.strongest].name)
        assertEquals(0f, snapshot.levelsDb[snapshot.strongest], 0.001f)
        assertEquals(6, snapshot.windows)
        // Every other range is far below the one that holds the tone.
        for (i in snapshot.levelsDb.indices) {
            if (i != snapshot.strongest) assertTrue(snapshot.levelsDb[i] < -30f)
        }
    }

    @Test fun deepBassAndTrebleTonesLandInTheirOwnRanges() {
        val low = SongTone()
        low.start(44_100)
        play(low, 44_100, seconds = 5f) { t -> 0.5 * sin(2.0 * PI * 40.0 * t) }
        assertEquals("Deep bass", SongTone.RANGES[requireNotNull(low.snapshot).strongest].name)

        val high = SongTone()
        high.start(48_000)
        play(high, 48_000, seconds = 5f) { t -> 0.5 * sin(2.0 * PI * 12_000.0 * t) }
        assertEquals("Treble", SongTone.RANGES[requireNotNull(high.snapshot).strongest].name)
    }

    @Test fun aLoudBassWithAQuietHighToneRanksBothCorrectly() {
        val tone = SongTone()
        tone.start(44_100)
        play(tone, 44_100, seconds = 6f) { t ->
            0.5 * sin(2.0 * PI * 80.0 * t) + 0.05 * sin(2.0 * PI * 5_000.0 * t)
        }

        val snapshot = requireNotNull(tone.snapshot)
        assertEquals("Bass", SongTone.RANGES[snapshot.strongest].name)
        val upperMiddle = snapshot.levelsDb[4]
        // The high tone is ten times smaller (20 dB) in one band of a three-band range.
        assertTrue("upper middle was $upperMiddle dB", upperMiddle < -12f && upperMiddle > -26f)
        // Ranges with no tone in them sit well below the quiet tone.
        assertTrue(snapshot.levelsDb[snapshot.weakest] < upperMiddle - 10f)
    }

    @Test fun silenceIsNeverReportedAsASong() {
        val tone = SongTone()
        tone.start(48_000)
        play(tone, 48_000, seconds = 10f) { 0.0 }
        assertNull(tone.snapshot)
    }

    @Test fun nothingIsShownBeforeThreePiecesWereMeasured() {
        val tone = SongTone()
        tone.start(44_100)
        play(tone, 44_100, seconds = 1.5f) { t -> 0.4 * sin(2.0 * PI * 500.0 * t) }
        assertNull(tone.snapshot)

        play(tone, 44_100, seconds = 1f) { t -> 0.4 * sin(2.0 * PI * 500.0 * t) }
        assertEquals(SongTone.MIN_WINDOWS, requireNotNull(tone.snapshot).windows)
    }

    @Test fun aNewSongAndAStopBothForgetTheOldMeasurement() {
        val tone = SongTone()
        tone.start(44_100)
        play(tone, 44_100, seconds = 4f) { t -> 0.4 * sin(2.0 * PI * 500.0 * t) }
        assertNotNull(tone.snapshot)

        tone.start(48_000)
        assertNull(tone.snapshot)

        play(tone, 48_000, seconds = 4f) { t -> 0.4 * sin(2.0 * PI * 9_000.0 * t) }
        assertEquals("Treble", SongTone.RANGES[requireNotNull(tone.snapshot).strongest].name)

        tone.clear()
        assertNull(tone.snapshot)
    }

    @Test fun aRangeTheSampleRateCannotCarryIsNotMeasured() {
        val tone = SongTone()
        tone.start(8_000)
        play(tone, 8_000, seconds = 12f) { t -> 0.4 * sin(2.0 * PI * 500.0 * t) }

        val snapshot = requireNotNull(tone.snapshot)
        assertEquals("Low middle", SongTone.RANGES[snapshot.strongest].name)
        assertTrue(snapshot.levelsDb[5].isNaN())
        assertTrue(snapshot.weakest != 5)
    }

    @Test fun oddBlockSizesAndShortArraysAreSafe() {
        val tone = SongTone()
        tone.start(44_100)
        // A frame count larger than the array really holds must not read past its end.
        tone.feed(FloatArray(10), 4_096)
        tone.feed(FloatArray(0), 0)
        var frame = 0L
        val sizes = intArrayOf(1, 7, 1_153, 4_096, 9_001, 333)
        var turn = 0
        while (frame < 44_100L * 5) {
            val frames = sizes[turn++ % sizes.size]
            val block = FloatArray(frames * 2)
            for (n in 0 until frames) {
                val v = (0.4 * sin(2.0 * PI * 2_000.0 * (frame + n) / 44_100.0)).toFloat()
                block[n * 2] = v
                block[n * 2 + 1] = v
            }
            tone.feed(block, frames)
            frame += frames
        }
        val snapshot = requireNotNull(tone.snapshot)
        assertEquals("Middle", SongTone.RANGES[snapshot.strongest].name)
        assertTrue(snapshot.levelsDb.all { it.isNaN() || (it <= 0f && it >= SongTone.FLOOR_DB) })
    }

    /** Feeds [seconds] of a stereo signal in blocks of 4096 frames, as the player does. */
    private fun play(tone: SongTone, sampleRate: Int, seconds: Float, signal: (Double) -> Double) {
        val totalFrames = (sampleRate * seconds).toInt()
        val block = FloatArray(4_096 * 2)
        var done = 0
        while (done < totalFrames) {
            val frames = minOf(4_096, totalFrames - done)
            for (n in 0 until frames) {
                val v = signal((done + n).toDouble() / sampleRate).toFloat()
                block[n * 2] = v
                block[n * 2 + 1] = v
            }
            tone.feed(block, frames)
            done += frames
        }
    }
}
