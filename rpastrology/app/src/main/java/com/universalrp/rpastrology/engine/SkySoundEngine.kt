package com.universalrp.rpastrology.engine

import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import com.universalrp.rpastrology.engine.SkyProjectionEngine.SkyState
import com.universalrp.rpastrology.kp.Graha
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Procedural, fully offline Sky Soundscape (owner 0.8.20).
 *
 * Zero bundled assets and zero new permissions: every sample is computed
 * from maths at 22050 Hz, 16-bit mono PCM, then streamed to a plain
 * [AudioTrack] on a worker thread. The synthesis ([SkySoundSynth]) is a
 * pure function of the sample index, so it is deterministic and unit
 * tested without an audio device.
 *
 * Ambient layer by [SkyState]:
 *  - DAY: breeze plus a Tanpura-style Sa–Pa drone (130.81 Hz + 196.00 Hz).
 *  - CIVIL / NAUTICAL twilight: softer breeze plus a warm fifth shimmer.
 *  - NIGHT: deep cosmic hum (98 Hz + 147 Hz) with a slow LFO.
 *
 * Sound is OFF by default. It is never played in the background: the
 * owner calls [stop] on ON_PAUSE / ON_STOP and [release] when disposed.
 */
class SkySoundEngine {

    private val lock = Any()
    @Volatile private var mode: SkyState = SkyState.DAY
    private var track: AudioTrack? = null
    private var worker: Thread? = null
    @Volatile private var running = false
    private var pendingChime: FloatArray? = null
    private var chimeCursor = 0

    val isRunning: Boolean get() = running

    /** Starts the ambient loop for [initial]. Idempotent. */
    fun start(initial: SkyState) {
        synchronized(lock) {
            mode = initial
            if (running) return
            val minBytes = AudioTrack.getMinBufferSize(
                SkySoundSynth.SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBytes <= 0) return
            val bufBytes = max(minBytes, SkySoundSynth.SAMPLE_RATE) // at least 0.5 s
            val t = runCatching {
                AudioTrack(
                    AudioManager.STREAM_MUSIC, SkySoundSynth.SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    bufBytes, AudioTrack.MODE_STREAM
                )
            }.getOrNull() ?: return
            if (t.state != AudioTrack.STATE_INITIALIZED) {
                t.release()
                return
            }
            track = t
            running = true
            t.play()
            val th = Thread({ runLoop() }, "sky-soundscape")
            th.isDaemon = true
            worker = th
            th.start()
        }
    }

    /** Switches the ambient layer; takes effect on the next chunk. */
    fun setMode(state: SkyState) {
        mode = state
    }

    /** Queues a 350 ms chime for [graha] (null = Lagna) on the live stream. */
    fun playGrahaChime(graha: Graha?) {
        if (!running) return
        val wave = SkySoundSynth.chimeWave(graha)
        synchronized(lock) {
            pendingChime = wave
            chimeCursor = 0
        }
    }

    /** Stops playback, joins the worker and releases the AudioTrack. Idempotent. */
    fun stop() {
        var th: Thread? = null
        synchronized(lock) {
            if (!running && track == null) return
            running = false
            // Unblocks a pending write() so the worker can exit promptly.
            runCatching { track?.stop() }
            th = worker
            worker = null
        }
        if (th != null && th !== Thread.currentThread()) {
            runCatching { th.join(1000) }
        }
        // Worker releases on exit; release here too if it never started.
        synchronized(lock) {
            track?.let { runCatching { it.release() } }
            track = null
            pendingChime = null
        }
    }

    /** Alias for [stop], named for the owner's lifecycle contract. */
    fun release() = stop()

    private fun runLoop() {
        var sample = 0L
        val chunk = SkySoundSynth.CHUNK_FRAMES
        try {
            while (running) {
                val frames = FloatArray(chunk)
                val m = mode
                for (i in 0 until chunk) {
                    frames[i] = SkySoundSynth.ambientSample(m, sample + i)
                }
                synchronized(lock) {
                    val c = pendingChime
                    if (c != null) {
                        var k = 0
                        while (k < chunk && chimeCursor < c.size) {
                            frames[k] += c[chimeCursor] * CHIME_GAIN
                            chimeCursor++
                            k++
                        }
                        if (chimeCursor >= c.size) {
                            pendingChime = null
                            chimeCursor = 0
                        }
                    }
                }
                val pcm = SkySoundSynth.toPcm(frames)
                val t = track ?: break
                val written = t.write(pcm, 0, pcm.size)
                if (written < 0) break
                sample += chunk
            }
        } finally {
            synchronized(lock) {
                running = false
                track?.let { runCatching { it.release() } }
                track = null
            }
        }
    }

    private companion object {
        const val CHIME_GAIN = 0.5f
    }
}

/** Pure, allocation-light PCM synthesis shared by the engine and its tests. */
object SkySoundSynth {
    const val SAMPLE_RATE = 22050
    /** 0.1 s chunks: low latency for state changes and chimes. */
    const val CHUNK_FRAMES = 2205
    const val CHIME_SECONDS = 0.35

    /** Sa–Re–Ga–Ma–Pa–Dha–Ni just intonation-ish equal-tempered scale, Sa = 261.63 Hz. */
    private const val SA = 261.63

    /** Chime pitch per graha; null = Lagna, sounded on the low Sa. */
    fun chimeFrequencyHz(graha: Graha?): Double = when (graha) {
        null -> SA / 2.0
        Graha.SUN -> SA
        Graha.MOON -> SA * 9.0 / 8.0
        Graha.MARS -> SA * 5.0 / 4.0
        Graha.MERCURY -> SA * 4.0 / 3.0
        Graha.JUPITER -> SA * 3.0 / 2.0
        Graha.VENUS -> SA * 5.0 / 3.0
        Graha.SATURN -> SA * 15.0 / 8.0
        Graha.RAHU -> SA * 2.0
        Graha.KETU -> SA * 2.0 * 9.0 / 8.0
        Graha.URANUS -> SA * 2.0 * 5.0 / 4.0
        Graha.NEPTUNE -> SA * 2.0 * 4.0 / 3.0
        Graha.PLUTO -> SA * 2.0 * 3.0 / 2.0
    }

    /** One 350 ms decaying bell: fundamental, octave and fifth overtones. */
    fun chimeWave(graha: Graha?): FloatArray {
        val f = chimeFrequencyHz(graha)
        val n = (SAMPLE_RATE * CHIME_SECONDS).toInt()
        val out = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 9.0) * min(1.0, t / 0.005)
            val v = sin(2 * PI * f * t) +
                0.30 * sin(2 * PI * 2.0 * f * t) +
                0.12 * sin(2 * PI * 3.0 * f * t)
            out[i] = (env * v * 0.35).toFloat()
        }
        return out
    }

    /**
     * One ambient sample at [index] for [state]. Stateless, so the output
     * is continuous across chunks. Always within [-1, 1].
     */
    fun ambientSample(state: SkyState, index: Long): Float {
        val t = index.toDouble() / SAMPLE_RATE
        val v = when (state) {
            SkyState.DAY -> breeze(t, 0.05) +
                0.12 * sin(2 * PI * 130.81 * t) +
                0.12 * sin(2 * PI * 196.00 * t)
            SkyState.CIVIL_TWILIGHT, SkyState.NAUTICAL_TWILIGHT -> {
                val trem = 0.75 + 0.25 * sin(2 * PI * 0.2 * t)
                breeze(t, 0.03) +
                    trem * (0.06 * sin(2 * PI * 196.00 * t) + 0.05 * sin(2 * PI * 293.66 * t))
            }
            SkyState.NIGHT -> {
                val lfo = 0.8 + 0.2 * sin(2 * PI * 0.05 * t)
                lfo * (0.10 * sin(2 * PI * 98.0 * t) + 0.08 * sin(2 * PI * 147.0 * t))
            }
        }
        return v.coerceIn(-1.0, 1.0).toFloat()
    }

    /** Smooth, stateless breeze: two value-noise octaves under a slow swell. */
    private fun breeze(t: Double, level: Double): Double {
        val swell = 0.6 + 0.4 * sin(2 * PI * 0.07 * t)
        return level * swell * (0.6 * valueNoise(t * 0.5) + 0.4 * valueNoise(t * 3.1))
    }

    private fun valueNoise(x: Double): Double {
        val k = floor(x)
        val f = x - k
        val s = f * f * (3.0 - 2.0 * f)
        return hash(k) + (hash(k + 1.0) - hash(k)) * s
    }

    private fun hash(k: Double): Double {
        val v = sin(k * 12.9898 + 78.233) * 43758.5453
        return (v - floor(v)) * 2.0 - 1.0
    }

    /** Float [-1, 1] samples to clamped 16-bit little-endian-native PCM. */
    fun toPcm(samples: FloatArray): ShortArray = ShortArray(samples.size) { i ->
        (samples[i].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
    }
}
