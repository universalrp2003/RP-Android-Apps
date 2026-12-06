package com.rpideas.secretmessage.wifitest

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-owned voice draft for one already-verified peer. The UI may disappear or the connection
 * may change while an encrypted snapshot is being written; neither event can delete its source.
 * A failed save retains the exact ready draft for an explicit retry or discard. Only a committed
 * snapshot permits deletion of that draft. The microphone is never kept on in the background.
 */
internal class OfflineVoiceDraft(
    private val lease: AudioUseGate.Lease,
    createRecorder: (Long, (Long) -> Unit) -> VoiceNoteCapture.Recorder,
    private val enqueue: (File, (Boolean) -> Unit) -> Boolean,
) {
    data class State(val phase: VoiceNoteCapture.Phase = VoiceNoteCapture.Phase.IDLE,
                     val sending: Boolean = false, val startedAt: Long = 0L, val notice: String? = null)
    private val capture = VoiceNoteCapture { id -> createRecorder(id, ::failed) }
    private var inFlight: VoiceNoteCapture.Draft? = null
    private val mutable = MutableStateFlow(State())
    val state: StateFlow<State> = mutable.asStateFlow()

    @Synchronized fun start(now: Long, foreground: Boolean, permission: Boolean, verifiedPeer: Boolean): Boolean {
        if (inFlight != null || !foreground || !permission || !verifiedPeer || capture.cleanupFailed || !lease.acquire()) return false
        val id = capture.start(now, foreground, permission, verifiedPeer, callActive = false)
        if (id == null) {
            if (!capture.cleanupFailed) lease.release()
            mutable.value = State(phase = capture.phase, notice = if (capture.cleanupFailed)
                "Could not remove a temporary voice message." else "Recording stopped or failed.")
            return false
        }
        mutable.value = State(phase = capture.phase, startedAt = now)
        return true
    }

    @Synchronized fun finish(now: Long): Boolean {
        if (capture.phase != VoiceNoteCapture.Phase.RECORDING) return false
        val started = mutable.value.startedAt
        val ok = capture.stop(now)
        if (!capture.cleanupFailed) lease.release()
        val notice = if (ok) null else if (capture.cleanupFailed) "Could not remove a temporary voice message."
            else if (now >= started && now - started < VoiceNoteCapture.MIN_DURATION_MS) "Hold to record, then release to send"
            else "Recording stopped or failed."
        mutable.value = State(capture.phase, notice = notice)
        return ok
    }

    /** Accepted is not committed. A callback, even synchronous or duplicated, is generation-bound. */
    @Synchronized fun send(): Boolean {
        val draft = capture.readyDraft() ?: return false
        if (inFlight != null) return false
        inFlight = draft
        mutable.value = State(capture.phase, sending = true, notice = "Saving voice message on this phone…")
        val accepted = try { enqueue(draft.file) { saved -> completed(draft, saved) } } catch (_: Exception) { false }
        if (!accepted && inFlight == draft) completed(draft, false)
        return accepted
    }

    @Synchronized private fun completed(draft: VoiceNoteCapture.Draft, saved: Boolean) {
        if (inFlight != draft) return
        inFlight = null
        if (saved && capture.discardReady(draft)) {
            mutable.value = State(capture.phase, notice = if (capture.cleanupFailed)
                "Could not remove a temporary voice message." else "Voice message saved here and waiting to send.")
        } else {
            // Do not clear a failed draft: it remains available when this chat is reopened.
            mutable.value = State(capture.phase, notice = "Could not save the voice message. Tap Send to retry.")
        }
    }

    /** Cancel an incomplete foreground recording, but not a ready or currently saving draft. */
    @Synchronized fun interruptRecording() {
        if (capture.phase == VoiceNoteCapture.Phase.RECORDING) cancel()
    }

    /** Explicit discard is unavailable while the worker is still reading the draft. */
    @Synchronized fun cancel(): Boolean {
        if (inFlight != null) return false
        capture.cancel()
        if (!capture.cleanupFailed) lease.release()
        mutable.value = State(capture.phase, notice = if (capture.cleanupFailed) "Could not remove a temporary voice message." else null)
        return !capture.cleanupFailed
    }

    @Synchronized private fun failed(id: Long) {
        val before = capture.phase
        capture.failed(id)
        if (before == VoiceNoteCapture.Phase.RECORDING && capture.phase != before) {
            if (!capture.cleanupFailed) lease.release()
            mutable.value = State(capture.phase, notice = if (capture.cleanupFailed)
                "Could not remove a temporary voice message." else "Recording stopped or failed.")
        }
    }
}
