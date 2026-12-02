package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class VoiceCallLifecycleTest {
    private val id = "0123456789abcdef0123456789abcdef"
    private val other = "abcdef0123456789abcdef0123456789"
    private fun step(s: VoiceCallLifecycle.State, e: VoiceCallLifecycle.Event) = VoiceCallLifecycle.reduce(s, e)
    @Test fun incomingCannotCaptureBeforeAcceptancePermissionAndVerifiedMedia() {
        var s = step(VoiceCallLifecycle.State(), VoiceCallLifecycle.Event.Incoming(id))
        s = step(s, VoiceCallLifecycle.Event.Permission(id, true))
        s = step(s, VoiceCallLifecycle.Event.VerifiedMedia(id))
        s = step(s, VoiceCallLifecycle.Event.Connected(id))
        assertFalse(s.canCapture); assertEquals(VoiceCallLifecycle.Phase.INCOMING, s.phase)
        s = step(s, VoiceCallLifecycle.Event.Accept(id))
        s = step(s, VoiceCallLifecycle.Event.Permission(id, true))
        s = step(s, VoiceCallLifecycle.Event.Connected(id))
        assertFalse(s.canCapture)
        s = step(s, VoiceCallLifecycle.Event.VerifiedMedia(id))
        s = step(s, VoiceCallLifecycle.Event.Connected(id))
        assertTrue(s.canCapture)
        s = step(s, VoiceCallLifecycle.Event.Permission(id, false))
        assertFalse(s.canCapture); assertEquals(VoiceCallLifecycle.EndReason.PERMISSION_DENIED, s.endReason)
        assertEquals(s, step(s, VoiceCallLifecycle.Event.Connected(id)))
    }
    @Test fun outgoingNeedsRemoteAcceptanceAndStaleEventsDoNotAffectCall() {
        var s = step(VoiceCallLifecycle.State(), VoiceCallLifecycle.Event.StartOutgoing(id))
        s = step(s, VoiceCallLifecycle.Event.RemoteAccept(other))
        s = step(s, VoiceCallLifecycle.Event.Permission(id, true))
        assertEquals(VoiceCallLifecycle.Phase.OUTGOING, s.phase); assertFalse(s.microphoneAllowed)
        s = step(s, VoiceCallLifecycle.Event.Incoming(other))
        s = step(s, VoiceCallLifecycle.Event.RemoteAccept(id))
        s = step(s, VoiceCallLifecycle.Event.VerifiedMedia(id))
        s = step(s, VoiceCallLifecycle.Event.Permission(id, true))
        s = step(s, VoiceCallLifecycle.Event.Connected(id))
        assertTrue(s.canCapture)
        s = step(s, VoiceCallLifecycle.Event.End(id, VoiceCallLifecycle.EndReason.HUNG_UP))
        assertFalse(s.canCapture); assertFalse(s.mediaIdentityVerified)
        assertEquals(VoiceCallLifecycle.Phase.IDLE, step(s, VoiceCallLifecycle.Event.Reset).phase)
    }
    @Test fun invalidIdsAndUnsolicitedEventsAreIgnored() {
        val idle = VoiceCallLifecycle.State()
        assertEquals(idle, step(idle, VoiceCallLifecycle.Event.Incoming("invalid")))
        assertEquals(idle, step(idle, VoiceCallLifecycle.Event.RemoteAccept(id)))
        val ringing = step(idle, VoiceCallLifecycle.Event.Incoming(id))
        assertEquals(ringing, step(ringing, VoiceCallLifecycle.Event.Reset))
        assertEquals(ringing, step(ringing, VoiceCallLifecycle.Event.End(other, VoiceCallLifecycle.EndReason.DECLINED)))
    }
}
