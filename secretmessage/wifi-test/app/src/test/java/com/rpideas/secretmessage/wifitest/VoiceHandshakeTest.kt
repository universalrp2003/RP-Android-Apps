package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class VoiceHandshakeTest {
    private val a = "00000000000000000000000000000001"
    private val b = "00000000000000000000000000000002"
    private fun msg(kind: VoiceSignalCodec.Kind, id: String = a) = VoiceSignalCodec.Signal(kind, id)
    @Test fun olderPeerTimesOutWithoutChangingChat() {
        val start = VoiceHandshake.start(VoiceHandshake.State(), a, 1)
        assertEquals(VoiceSignalCodec.Kind.PROBE, start.send.single().kind)
        assertEquals(start.state, VoiceHandshake.expire(start.state, 15000).state)
        assertEquals(VoiceHandshake.Failure.UNSUPPORTED_OR_TIMEOUT, VoiceHandshake.expire(start.state, 15001).state.failure)
    }
    @Test fun twoSidedHandshakeRequiresRealLocalAcceptance() {
        var caller = VoiceHandshake.start(VoiceHandshake.State(), a, 1).state
        var callee = VoiceHandshake.receive(VoiceHandshake.State(), msg(VoiceSignalCodec.Kind.PROBE), 2).state
        caller = VoiceHandshake.receive(caller, msg(VoiceSignalCodec.Kind.READY), 3).state
        callee = VoiceHandshake.receive(callee, msg(VoiceSignalCodec.Kind.INVITE), 4).state
        assertEquals(VoiceHandshake.Phase.RINGING_IN, callee.phase)
        assertEquals(caller, VoiceHandshake.receive(caller, msg(VoiceSignalCodec.Kind.ACCEPT, b), 5).state)
        val accepted = VoiceHandshake.accept(callee, 5)
        assertEquals(VoiceHandshake.Phase.ACCEPTED, accepted.state.phase)
        caller = VoiceHandshake.receive(caller, accepted.send.single(), 6).state
        assertEquals(VoiceHandshake.Phase.ACCEPTED, caller.phase)
        assertEquals(VoiceHandshake.Failure.CANCELLED, VoiceHandshake.hangup(caller).state.failure)
    }
    @Test fun simultaneousCallsConvergeAndBusyDoesNotReplaceCall() {
        var left = VoiceHandshake.start(VoiceHandshake.State(), a, 1).state
        var right = VoiceHandshake.start(VoiceHandshake.State(), b, 1).state
        assertEquals(left, VoiceHandshake.receive(left, msg(VoiceSignalCodec.Kind.PROBE,b), 2).state)
        val yielded = VoiceHandshake.receive(right, msg(VoiceSignalCodec.Kind.PROBE,a), 2)
        right = yielded.state
        left = VoiceHandshake.receive(left, yielded.send.single(), 3).state
        right = VoiceHandshake.receive(right, msg(VoiceSignalCodec.Kind.INVITE), 4).state
        assertEquals(VoiceHandshake.Phase.RINGING_OUT, left.phase)
        assertEquals(VoiceHandshake.Phase.RINGING_IN, right.phase)
        val busy = VoiceHandshake.receive(right, msg(VoiceSignalCodec.Kind.PROBE,b), 5)
        assertEquals(right, busy.state); assertEquals(VoiceSignalCodec.Kind.DECLINE, busy.send.single().kind)
    }
    @Test fun acceptAfterExpiryOrWithoutInviteIsNeverSent() {
        val waiting = VoiceHandshake.receive(VoiceHandshake.State(), msg(VoiceSignalCodec.Kind.PROBE), 1).state
        assertTrue(VoiceHandshake.accept(waiting, 2).send.isEmpty())
        val incoming = VoiceHandshake.receive(waiting, msg(VoiceSignalCodec.Kind.INVITE), 2).state
        val late = VoiceHandshake.accept(incoming, 45_002)
        assertEquals(VoiceHandshake.Failure.UNSUPPORTED_OR_TIMEOUT, late.state.failure)
        assertTrue(late.send.none { it.kind == VoiceSignalCodec.Kind.ACCEPT })
        assertEquals(incoming, VoiceHandshake.receive(incoming, msg(VoiceSignalCodec.Kind.OFFER), 3).state)
    }
}
