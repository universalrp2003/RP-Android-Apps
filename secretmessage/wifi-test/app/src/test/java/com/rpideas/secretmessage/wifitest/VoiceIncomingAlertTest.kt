package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class VoiceIncomingAlertTest {
    private class FakeAlert : VoiceIncomingAlert.Alert {
        var starts = 0; var stops = 0; var closes = 0
        override fun start() { starts++ }
        override fun stop() { stops++ }
        override fun close() { closes++ }
    }
    private fun state(phase: VoiceHandshake.Phase, error: String? = null) =
        VoiceCallCoordinator.State(handshake = VoiceHandshake.State(phase), error = error)

    @Test fun ringsOnlyForIncomingUntilAnswerOrDecline() {
        val fake = FakeAlert(); val alert = VoiceIncomingAlert(fake)
        alert.update(state(VoiceHandshake.Phase.PROBING)); alert.update(state(VoiceHandshake.Phase.RINGING_OUT))
        assertEquals(0, fake.starts)
        alert.update(state(VoiceHandshake.Phase.RINGING_IN)); alert.update(state(VoiceHandshake.Phase.RINGING_IN))
        assertEquals(1, fake.starts)
        alert.update(state(VoiceHandshake.Phase.ACCEPTED)); assertEquals(1, fake.stops)
        alert.update(state(VoiceHandshake.Phase.RINGING_IN)); assertEquals(2, fake.starts)
        alert.update(state(VoiceHandshake.Phase.ENDED)); assertEquals(2, fake.stops)
        alert.close(); assertEquals(1, fake.closes)
    }
    @Test fun timeoutErrorBackgroundAndStaleCallbacksCannotLeaveAnAlert() {
        for (next in listOf(state(VoiceHandshake.Phase.ENDED), state(VoiceHandshake.Phase.IDLE),
            state(VoiceHandshake.Phase.RINGING_IN, "Chat ended"))) {
            val fake = FakeAlert(); val alert = VoiceIncomingAlert(fake)
            alert.update(state(VoiceHandshake.Phase.RINGING_IN)); alert.update(next)
            assertEquals(1, fake.starts); assertEquals(1, fake.stops)
            alert.close(); alert.close(); assertEquals(1, fake.closes)
            alert.update(state(VoiceHandshake.Phase.RINGING_IN)); assertEquals(1, fake.starts)
        }
        val fake = FakeAlert(); val alert = VoiceIncomingAlert(fake)
        alert.update(state(VoiceHandshake.Phase.RINGING_IN)); alert.close()
        assertEquals(1, fake.closes)
    }
}
