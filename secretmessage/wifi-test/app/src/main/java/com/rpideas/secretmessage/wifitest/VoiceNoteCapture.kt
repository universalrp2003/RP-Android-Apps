package com.rpideas.secretmessage.wifitest

import java.io.File

/** One foreground-only voice-note draft, kept private until an explicit send. */
internal class VoiceNoteCapture(private val create: (Long) -> Recorder) : AutoCloseable {
    interface Recorder {
        val file: File
        /** Create a private recording; throw on any failure. */
        fun start()
        /** Finalize the recording; throw if it is unusable. */
        fun finish()
        /** Release the microphone and delete the private draft, including partial output. */
        fun discard()
    }
    enum class Phase { IDLE, RECORDING, READY }
    data class Draft(val file: File, val generation: Long)
    @Volatile var phase = Phase.IDLE
        private set
    @Volatile var cleanupFailed = false
        private set
    private var recorder: Recorder? = null
    private var started = 0L
    private var generation = 0L
    private var closed = false

    /** Caller must recheck all conditions at the moment of user-initiated recording. */
    @Synchronized fun start(now: Long, foreground: Boolean, permission: Boolean, verifiedChat: Boolean, callActive: Boolean): Long? {
        if (closed || cleanupFailed || generation == Long.MAX_VALUE || phase != Phase.IDLE || now < 0 ||
            !foreground || !permission || !verifiedChat || callActive) return null
        generation++
        val id = generation
        val candidate = try { create(id) } catch (_: Exception) { return null }
        recorder = candidate
        started = now
        phase = Phase.RECORDING
        return try {
            candidate.start()
            // A synchronous failure callback is permitted to invalidate this attempt.
            if (phase == Phase.RECORDING && recorder === candidate) id else null
        } catch (_: Exception) {
            discardCurrent()
            null
        }
    }

    /** A stopped draft is retained privately until explicitly sent or discarded. Never sends itself. */
    @Synchronized fun stop(now: Long): Boolean {
        val current = recorder ?: return false
        if (phase != Phase.RECORDING) return false
        val elapsed = if (now >= started) now - started else -1
        if (elapsed < MIN_DURATION_MS || elapsed >= MAX_DURATION_MS) { discardCurrent(); return false }
        return try {
            current.finish()
            if (!current.file.isFile || current.file.length() !in 1..MAX_BYTES) {
                discardCurrent(); false
            } else {
                phase = Phase.READY
                true
            }
        } catch (_: Exception) { discardCurrent(); false }
    }

    /** A stale platform error must not discard a newer recording. */
    @Synchronized fun failed(id: Long) {
        if (id == generation && phase == Phase.RECORDING) discardCurrent()
    }

    /** Notifies the owner before the deadline; an overdue recording is always discarded. */
    @Synchronized fun tick(now: Long) {
        if (phase == Phase.RECORDING && (now < started || now - started >= MAX_DURATION_MS)) discardCurrent()
    }

    /** A draft is available only while ready; the owner must not expose it outside private storage. */
    @Synchronized fun draft(): File? = readyDraft()?.file

    /** A completion callback must identify the exact recording it was started for. */
    @Synchronized fun readyDraft(): Draft? =
        if (phase == Phase.READY) recorder?.file?.let { Draft(it, generation) } else null

    /** Ignore a stale offer callback instead of deleting a later recording or draft. */
    @Synchronized fun discardReady(draft: Draft): Boolean {
        if (readyDraft() != draft) return false
        discardCurrent()
        return true
    }

    /** Leaving the foreground/chat discards even an unsent draft, rather than recording in background. */
    @Synchronized fun cancel() { discardCurrent() }
    @Synchronized override fun close() { closed = true; discardCurrent() }

    private fun discardCurrent() {
        val old = recorder
        recorder = null
        phase = Phase.IDLE
        started = 0L
        if (old != null && runCatching { old.discard() }.isFailure) cleanupFailed = true
    }

    companion object {
        const val MIN_DURATION_MS = 500L

        /**
         * Raised from 60 s when the owner asked for a voice message like WhatsApp's. 5 minutes of
         * 16 kHz mono AAC is roughly 2.4 MB, so the byte cap below is the real limit and the
         * duration cap is what a person actually hits.
         */
        const val MAX_DURATION_MS = 300_000L

        /**
         * 8 MiB covers a full 5-minute note with headroom. This is deliberately separate from
         * [AttachmentReceiveGuard.MAX_BYTES] (64 MiB) so a voice draft cannot crowd out file
         * attachments in the private cache, and so the recorder's platform limit stays far above
         * anything a person will reach.
         */
        const val MAX_BYTES = 8L * 1024 * 1024
    }
}
