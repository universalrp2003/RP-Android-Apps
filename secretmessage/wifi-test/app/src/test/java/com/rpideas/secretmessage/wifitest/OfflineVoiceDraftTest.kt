package com.rpideas.secretmessage.wifitest

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OfflineVoiceDraftTest {
    @get:Rule val temp = TemporaryFolder()
    private class Recorder(override val file: File) : VoiceNoteCapture.Recorder {
        override fun start() { file.writeBytes(byteArrayOf(1, 2, 3)) }
        override fun finish() = Unit
        override fun discard() { check(!file.exists() || file.delete()) }
    }

    @Test fun draftSurvivesBackgroundAndFailedSaveUntilCommitOrExplicitDiscard() {
        var callback: ((Boolean) -> Unit)? = null
        val file = File(temp.root, "draft")
        val draft = OfflineVoiceDraft(AudioUseGate().newLease(), { _, _ -> Recorder(file) }, { _, done -> callback = done; true })
        assertTrue(draft.start(1_000, true, true, true))
        assertTrue(draft.finish(2_000))
        assertTrue(draft.send())
        assertTrue(draft.state.value.sending)
        draft.interruptRecording()
        assertFalse(draft.cancel()) // a save in flight owns the source
        assertTrue(file.exists())
        callback!!(false)
        assertEquals(VoiceNoteCapture.Phase.READY, draft.state.value.phase)
        assertTrue(file.exists())
        assertTrue(draft.state.value.notice!!.contains("retry"))
        assertTrue(draft.send())
        val newCallback = callback!!
        newCallback(true)
        assertEquals(VoiceNoteCapture.Phase.IDLE, draft.state.value.phase)
        assertFalse(file.exists())
        newCallback(false) // duplicate completion cannot undo the committed state
        assertEquals(VoiceNoteCapture.Phase.IDLE, draft.state.value.phase)
    }

    @Test fun pendingSaveRefusalAndForegroundLossDoNotClaimASavedNote() {
        val file = File(temp.root, "draft")
        val draft = OfflineVoiceDraft(AudioUseGate().newLease(), { _, _ -> Recorder(file) }, { _, _ -> false })
        assertFalse(draft.start(1_000, false, true, true))
        assertFalse(draft.start(1_000, true, true, false))
        assertTrue(draft.start(1_000, true, true, true))
        draft.interruptRecording()
        assertFalse(file.exists())
        assertEquals(VoiceNoteCapture.Phase.IDLE, draft.state.value.phase)
        assertTrue(draft.start(2_000, true, true, true))
        assertTrue(draft.finish(3_000))
        assertFalse(draft.send())
        assertTrue(file.exists())
        assertEquals(VoiceNoteCapture.Phase.READY, draft.state.value.phase)
        assertTrue(draft.cancel())
        assertFalse(file.exists())
    }

    @Test fun audioLeaseAndOldCallbacksCannotAffectANewerDraft() {
        val gate = AudioUseGate()
        val call = gate.newLease()
        val callbacks = mutableListOf<(Boolean) -> Unit>()
        val file = File(temp.root, "draft")
        val draft = OfflineVoiceDraft(gate.newLease(), { _, _ -> Recorder(file) }, { _, done -> callbacks.add(done); true })
        assertTrue(call.acquire())
        assertFalse(draft.start(1_000, true, true, true))
        call.release()
        assertTrue(draft.start(1_000, true, true, true)); assertTrue(draft.finish(2_000)); assertTrue(draft.send())
        callbacks[0](true)
        assertTrue(draft.start(3_000, true, true, true)); assertTrue(draft.finish(4_000)); assertTrue(draft.send())
        callbacks[0](false)
        assertTrue(draft.state.value.sending)
        assertTrue(file.exists())
        callbacks[1](true)
        assertFalse(file.exists())
    }
}
