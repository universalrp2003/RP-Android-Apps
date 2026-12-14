package com.universalrp.pulseeq.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** One sound range of the "This song's sound" card, and the faders (band indices) it covers. */
class ToneRange(val name: String, val firstBand: Int, val lastBand: Int) {
    /** The fader labels this range covers, for example "63–180". */
    val faders: String get() = Bands.label(firstBand) + "–" + Bands.label(lastBand)
}

/**
 * What was measured in the song so far. [levelsDb] has one entry per [SongTone.RANGES] entry:
 * 0 for the strongest range and negative numbers for the others, or NaN for a range the song's
 * sample rate cannot carry.
 */
class ToneSnapshot(
    val levelsDb: FloatArray,
    val strongest: Int,
    val weakest: Int,
    val windows: Int,
)

/**
 * Measures which sound ranges are strong and weak in the song that is playing.
 *
 * This replaces the old LED spectrum, which filtered every sample twenty times and redrew the
 * screen on every frame. Here the audio thread only copies one short piece of the song (about a
 * sixth of a second) once per second of music and runs one FFT on it. The result is an average
 * over the song so far, so it is a steady description of the song, not a moving display.
 *
 * The song is measured before the equalizer touches it, so the numbers describe the file itself.
 * Levels are per half-octave band: pink noise reads flat across all ranges.
 *
 * No Android classes, so it is unit-tested on the JVM.
 */
class SongTone {

    private val window = FloatArray(SIZE)
    private val re = FloatArray(SIZE)
    private val im = FloatArray(SIZE)
    private val hann = FloatArray(SIZE) { n -> (0.5 - 0.5 * cos(2.0 * PI * n / SIZE)).toFloat() }
    private val cosTable = FloatArray(SIZE / 2) { k -> cos(2.0 * PI * k / SIZE).toFloat() }
    private val sinTable = FloatArray(SIZE / 2) { k -> sin(2.0 * PI * k / SIZE).toFloat() }
    private val reversed = IntArray(SIZE)

    /** Range index of every FFT bin, or -1 for a bin outside the 20 bands. */
    private val binRange = IntArray(SIZE / 2)

    /** How many of a range's bands the sample rate can carry; 0 means the range is not measured. */
    private val bandsIn = IntArray(RANGES.size)
    private val energy = DoubleArray(RANGES.size)

    private var sampleRate = 48000
    private var filled = 0
    private var skip = 0
    private var windows = 0

    /** Read by the UI; replaced as a whole once per measured piece. Null until there is enough music. */
    @Volatile
    var snapshot: ToneSnapshot? = null
        private set

    init {
        var bits = 0
        while ((1 shl bits) < SIZE) bits++
        for (n in 0 until SIZE) {
            var r = 0
            var v = n
            for (b in 0 until bits) {
                r = (r shl 1) or (v and 1)
                v = v shr 1
            }
            reversed[n] = r
        }
        start(48000)
    }

    /** A new song (or a new sample rate): forget the old measurement and start again. */
    @Synchronized
    fun start(sampleRateHz: Int) {
        sampleRate = sampleRateHz.coerceAtLeast(8000)
        filled = 0
        skip = 0
        windows = 0
        java.util.Arrays.fill(energy, 0.0)
        snapshot = null

        val bandCount = Bands.COUNT
        val edges = FloatArray(bandCount + 1)
        val quarterOctave = 2.0.pow(0.25).toFloat()
        edges[0] = Bands.FREQ[0] / quarterOctave
        for (k in 0 until bandCount - 1) edges[k + 1] = sqrt(Bands.FREQ[k] * Bands.FREQ[k + 1])
        edges[bandCount] = Bands.FREQ[bandCount - 1] * quarterOctave

        for (b in 0 until SIZE / 2) {
            val f = b.toFloat() * sampleRate / SIZE
            var range = -1
            for (k in 0 until bandCount) {
                if (f >= edges[k] && f < edges[k + 1]) {
                    range = rangeOfBand(k)
                    break
                }
            }
            binRange[b] = range
        }
        for (i in RANGES.indices) {
            var count = 0
            for (k in RANGES[i].firstBand..RANGES[i].lastBand) {
                if (Bands.FREQ[k] < sampleRate * 0.45f) count++
            }
            bandsIn[i] = count
        }
    }

    /** Nothing is loaded any more: the card goes back to its empty state. */
    @Synchronized
    fun clear() {
        filled = 0
        skip = 0
        windows = 0
        java.util.Arrays.fill(energy, 0.0)
        snapshot = null
    }

    /**
     * Takes interleaved stereo samples from the audio thread. Most calls only count frames; one
     * piece of [SIZE] frames per second of music is copied and measured.
     */
    @Synchronized
    fun feed(stereo: FloatArray, frames: Int) {
        var left = frames.coerceAtMost(stereo.size / 2)
        var frame = 0
        while (left > 0) {
            if (skip > 0) {
                val pass = if (skip < left) skip else left
                skip -= pass
                frame += pass
                left -= pass
                continue
            }
            val room = SIZE - filled
            val take = if (room < left) room else left
            var s = frame * 2
            for (n in 0 until take) {
                window[filled + n] = 0.5f * (stereo[s] + stereo[s + 1])
                s += 2
            }
            filled += take
            frame += take
            left -= take
            if (filled == SIZE) {
                measure()
                filled = 0
                skip = (sampleRate - SIZE).coerceAtLeast(0)
            }
        }
    }

    private fun measure() {
        var total = 0f
        for (n in 0 until SIZE) {
            val v = window[n] * hann[n]
            re[reversed[n]] = v
            total += v * v
        }
        java.util.Arrays.fill(im, 0f)
        // Digital silence says nothing about the song; it is not counted as a measured piece.
        if (total < SILENCE) return

        var len = 2
        while (len <= SIZE) {
            val half = len / 2
            val step = SIZE / len
            var block = 0
            while (block < SIZE) {
                var k = 0
                for (j in 0 until half) {
                    val wr = cosTable[k]
                    val wi = -sinTable[k]
                    val a = block + j
                    val b = a + half
                    val xr = re[b] * wr - im[b] * wi
                    val xi = re[b] * wi + im[b] * wr
                    re[b] = re[a] - xr
                    im[b] = im[a] - xi
                    re[a] += xr
                    im[a] += xi
                    k += step
                }
                block += len
            }
            len = len shl 1
        }

        for (b in 1 until SIZE / 2) {
            val range = binRange[b]
            if (range >= 0) energy[range] += (re[b] * re[b] + im[b] * im[b]).toDouble()
        }
        windows++
        if (windows >= MIN_WINDOWS) publish()
    }

    private fun publish() {
        val levels = FloatArray(RANGES.size)
        var max = Float.NEGATIVE_INFINITY
        var min = Float.POSITIVE_INFINITY
        var strongest = -1
        var weakest = -1
        for (i in RANGES.indices) {
            if (bandsIn[i] == 0) {
                levels[i] = Float.NaN
                continue
            }
            val db = (10.0 * log10(energy[i] / bandsIn[i] + 1e-12)).toFloat()
            levels[i] = db
            if (db > max) {
                max = db
                strongest = i
            }
            if (db < min) {
                min = db
                weakest = i
            }
        }
        if (strongest < 0) return
        for (i in levels.indices) {
            if (!levels[i].isNaN()) levels[i] = (levels[i] - max).coerceAtLeast(FLOOR_DB)
        }
        snapshot = ToneSnapshot(levels, strongest, weakest, windows)
    }

    companion object {
        /** Frames in one measured piece: 8192 gives about 6 Hz per bin at 48 kHz, enough for deep bass. */
        const val SIZE = 8192

        /** Pieces needed before anything is shown, so one loud moment does not speak for the song. */
        const val MIN_WINDOWS = 3

        /** Levels are not shown below this; the bar is simply empty there. */
        const val FLOOR_DB = -60f

        private const val SILENCE = 1e-4f

        /** The six ranges, low to high. Together they cover all 20 faders exactly once. */
        val RANGES: List<ToneRange> = listOf(
            ToneRange("Deep bass", 0, 1),
            ToneRange("Bass", 2, 5),
            ToneRange("Low middle", 6, 8),
            ToneRange("Middle", 9, 12),
            ToneRange("Upper middle", 13, 15),
            ToneRange("Treble", 16, 19),
        )

        fun rangeOfBand(band: Int): Int {
            for (i in RANGES.indices) {
                if (band >= RANGES[i].firstBand && band <= RANGES[i].lastBand) return i
            }
            return -1
        }
    }
}
