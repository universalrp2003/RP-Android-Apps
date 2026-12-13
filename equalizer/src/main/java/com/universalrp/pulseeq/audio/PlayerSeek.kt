package com.universalrp.pulseeq.audio

/**
 * The arithmetic behind the player's seek slider, kept free of Android classes so it can be
 * unit-tested on the JVM.
 */
object PlayerSeek {

    /**
     * The time a seek may really jump to, or -1 when the song's length is unknown and a seek
     * would be a guess.
     */
    fun clampTarget(targetMs: Long, durationMs: Long): Long =
        if (durationMs <= 0L) -1L else targetMs.coerceIn(0L, durationMs)

    /**
     * Where the extractor actually landed. It snaps to a sync sample, so this can differ a
     * little from the request; a negative sample time means it ran past the last sample.
     */
    fun landedMs(sampleTimeUs: Long, requestedMs: Long): Long =
        if (sampleTimeUs >= 0L) sampleTimeUs / 1000L else requestedMs.coerceAtLeast(0L)

    /** Song time after [frames] more frames have been played from [baseMs]. */
    fun positionMs(baseMs: Long, frames: Long, sampleRate: Int): Long =
        if (sampleRate > 0) baseMs + frames.coerceAtLeast(0L) * 1000L / sampleRate else baseMs
}
