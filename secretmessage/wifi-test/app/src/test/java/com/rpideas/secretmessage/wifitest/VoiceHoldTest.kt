package com.rpideas.secretmessage.wifitest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The gesture rules, with no device in sight.
 *
 * The owner asked for the WhatsApp gesture — hold the microphone, speak, let go, it sends — after a
 * four-tap flow that also needed a "Done" before the next message. These tests pin the decision
 * table, because getting it wrong either loses a message the person meant to send or sends one they
 * meant to cancel.
 */
class VoiceHoldTest {
    @Test
    fun releasingInPlaceAfterSpeakingSends() {
        assertEquals(VoiceHold.Outcome.SEND, VoiceHold.release(3_000L, 0f, 0f, locked = false))
    }

    @Test
    fun aSlipOfTheThumbIsNotAMessage() {
        assertEquals(VoiceHold.Outcome.DISCARD, VoiceHold.release(300L, 0f, 0f, locked = false))
        assertEquals(VoiceHold.Outcome.DISCARD, VoiceHold.release(999L, 4f, -6f, locked = false))
        // Exactly at the threshold counts as long enough to be deliberate.
        assertEquals(VoiceHold.Outcome.SEND, VoiceHold.release(1_000L, 0f, 0f, locked = false))
    }

    @Test
    fun slidingAwayDiscards() {
        val elapsed = 5_000L
        assertEquals(VoiceHold.Outcome.DISCARD,
            VoiceHold.release(elapsed, -VoiceHold.CANCEL_DISTANCE_PX, 0f, locked = false))
        // A downward flick away from the button is also "not this one".
        assertEquals(VoiceHold.Outcome.DISCARD,
            VoiceHold.release(elapsed, 0f, VoiceHold.CANCEL_DISTANCE_PX, locked = false))
        // Just short of the threshold is still a normal release.
        assertEquals(VoiceHold.Outcome.SEND,
            VoiceHold.release(elapsed, -VoiceHold.CANCEL_DISTANCE_PX + 1f, 0f, locked = false))
    }

    @Test
    fun slidingUpLocksTheRecordingSoTheFingerCanGo() {
        assertEquals(VoiceHold.Outcome.LOCKED,
            VoiceHold.release(4_000L, 0f, -VoiceHold.LOCK_DISTANCE_PX, locked = false))
        // Locking wins over cancelling when both thresholds are somehow passed, so a deliberate
        // upward slide is not mistaken for a sideways dismissal.
        assertEquals(VoiceHold.Outcome.LOCKED,
            VoiceHold.release(4_000L, -VoiceHold.CANCEL_DISTANCE_PX, -VoiceHold.LOCK_DISTANCE_PX,
                locked = false))
    }

    @Test
    fun anAlreadyLockedRecordingKeepsGoingOnRelease() {
        // The finger leaving a locked recording is not a decision; the next tap ends it.
        assertEquals(VoiceHold.Outcome.KEEP_RECORDING, VoiceHold.release(9_000L, 0f, 0f, locked = true))
    }

    @Test
    fun theRecorderStopsItselfBeforeThePlatformCeiling() {
        assertFalse(VoiceHold.reachedLimit(0L))
        assertFalse(VoiceHold.reachedLimit(VoiceHold.MAX_RECORD_MILLIS - 1))
        assertTrue(VoiceHold.reachedLimit(VoiceHold.MAX_RECORD_MILLIS))
        // Never let this creep up to the recorder's own limit, which discards incomplete output.
        assertTrue(VoiceHold.MAX_RECORD_MILLIS < VoiceNoteCapture.MAX_DURATION_MS)
        assertTrue(VoiceHold.MIN_SEND_MILLIS >= VoiceNoteCapture.MIN_DURATION_MS)
    }

    @Test
    fun theClockReadsMinutesAndSeconds() {
        assertEquals("0:00", VoiceLabels.clock(0L))
        assertEquals("0:07", VoiceLabels.clock(7_400L))
        assertEquals("0:59", VoiceLabels.clock(59_900L))
        // Past a minute it must not keep counting 0:60, 0:61 — a 5-minute note spends most of its
        // life above sixty seconds.
        assertEquals("1:00", VoiceLabels.clock(60_000L))
        assertEquals("2:35", VoiceLabels.clock(155_000L))
        assertEquals("4:55", VoiceLabels.clock(VoiceHold.MAX_RECORD_MILLIS))
        // Never runs past the ceiling, whatever the clock says.
        assertEquals("4:55", VoiceLabels.clock(10_000_000L))
    }

    @Test
    fun theLabelsAreSymbolsNotSentences() {
        // The owner's rule: no explanatory text in or around a voice message.
        listOf(VoiceLabels.CANCELLED, VoiceLabels.LOCKED, VoiceLabels.READY,
            VoiceLabels.PLAY, VoiceLabels.STOP, VoiceLabels.RECORDING).forEach { label ->
            assertFalse("$label must not be a sentence", label.contains(" "))
            assertTrue("$label must not be a sentence", label.length <= 2)
        }
    }
}
