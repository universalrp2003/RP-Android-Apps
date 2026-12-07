package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test
import org.webrtc.SessionDescription

class VoiceCallCoordinatorTest {
    private val pin = "0123456789abcdef " + "ab".repeat(32)
    private val id = "0123456789abcdef0123456789abcdef"
    private val hash = (1..32).joinToString(":") { "%02X".format(it) }
    private val sdp get() = "v=0\r\na=fingerprint:sha-256 $hash\r\na=setup:actpass\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\na=rtcp-mux\r\n"
    private class FakeMedia(val events: VoiceCallCoordinator.MediaEvents) : VoiceCallCoordinator.Media {
        var closed = false; var remoteDescription: String? = null; var muted = false; var samples = 0
        override fun description(type: SessionDescription.Type, sdp: String) { remoteDescription = sdp }
        override fun candidate(mid: String, line: Int, text: String) = Unit
        override fun mute(value: Boolean) { muted = value }
        override fun close() { closed = true }
        override fun sampleDiagnostics() { samples++ }
    }
    private class FakeFactory : VoiceCallCoordinator.MediaFactory {
        val calls = mutableListOf<Pair<Boolean, FakeMedia>>()
        override fun open(initiator: Boolean, events: VoiceCallCoordinator.MediaEvents): VoiceCallCoordinator.Media {
            val media = FakeMedia(events); calls.add(initiator to media); return media
        }
    }
    private class Fixture {
        val toA = ArrayDeque<String>(); val toB = ArrayDeque<String>()
        val a = VerifiedVoiceChannel { toB.add(it); true }; val b = VerifiedVoiceChannel { toA.add(it); true }
        val fa = FakeFactory(); val fb = FakeFactory(); var time = 100L; var allowA = true; var allowB = true
        val ca = VoiceCallCoordinator(a, a.openVerified("0123456789abcdef " + "ab".repeat(32))!!, { time }, { allowA }, fa, {})
        val cb = VoiceCallCoordinator(b, b.openVerified("fedcba9876543210 " + "cd".repeat(32))!!, { time }, { allowB }, fb, {})
        init { check(ca.attach()); check(cb.attach()) }
        fun pump() {
            repeat(100) {
                if (toA.isEmpty() && toB.isEmpty()) return
                while (toA.isNotEmpty()) a.receive(toA.removeFirst())
                while (toB.isNotEmpty()) b.receive(toB.removeFirst())
            }
            error("unexpected signaling loop")
        }
    }
    @Test fun networkHandoverEndsOldCallWithoutSilentlyRestartingMicrophone() {
        val f = Fixture(); assertTrue(f.ca.start(id)); f.pump(); assertTrue(f.cb.accept()); f.pump()
        val media = f.fa.calls.single().second
        media.events.connected()
        media.events.networkChanged(); f.pump()
        assertTrue(media.closed)
        assertFalse(f.ca.snapshot().connected)
        assertEquals("Network changed. Start a new voice call.", f.ca.snapshot().error)
        assertEquals(VoiceHandshake.Phase.ENDED, f.cb.snapshot().handshake.phase)
        assertEquals(1, f.fa.calls.size)
        f.ca.shutdown(); f.cb.shutdown()
    }
    @Test fun speakerStateIsBoundToConnectedCallAndResets() {
        val f = Fixture(); assertTrue(f.ca.start(id)); f.pump(); assertTrue(f.cb.accept()); f.pump()
        val aMedia = f.fa.calls.single().second; val bMedia = f.fb.calls.single().second
        aMedia.events.connected(); bMedia.events.connected()
        assertNull(f.cb.snapshot().peerSpeaker)
        f.ca.setLocalSpeaker(true); f.pump(); assertEquals(true, f.cb.snapshot().peerSpeaker)
        // A signal from a different call is ignored.
        f.cb.onSignal(f.b.handle()!!, VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.SPEAKER_OFF, "f".repeat(32)))
        assertEquals(true, f.cb.snapshot().peerSpeaker)
        f.ca.setLocalSpeaker(false); f.pump(); assertEquals(false, f.cb.snapshot().peerSpeaker)
        f.ca.hangup(); f.pump(); assertNull(f.cb.snapshot().peerSpeaker)
        f.ca.shutdown(); f.cb.shutdown()
    }
    @Test fun disabledCallsDeclineProbesAndCannotStart() {
        val sent = mutableListOf<String>()
        val channel = VerifiedVoiceChannel { sent.add(it); true }
        val handle = channel.openVerified(pin)!!
        var enabled = false
        val coordinator = VoiceCallCoordinator(channel, handle, { 100L }, { true }, FakeFactory(), {}, callsEnabled = { enabled })
        assertTrue(coordinator.attach()); assertFalse(coordinator.start(id))
        channel.receive(VoiceSignalCodec.encode(VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.PROBE, id)))
        assertEquals(VoiceSignalCodec.Kind.DECLINE, VoiceSignalCodec.decode(sent.single())?.kind)
        enabled = true; assertTrue(coordinator.start(id))
        enabled = false; coordinator.tick()
        assertEquals(VoiceHandshake.Phase.ENDED, coordinator.snapshot().handshake.phase)
        coordinator.shutdown()
    }
    @Test fun callReservationExcludesNotesAndIsReleasedOnTimeoutAndShutdown() {
        val gate = AudioUseGate(); val note = gate.newLease(); val call = gate.newLease()
        val channel = VerifiedVoiceChannel { true }
        val handle = channel.openVerified(pin)!!
        var time = 100L
        val coordinator = VoiceCallCoordinator(channel, handle, { time }, { true }, FakeFactory(), {}, call)
        assertTrue(coordinator.attach())
        assertTrue(note.acquire()); assertFalse(coordinator.start(id)); assertFalse(call.held())
        note.release(); assertTrue(coordinator.start(id)); assertTrue(call.held()); assertFalse(note.acquire())
        time += 15_000L; coordinator.tick()
        assertFalse(call.held()); assertTrue(note.acquire()); note.release()
        assertTrue(coordinator.start(id)); assertTrue(call.held())
        coordinator.shutdown(); assertFalse(call.held()); assertTrue(note.acquire()); note.release()
    }
    @Test fun reservationRemainsUntilAsynchronousMediaDisposalFinishes() {
        val gate = AudioUseGate(); val call = gate.newLease(); val note = gate.newLease()
        val toA = ArrayDeque<String>(); val toB = ArrayDeque<String>()
        val a = VerifiedVoiceChannel { toB.add(it); true }; val b = VerifiedVoiceChannel { toA.add(it); true }
        var released: (() -> Unit)? = null
        val delayed = VoiceCallCoordinator.MediaFactory { _, _ -> object : VoiceCallCoordinator.Media {
            override fun description(type: SessionDescription.Type, sdp: String) = Unit
            override fun candidate(mid: String, line: Int, text: String) = Unit
            override fun mute(value: Boolean) = Unit
            override fun close() = Unit
            override fun closeWhenReleased(onReleased: () -> Unit) { released = onReleased }
        } }
        val ca = VoiceCallCoordinator(a, a.openVerified(pin)!!, { 100L }, { true }, delayed, {}, call)
        val cb = VoiceCallCoordinator(b, b.openVerified(pin)!!, { 100L }, { true }, FakeFactory(), {})
        fun pump() { repeat(8) { while (toA.isNotEmpty()) a.receive(toA.removeFirst()); while (toB.isNotEmpty()) b.receive(toB.removeFirst()) } }
        assertTrue(ca.attach()); assertTrue(cb.attach()); assertTrue(ca.start(id)); pump(); assertTrue(cb.accept()); pump()
        ca.hangup(); assertFalse(note.acquire()); assertFalse(ca.start(id))
        assertNotNull(released); released!!.invoke()
        assertTrue(note.acquire()); note.release(); ca.shutdown(); cb.shutdown()
    }
    @Test fun probeRetriesWhenPeerVoiceScreenIsNotAttachedYet() {
        val f = Fixture()
        assertTrue(f.ca.start(id))
        assertEquals(1, f.toB.size)
        f.toB.removeFirst() // first probe arrived before the other voice UI attached
        f.time += 1_999; f.ca.tick(); assertTrue(f.toB.isEmpty())
        f.time++; f.ca.tick(); assertEquals(1, f.toB.size)
        f.pump()
        assertEquals(VoiceHandshake.Phase.RINGING_IN, f.cb.snapshot().handshake.phase)
        assertTrue(f.fa.calls.isEmpty()); assertTrue(f.fb.calls.isEmpty())
        f.time += 2_000; f.ca.tick(); assertTrue(f.toB.isEmpty()) // no retries after readiness
        f.ca.shutdown(); f.cb.shutdown()
    }
    @Test fun userAcceptanceAndPermissionAreRequiredBeforeMediaStarts() {
        val f = Fixture(); assertTrue(f.ca.start(id)); f.pump()
        assertEquals(VoiceHandshake.Phase.RINGING_IN, f.cb.snapshot().handshake.phase)
        assertTrue(f.fa.calls.isEmpty()); assertTrue(f.fb.calls.isEmpty())
        f.allowB = false; assertFalse(f.cb.accept()); assertTrue(f.fb.calls.isEmpty())
        f.allowB = true; assertTrue(f.cb.accept()); f.pump()
        assertEquals(true, f.fa.calls.single().first); assertEquals(false, f.fb.calls.single().first)
        val offerer = f.fa.calls.single().second; val answerer = f.fb.calls.single().second
        offerer.events.description(SessionDescription.Type.OFFER, sdp); f.pump()
        assertEquals(sdp, answerer.remoteDescription)
        answerer.events.description(SessionDescription.Type.ANSWER, sdp); f.pump()
        assertEquals(sdp, offerer.remoteDescription)
        offerer.events.connected(); answerer.events.connected()
        assertTrue(f.ca.snapshot().connected); f.ca.mute(true); assertTrue(offerer.muted)
        f.ca.hangup(); f.pump(); assertTrue(offerer.closed); assertTrue(answerer.closed)
        assertFalse(f.ca.snapshot().connected); assertFalse(f.cb.snapshot().connected)
    }
    @Test fun setupSummaryContainsOnlyBoundedCountsAndResetsOnNewCall() {
        val f = Fixture(); assertTrue(f.ca.start(id)); f.pump(); assertTrue(f.cb.accept()); f.pump()
        val offerer = f.fa.calls.single().second; val answerer = f.fb.calls.single().second
        offerer.events.description(SessionDescription.Type.OFFER, sdp); f.pump()
        answerer.events.description(SessionDescription.Type.ANSWER, sdp); f.pump()
        offerer.events.candidate("audio", 0, "candidate:1 1 udp 1 192.0.2.1 123 typ host")
        offerer.events.candidate("audio", 0, "candidate:2 1 udp 1 192.0.2.2 456 typ srflx raddr 192.0.2.1 rport 123")
        f.pump()
        assertEquals(1, f.ca.snapshot().setup.descriptionsSent)
        assertEquals(1, f.cb.snapshot().setup.descriptionsReceived)
        assertEquals(2, f.ca.snapshot().setup.candidatesSent)
        assertEquals(2, f.cb.snapshot().setup.candidatesReceived)
        assertEquals(1, f.ca.snapshot().setup.reflexiveSent)
        assertEquals(1, f.cb.snapshot().setup.reflexiveReceived)
        assertFalse(f.ca.snapshot().setup.toString().contains("192.0.2"))
        f.ca.hangup(); f.pump()
        assertEquals(2, f.ca.snapshot().setup.candidatesSent)
        assertTrue(f.ca.start(id)); assertEquals(VoiceCallCoordinator.SetupSummary(), f.ca.snapshot().setup)
        f.ca.shutdown(); f.cb.shutdown()
    }
    @Test fun mediaDiagnosticsAreSampledDuringSetupAndSurviveFailure() {
        val f = Fixture(); assertTrue(f.ca.start(id)); f.pump(); assertTrue(f.cb.accept()); f.pump()
        val media = f.fa.calls.single().second
        f.ca.tick(); assertEquals(1, media.samples)
        val diagnostics = DirectMediaDiagnostics(
            iceState = DirectIceState.CHECKING,
            connectionState = DirectConnectionState.CONNECTING,
            dtlsState = DirectDtlsState.CONNECTING,
            pairsTotal = 3,
            statsAvailable = true,
        )
        media.events.diagnostics(diagnostics)
        assertEquals(diagnostics, f.ca.snapshot().setup.media)
        media.events.failed(VoiceMediaFailure.TRANSPORT_FAILED)
        assertEquals("M09", f.ca.snapshot().setup.failureCode)
        assertEquals(diagnostics, f.ca.snapshot().setup.media)
        f.ca.shutdown(); f.cb.shutdown()
    }
    @Test fun diagnosticsRemainOnBothPhonesAfterLocalMediaFailureAndResetOnRetry() {
        val f = Fixture(); assertTrue(f.ca.start(id)); f.pump(); assertTrue(f.cb.accept()); f.pump()
        val offerer = f.fa.calls.single().second
        assertTrue(f.ca.snapshot().setup.started); assertTrue(f.cb.snapshot().setup.started)
        offerer.events.description(SessionDescription.Type.OFFER, sdp); f.pump()
        offerer.events.failed(VoiceMediaFailure.CANDIDATE); f.pump()
        assertEquals("M05", f.ca.snapshot().setup.failureCode)
        assertEquals(1, f.ca.snapshot().setup.descriptionsSent)
        assertEquals(1, f.cb.snapshot().setup.descriptionsReceived)
        assertEquals(VoiceHandshake.Phase.ENDED, f.cb.snapshot().handshake.phase)
        assertTrue(f.cb.snapshot().setup.started)
        assertNull(f.cb.snapshot().setup.failureCode) // END does not disclose why the peer stopped.
        assertTrue(f.ca.start(id)); assertEquals(VoiceCallCoordinator.SetupSummary(), f.ca.snapshot().setup)
        f.ca.shutdown(); f.cb.shutdown()
    }
    @Test fun staleSessionPermissionRevocationAndTimeoutCloseMedia() {
        val f = Fixture(); assertTrue(f.ca.start(id)); f.pump(); assertTrue(f.cb.accept()); f.pump()
        val aMedia = f.fa.calls.single().second; val bMedia = f.fb.calls.single().second
        f.allowA = false; f.ca.tick(); f.pump()
        assertTrue(aMedia.closed); assertTrue(bMedia.closed); assertEquals("Microphone is unavailable", f.ca.snapshot().error)
        aMedia.events.connected(); assertFalse(f.ca.snapshot().connected)
        f.a.close(); assertFalse(f.ca.start(id))
    }
    @Test fun oldPeerAndConnectionTimeoutDoNotLeaveCaptureRunning() {
        val f = Fixture(); assertTrue(f.ca.start(id)); f.time += 15_000L; f.ca.tick()
        assertEquals(VoiceHandshake.Failure.UNSUPPORTED_OR_TIMEOUT, f.ca.snapshot().handshake.failure)
        assertTrue(f.fa.calls.isEmpty())
        val g = Fixture(); assertTrue(g.ca.start(id)); g.pump(); assertTrue(g.cb.accept()); g.pump()
        val media = g.fa.calls.single().second; g.time += 60_000L; g.ca.tick()
        assertTrue(media.closed); assertEquals("Connection timed out", g.ca.snapshot().error)
    }
    @Test fun synchronousFactoryFailureKeepsLeaseUntilDeviceIsReleased() {
        val gate = AudioUseGate(); val call = gate.newLease(); val note = gate.newLease()
        val toA = ArrayDeque<String>(); val toB = ArrayDeque<String>()
        val a = VerifiedVoiceChannel { toB.add(it); true }; val b = VerifiedVoiceChannel { toA.add(it); true }
        var released: (() -> Unit)? = null
        val failing = VoiceCallCoordinator.MediaFactory { _, events ->
            events.failed()
            object : VoiceCallCoordinator.Media {
                override fun description(type: SessionDescription.Type, sdp: String) = Unit
                override fun candidate(mid: String, line: Int, text: String) = Unit
                override fun mute(value: Boolean) = Unit
                override fun close() = Unit
                override fun closeWhenReleased(onReleased: () -> Unit) { released = onReleased }
            }
        }
        val ca = VoiceCallCoordinator(a, a.openVerified(pin)!!, { 100L }, { true }, FakeFactory(), {})
        val cb = VoiceCallCoordinator(b, b.openVerified(pin)!!, { 100L }, { true }, failing, {}, call)
        assertTrue(ca.attach()); assertTrue(cb.attach()); assertTrue(ca.start(id))
        repeat(5) { while (toB.isNotEmpty()) b.receive(toB.removeFirst()); while (toA.isNotEmpty()) a.receive(toA.removeFirst()) }
        assertFalse(cb.accept()); assertNotNull(released); assertFalse(note.acquire())
        released!!.invoke(); assertTrue(note.acquire()); note.release(); ca.shutdown(); cb.shutdown()
    }
    @Test fun synchronousMediaFailureDoesNotRetainNewlyOpenedMedia() {
        val toA = ArrayDeque<String>(); val toB = ArrayDeque<String>()
        val a = VerifiedVoiceChannel { toB.add(it); true }; val b = VerifiedVoiceChannel { toA.add(it); true }
        var opened: FakeMedia? = null
        val failing = VoiceCallCoordinator.MediaFactory { _, events ->
            FakeMedia(events).also { opened = it; events.failed() }
        }
        val ca = VoiceCallCoordinator(a, a.openVerified("0123456789abcdef " + "ab".repeat(32))!!,
            { 100L }, { true }, FakeFactory(), {})
        val cb = VoiceCallCoordinator(b, b.openVerified("fedcba9876543210 " + "cd".repeat(32))!!,
            { 100L }, { true }, failing, {})
        assertTrue(ca.attach()); assertTrue(cb.attach()); assertTrue(ca.start(id))
        repeat(5) { while (toB.isNotEmpty()) b.receive(toB.removeFirst()); while (toA.isNotEmpty()) a.receive(toA.removeFirst()) }
        assertFalse(cb.accept())
        assertTrue(opened!!.closed)
        assertFalse(cb.snapshot().connected)
        assertEquals("Voice connection failed", cb.snapshot().error)
        ca.shutdown(); cb.shutdown()
    }
    @Test fun shutdownDetachesSoTheSameVerifiedChatCanAttachAnotherScreen() {
        val f = Fixture(); assertTrue(f.ca.start(id)); f.pump(); assertTrue(f.cb.accept()); f.pump()
        val old = f.fa.calls.single().second
        f.ca.hangup(); f.ca.shutdown(); f.pump()
        assertTrue(old.closed)
        val replacement = VoiceCallCoordinator(f.a, f.a.handle()!!, { f.time }, { f.allowA }, f.fa, {})
        assertTrue(replacement.attach())
        old.events.connected()
        assertFalse(replacement.snapshot().connected)
        replacement.shutdown()
    }
    @Test fun mediaFailureClosesBothEndsAndLateCallbacksCannotReconnect() {
        val f = Fixture(); assertTrue(f.ca.start(id)); f.pump(); assertTrue(f.cb.accept()); f.pump()
        val caller = f.fa.calls.single().second; val callee = f.fb.calls.single().second
        caller.events.connected(); callee.events.connected()
        caller.events.failed(); f.pump()
        assertTrue(caller.closed); assertTrue(callee.closed)
        assertFalse(f.ca.snapshot().connected); assertFalse(f.cb.snapshot().connected)
        caller.events.connected(); callee.events.connected()
        assertFalse(f.ca.snapshot().connected); assertFalse(f.cb.snapshot().connected)
    }
    @Test fun incomingInvalidSdpFailsClosed() {
        val f = Fixture(); assertTrue(f.ca.start(id)); f.pump(); assertTrue(f.cb.accept()); f.pump()
        val signal = VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.OFFER, id, "v=0\r\nm=audio 9 RTP/AVP 0\r\n")
        f.b.receive(VoiceSignalCodec.encode(signal))
        assertEquals("Invalid media description", f.cb.snapshot().error)
        assertTrue(f.fb.calls.single().second.closed)
    }
}
