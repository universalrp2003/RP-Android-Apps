package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class VoiceRingbackTest {
    private class FakeTone : VoiceRingback.Tone {
        var starts = 0; var stops = 0; var closes = 0
        override fun start() { starts++ }
        override fun stop() { stops++ }
        override fun close() { closes++ }
    }
    private fun state(phase: VoiceHandshake.Phase, error: String? = null) =
        VoiceCallCoordinator.State(handshake = VoiceHandshake.State(phase), error = error)

    @Test fun quietRingbackRespectsSilentModeCallVolumeAndDoNotDisturb() {
        assertTrue(RingbackPolicy.allowed(true, 1, true))
        assertFalse(RingbackPolicy.allowed(false, 1, true))
        assertFalse(RingbackPolicy.allowed(true, 0, true))
        assertFalse(RingbackPolicy.allowed(true, 1, false))
    }

    @Test fun onlyOutgoingRingingStartsAndAnswerStopsWithoutRestarting() {
        val tone = FakeTone(); val ring = VoiceRingback(tone)
        ring.update(state(VoiceHandshake.Phase.PROBING)); assertEquals(1, tone.starts)
        ring.update(state(VoiceHandshake.Phase.RINGING_OUT)); ring.update(state(VoiceHandshake.Phase.RINGING_OUT))
        assertEquals(1, tone.starts)
        ring.update(state(VoiceHandshake.Phase.ACCEPTED)); assertEquals(1, tone.stops)
        ring.update(state(VoiceHandshake.Phase.ACCEPTED).copy(connecting = true)); assertEquals(1, tone.stops)
        ring.update(state(VoiceHandshake.Phase.ENDED)); assertEquals(1, tone.stops)
        ring.close(); assertEquals(1, tone.closes)
    }
    @Test fun cancellationDeclineTimeoutFailureAndCloseStopRinging() {
        for (next in listOf(state(VoiceHandshake.Phase.ENDED), state(VoiceHandshake.Phase.IDLE),
            state(VoiceHandshake.Phase.RINGING_IN), state(VoiceHandshake.Phase.RINGING_OUT, error = "Chat ended"))) {
            val tone = FakeTone(); val ring = VoiceRingback(tone)
            ring.update(state(VoiceHandshake.Phase.RINGING_OUT)); ring.update(next)
            assertEquals(1, tone.starts); assertEquals(1, tone.stops)
            ring.close(); ring.close(); assertEquals(1, tone.closes)
            ring.update(state(VoiceHandshake.Phase.RINGING_OUT)); assertEquals(1, tone.starts)
        }
        val tone = FakeTone(); val ring = VoiceRingback(tone)
        ring.update(state(VoiceHandshake.Phase.RINGING_OUT)); ring.close()
        assertEquals(1, tone.closes)
    }
}
