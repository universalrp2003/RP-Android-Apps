package com.rpideas.secretmessage.wifitest

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VoiceNoteCaptureTest {
    @get:Rule val temp = TemporaryFolder()
    private class Fake(override val file: File) : VoiceNoteCapture.Recorder {
        var starts = 0
        var stops = 0
        var discards = 0
        var failStart = false
        var failFinish = false
        var failDelete = false
        var bytes = 10
        override fun start() {
            starts++
            if (failStart) error("start")
            file.writeBytes(ByteArray(bytes))
        }
        override fun finish() { stops++; if (failFinish) error("finish") }
        override fun discard() { discards++; if (failDelete) error("delete"); file.delete() }
    }
    private fun fake() = Fake(File(temp.root, "draft-${System.nanoTime()}"))
    private fun start(c: VoiceNoteCapture, at: Long = 1_000) = c.start(at, true, true, true, false)

    @Test fun noCaptureWithoutAllConditionsOrDuringCall() {
        var created = 0
        val c = VoiceNoteCapture { created++; fake() }
        assertNull(c.start(0, false, true, true, false))
        assertNull(c.start(0, true, false, true, false))
        assertNull(c.start(0, true, true, false, false))
        assertNull(c.start(0, true, true, true, true))
        assertNull(c.start(-1, true, true, true, false))
        assertEquals(0, created)
        assertNull(c.draft())
    }

    @Test fun explicitStopCreatesPrivateDraftAndCloseDiscardsIt() {
        val f = fake(); val c = VoiceNoteCapture { f }
        assertNotNull(start(c)); assertEquals(VoiceNoteCapture.Phase.RECORDING, c.phase)
        assertNull(c.draft()); assertNull(start(c))
        assertTrue(c.stop(1_700)); assertEquals(f.file, c.draft())
        assertEquals(1, f.stops); assertFalse(c.stop(2_000)); assertNull(start(c))
        c.close(); assertNull(c.draft()); assertFalse(f.file.exists()); assertEquals(1, f.discards)
        c.close(); assertEquals(1, f.discards); assertNull(start(c))
    }

    @Test fun interruptionOrLimitDiscardsAndNeverProducesDraft() {
        // Derived from the constants rather than written out: this test previously hardcoded
        // 61_000 as "past the limit", which was true when a note was capped at 60 seconds and
        // false once the owner asked for 5 minutes. A literal would have gone stale again.
        val at = 1_000L
        val tooShort = at + VoiceNoteCapture.MIN_DURATION_MS - 1
        val atLimit = at + VoiceNoteCapture.MAX_DURATION_MS
        val pastLimit = atLimit + 1
        for (time in listOf(at - 1, tooShort, atLimit, pastLimit, Long.MAX_VALUE)) {
            val f = fake(); val c = VoiceNoteCapture { f }
            assertNotNull(start(c, at)); assertFalse(c.stop(time))
            assertFalse(f.file.exists()); assertNull(c.draft()); assertEquals(1, f.discards)
        }
        // A note that is still inside its limits must be usable — the point of the raised cap.
        val ok = fake(); val usable = VoiceNoteCapture { ok }
        assertNotNull(start(usable, at))
        assertTrue(usable.stop(at + VoiceNoteCapture.MAX_DURATION_MS - 1))
        assertEquals(ok.file, usable.draft())
        // tick() discards only once the deadline has actually passed.
        val f = fake(); val c = VoiceNoteCapture { f }
        assertNotNull(start(c, at)); c.tick(at + VoiceNoteCapture.MAX_DURATION_MS - 1)
        assertEquals(VoiceNoteCapture.Phase.RECORDING, c.phase)
        c.tick(at + VoiceNoteCapture.MAX_DURATION_MS)
        assertEquals(VoiceNoteCapture.Phase.IDLE, c.phase); assertFalse(f.file.exists())
        assertNotNull(start(c, at)); c.cancel()
        assertFalse(f.file.exists()); assertNull(c.draft())
    }

    @Test fun boundsErrorsAndStaleCallbacksFailClosed() {
        val first = fake().apply { failStart = true }
        val second = fake().apply { failFinish = true }
        val third = fake()
        val list = ArrayDeque(listOf(first, second, third))
        val c = VoiceNoteCapture { list.removeFirst() }
        assertNull(start(c)); assertEquals(1, first.discards)
        val stale = start(c)!!; assertFalse(c.stop(1_600)); assertEquals(1, second.discards)
        val current = start(c)!!; assertNotEquals(stale, current)
        c.failed(stale); assertEquals(VoiceNoteCapture.Phase.RECORDING, c.phase)
        c.failed(current); assertEquals(VoiceNoteCapture.Phase.IDLE, c.phase)
        assertFalse(third.file.exists())

        for (length in listOf(0, VoiceNoteCapture.MAX_BYTES.toInt() + 1)) {
            val f = fake().apply { bytes = length }; val capture = VoiceNoteCapture { f }
            assertNotNull(start(capture)); assertFalse(capture.stop(1_600)); assertFalse(f.file.exists())
        }
    }

    @Test fun cleanupFailurePreventsFurtherRecording() {
        val f = fake().apply { failDelete = true }
        val c = VoiceNoteCapture { f }
        assertNotNull(start(c)); c.cancel()
        assertTrue(c.cleanupFailed); assertNull(start(c)); assertNull(c.draft())
    }
    @Test fun delayedSendCallbackCannotDeleteNewerRecordingOrDraft() {
        val path = File(temp.root, "reused-draft")
        val first = Fake(path)
        val second = Fake(path)
        val recorders = ArrayDeque(listOf(first, second))
        val capture = VoiceNoteCapture { recorders.removeFirst() }
        assertNotNull(start(capture)); assertTrue(capture.stop(1_600))
        val old = capture.readyDraft()!!
        capture.cancel()
        assertNotNull(start(capture, 2_000))
        assertFalse(capture.discardReady(old))
        assertTrue(path.exists())
        assertTrue(capture.stop(2_600))
        val current = capture.readyDraft()!!
        assertEquals(old.file, current.file)
        assertNotEquals(old.generation, current.generation)
        assertFalse(capture.discardReady(old))
        assertTrue(path.exists())
        assertTrue(capture.discardReady(current))
        assertFalse(path.exists())
        assertNull(capture.draft())
    }
}
