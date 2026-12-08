package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test
import java.util.ArrayDeque
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class VideoCallCoordinatorTest {
    private val id = "0123456789abcdef0123456789abcdef"
    private val pin = "0123456789abcdef " + "ab".repeat(32)
    private val hash = (1..32).joinToString(":") { "%02X".format(it) }
    private val sdp get() = "v=0\r\na=fingerprint:sha-256 $hash\r\na=setup:actpass\r\n" +
        "m=audio 9 UDP/TLS/RTP/SAVPF 111\r\na=rtcp-mux\r\nm=video 9 UDP/TLS/RTP/SAVPF 96\r\na=rtcp-mux\r\n"

    private class FakeMedia(val events: VideoCallCoordinator.MediaEvents) : VideoCallCoordinator.Media {
        var started = 0; var stops = 0; var switches = 0; var closed = 0; var muted = false; var cameraOk = true; var stopOk = true; var audioStarted = 0
        var releaseImmediately = true; var released: (() -> Unit)? = null; var samples = 0
        var beforeCameraStart: (() -> Unit)? = null
        @Volatile var captureThread: String? = null
        val descriptions = mutableListOf<VideoCallCoordinator.DescriptionType>()
        override fun description(type: VideoCallCoordinator.DescriptionType, sdp: String) { descriptions.add(type) }
        override fun candidate(mid: String, line: Int, text: String) = Unit
        override fun startAudio(): Boolean { audioStarted++; return true }
        override fun startFrontCamera(): Boolean {
            if (!cameraOk) return false
            captureThread = Thread.currentThread().name
            beforeCameraStart?.invoke()
            started++; return true
        }
        override fun switchCamera(): Boolean { switches++; return true }
        override fun stopCamera(): Boolean { stops++; return stopOk }
        override fun mute(value: Boolean) { muted = value }
        override fun sampleDiagnostics() { samples++ }
        override fun closeWhenReleased(onReleased: () -> Unit) { stops++; closed++; if (releaseImmediately) onReleased() else released = onReleased }
    }
    private class Factory : VideoCallCoordinator.MediaFactory {
        val calls = mutableListOf<FakeMedia>()
        override fun open(initiator: Boolean, events: VideoCallCoordinator.MediaEvents): VideoCallCoordinator.Media = FakeMedia(events).also { calls.add(it) }
    }
    private class ManualExecutor : Executor {
        private val tasks = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) { tasks.addLast(command) }
        val size: Int get() = tasks.size
        fun runNext() { tasks.removeFirst().run() }
        fun runAll() { while (tasks.isNotEmpty()) runNext() }
    }
    private inner class Fixture(captureExecutor: Executor = Executor { it.run() }) {
        var time = 100L; var allowA = true; var allowB = true; var backgroundB = false
        var bPhase = VideoInvitation.Phase.IDLE
        var cameraA = true; var cameraB = true; var permissionA = true; var permissionB = true
        var afterAState: (VideoCallCoordinator.State) -> Unit = {}
        val toA = ArrayDeque<String>(); val toB = ArrayDeque<String>()
        var beforeASend: (VideoInvitationCodec.Signal) -> Unit = {}
        val a = VerifiedVideoChannel { encoded ->
            VideoInvitationCodec.decode(encoded)?.let { beforeASend(it) }
            toB.add(encoded); true
        }
        val b = VerifiedVideoChannel { toA.add(it); true }
        val fa = Factory(); val fb = Factory(); val ga = AudioUseGate(); val gb = AudioUseGate()
        val ca = VideoCallCoordinator(a, a.openVerified(pin)!!, { time }, { allowA }, fa, ga.newLease(), { afterAState(it) }, { cameraA }, { permissionA }, captureExecutor)
        val cb = VideoCallCoordinator(b, b.openVerified(pin)!!, { time }, {
            allowB && VideoForegroundPolicy.canSignal(!backgroundB, false, bPhase, true, true, false)
        }, fb, gb.newLease(), { bPhase = it.invitation.phase }, { cameraB }, { permissionB }, captureExecutor)
        init { assertTrue(ca.attach()); assertTrue(cb.attach()) }
        fun pump() {
            repeat(20) {
                while (toA.isNotEmpty()) a.receive(toA.removeFirst())
                while (toB.isNotEmpty()) b.receive(toB.removeFirst())
                if (toA.isEmpty() && toB.isEmpty()) return
            }
            error("unexpected loop")
        }
        fun inviteAndAccept() {
            assertTrue(ca.start(id)); pump()
            assertEquals(VideoInvitation.Phase.RINGING_IN, cb.snapshot().invitation.phase)
            assertTrue(fa.calls.isEmpty()); assertTrue(fb.calls.isEmpty())
            assertTrue(cb.accept()); pump()
        }
        fun descriptions() {
            fa.calls.single().events.description(VideoCallCoordinator.DescriptionType.OFFER, sdp); pump()
            fb.calls.single().events.description(VideoCallCoordinator.DescriptionType.ANSWER, sdp); pump()
        }
        fun close() { ca.shutdown(); cb.shutdown(); a.close(); b.close() }
    }

    @Test fun setupCountsAndMediaDiagnosticsSurviveFailureWithoutRawCandidateData() {
        val f = Fixture(); f.inviteAndAccept()
        val a = f.fa.calls.single(); val b = f.fb.calls.single()
        f.ca.tick(); assertEquals(1, a.samples)
        f.descriptions()
        a.events.candidate("audio", 0, "candidate:1 1 udp 1 192.0.2.1 123 typ host")
        f.pump()
        b.events.candidate("audio", 0, "candidate:2 1 udp 1 192.0.2.2 456 typ srflx raddr 192.0.2.1 rport 123")
        f.pump()
        assertEquals(1, f.ca.snapshot().setup.descriptionsSent)
        assertEquals(1, f.ca.snapshot().setup.descriptionsReceived)
        assertEquals(1, f.ca.snapshot().setup.candidatesSent)
        assertEquals(1, f.ca.snapshot().setup.candidatesReceived)
        assertEquals(1, f.ca.snapshot().setup.reflexiveReceived)
        val diagnostics = DirectMediaDiagnostics(
            iceState = DirectIceState.FAILED,
            connectionState = DirectConnectionState.FAILED,
            dtlsState = DirectDtlsState.CONNECTFAILED,
            pairsTotal = 4,
            pairsFailed = 4,
            statsAvailable = true,
        )
        a.events.diagnostics(diagnostics)
        assertEquals(diagnostics, f.ca.snapshot().setup.media)
        a.events.failed()
        assertEquals("V02", f.ca.snapshot().setup.failureCode)
        assertEquals(diagnostics, f.ca.snapshot().setup.media)
        assertFalse(f.ca.snapshot().setup.toString().contains("192.0.2"))
        f.close()
    }

    @Test fun camerasStartFrontOnlyAfterBothConsentDescriptionsAndConnection() {
        val f = Fixture(); f.inviteAndAccept()
        val a = f.fa.calls.single(); val b = f.fb.calls.single()
        assertEquals(0, a.started); assertEquals(0, b.started)
        f.descriptions(); assertEquals(listOf(VideoCallCoordinator.DescriptionType.ANSWER), a.descriptions)
        assertEquals(listOf(VideoCallCoordinator.DescriptionType.OFFER), b.descriptions)
        a.events.connected(); b.events.connected()
        assertEquals(1, a.started); assertEquals(1, b.started)
        assertTrue(f.ca.snapshot().cameraOn); assertTrue(f.cb.snapshot().connected)
        a.events.connected(); assertEquals(1, a.started)
        assertTrue(f.ca.switchCamera()); assertEquals(1, a.switches)
        f.ca.turnCameraOff(); assertFalse(f.ca.snapshot().cameraOn); assertFalse(f.ca.switchCamera())
        assertTrue(f.ca.turnCameraOn()); assertEquals(2, a.started)
        f.ca.mute(true); assertTrue(a.muted)
        f.close()
    }

    @Test fun foregroundLossStopsCaptureClosesBothAndLateCallbacksCannotRestart() {
        val f = Fixture(); f.inviteAndAccept(); f.descriptions()
        val a = f.fa.calls.single(); val b = f.fb.calls.single()
        a.events.connected(); b.events.connected()
        f.allowA = false; f.ca.foregroundLost(); f.pump()
        assertEquals(1, a.closed); assertEquals(1, b.closed); assertTrue(a.stops > 0); assertTrue(b.stops > 0)
        assertFalse(f.ca.snapshot().connected); assertFalse(f.cb.snapshot().cameraOn)
        a.events.connected(); b.events.connected(); assertEquals(1, a.started); assertEquals(1, b.started)
        f.close()
    }

    @Test fun foregroundLossDisablesMediaBeforeSendingEnd() {
        val f = Fixture(); f.inviteAndAccept(); f.descriptions()
        val media = f.fa.calls.single(); media.events.connected()
        var checked = false
        f.beforeASend = { signal ->
            if (signal.kind == VideoInvitationCodec.Kind.END) {
                assertEquals(1, media.closed)
                assertTrue(media.stops > 0)
                checked = true
            }
        }
        f.allowA = false; f.ca.foregroundLost()
        assertTrue(checked); f.pump(); f.close()
    }

    @Test fun invalidRemoteDescriptionAndEarlyConnectedFailClosedWithoutCamera() {
        val f = Fixture(); f.inviteAndAccept()
        val a = f.fa.calls.single(); a.events.connected(); f.pump()
        assertEquals(0, a.started); assertEquals("description", f.ca.snapshot().error)
        assertEquals(VideoInvitation.Phase.ENDED, f.cb.snapshot().invitation.phase); f.close()
        val g = Fixture(); g.inviteAndAccept()
        val offer = VideoInvitationCodec.Signal(VideoInvitationCodec.Kind.OFFER, id, text = "v=0\r\nm=video 9 RTP/AVP 0\r\n")
        g.b.receive(VideoInvitationCodec.encode(offer)); g.pump()
        assertEquals("description", g.cb.snapshot().error); assertEquals(0, g.fb.calls.single().started); g.close()
    }

    @Test fun deniedPermissionOldPeerTimeoutAndStaleSessionNeverOpenCamera() {
        val f = Fixture(); f.allowA = false; assertFalse(f.ca.start(id)); assertTrue(f.fa.calls.isEmpty())
        f.allowA = true; assertTrue(f.ca.start(id)); f.time += 15_000; f.ca.tick()
        assertEquals(VideoInvitation.Failure.TIMEOUT, f.ca.snapshot().invitation.failure); assertTrue(f.fa.calls.isEmpty())
        f.a.close(); assertFalse(f.ca.start(id)); f.close()
    }

    @Test fun failedReleaseKeepsExclusiveAudioLeaseUntilConfirmedClosed() {
        val f = Fixture(); f.inviteAndAccept(); f.descriptions()
        val a = f.fa.calls.single(); a.events.connected(); a.releaseImmediately = false
        f.ca.hangup(); f.pump()
        val note = f.ga.newLease(); assertFalse(note.acquire()); assertFalse(f.ca.start(id))
        assertNotNull(a.released); a.released!!.invoke(); assertTrue(note.acquire()); note.release()
        assertTrue(f.ca.start(id)); f.close()
    }

    @Test fun incomingInvitationCanRingBeforeMediaOrPermission() {
        val f = Fixture(); f.backgroundB = true
        assertTrue(f.ca.start(id)); f.pump()
        assertEquals(VideoInvitation.Phase.RINGING_IN, f.cb.snapshot().invitation.phase)
        assertTrue(f.fb.calls.isEmpty())
        val lease = f.gb.newLease()
        assertTrue(lease.acquire()); lease.release() // no audio reserved merely by ringing
        f.cb.decline(); f.pump()
        assertEquals(VideoInvitation.Failure.DECLINED, f.ca.snapshot().invitation.failure)
        assertTrue(f.fb.calls.isEmpty()); f.close()
    }

    @Test fun cameraLessPeerKeepsAudioAndReceivesVideoInEitherCallDirection() {
        for (cameraLessCaller in listOf(true, false)) {
            val f = Fixture()
            f.cameraA = !cameraLessCaller; f.cameraB = cameraLessCaller
            f.inviteAndAccept(); f.descriptions()
            val a = f.fa.calls.single(); val b = f.fb.calls.single()
            a.events.connected(); b.events.connected(); f.pump()
            assertTrue(f.ca.snapshot().connected); assertTrue(f.cb.snapshot().connected)
            assertEquals(1, a.audioStarted); assertEquals(1, b.audioStarted)
            assertEquals(if (cameraLessCaller) 0 else 1, a.started)
            assertEquals(if (cameraLessCaller) 1 else 0, b.started)
            assertEquals(if (cameraLessCaller) VideoCallCoordinator.RemoteCamera.ON else VideoCallCoordinator.RemoteCamera.UNAVAILABLE, f.ca.snapshot().remoteCamera)
            assertEquals(if (cameraLessCaller) VideoCallCoordinator.RemoteCamera.UNAVAILABLE else VideoCallCoordinator.RemoteCamera.ON, f.cb.snapshot().remoteCamera)
            val withCamera = if (cameraLessCaller) f.cb else f.ca
            val noCamera = if (cameraLessCaller) f.ca else f.cb
            withCamera.turnCameraOff(); f.pump()
            assertEquals(VideoCallCoordinator.RemoteCamera.OFF, noCamera.snapshot().remoteCamera)
            assertTrue(withCamera.turnCameraOn()); f.pump()
            assertEquals(VideoCallCoordinator.RemoteCamera.ON, noCamera.snapshot().remoteCamera)
            f.close()
        }
    }

    @Test fun deniedCameraPermissionKeepsCallAndAudioWithoutOpeningCamera() {
        val f = Fixture(); f.permissionB = false
        f.inviteAndAccept(); f.descriptions()
        val a = f.fa.calls.single(); val b = f.fb.calls.single()
        a.events.connected(); b.events.connected(); f.pump()
        assertTrue(f.ca.snapshot().connected); assertTrue(f.cb.snapshot().connected)
        assertEquals(1, a.started); assertEquals(0, b.started); assertEquals(1, b.audioStarted)
        assertFalse(f.cb.snapshot().cameraOn); assertFalse(f.cb.turnCameraOn())
        assertEquals(VideoCallCoordinator.RemoteCamera.OFF, f.ca.snapshot().remoteCamera)
        f.close()
    }

    @Test fun cameraStartFailureCanContinueOnlyAfterConfirmedCameraRelease() {
        val f = Fixture(); f.inviteAndAccept(); f.descriptions()
        val a = f.fa.calls.single(); a.cameraOk = false; a.events.connected(); f.pump()
        assertTrue(f.ca.snapshot().connected); assertFalse(f.ca.snapshot().cameraOn)
        assertEquals(1, a.audioStarted); assertEquals(1, a.stops)
        assertEquals(VideoCallCoordinator.RemoteCamera.OFF, f.cb.snapshot().remoteCamera)
        f.close()
    }

    @Test fun cameraFailureStopsCallRatherThanCapturingOrFallbackSilently() {
        val f = Fixture(); f.inviteAndAccept(); f.descriptions()
        val a = f.fa.calls.single(); a.cameraOk = false; a.stopOk = false; a.events.connected(); f.pump()
        assertEquals("camera", f.ca.snapshot().error); assertEquals(0, a.started); assertEquals(1, a.closed)
        assertEquals(VideoInvitation.Phase.ENDED, f.cb.snapshot().invitation.phase); f.close()
    }

    @Test fun duplicateConnectedWaitsForOneCaptureReservation() {
        val executor = ManualExecutor(); val f = Fixture(executor)
        f.inviteAndAccept(); f.descriptions()
        val a = f.fa.calls.single()
        a.events.connected(); a.events.connected()
        assertEquals(1, executor.size)
        executor.runAll()
        assertEquals(1, a.audioStarted); assertEquals(1, a.started)
        assertTrue(f.ca.snapshot().connected); f.close()
    }

    @Test fun rejectedCaptureExecutorFailsClosedWithoutStartingDevices() {
        val f = Fixture(Executor { throw RejectedExecutionException() })
        f.inviteAndAccept(); f.descriptions()
        val a = f.fa.calls.single(); a.events.connected(); f.pump()
        assertEquals("media", f.ca.snapshot().error)
        assertEquals(0, a.audioStarted); assertEquals(0, a.started); assertEquals(1, a.closed)
        f.close()
    }

    @Test fun releaseAndShutdownInvalidateQueuedConnectionCapture() {
        for (shutdown in listOf(false, true)) {
            val executor = ManualExecutor(); val f = Fixture(executor)
            f.inviteAndAccept(); f.descriptions()
            val a = f.fa.calls.single(); val b = f.fb.calls.single()
            a.events.connected(); b.events.connected()
            assertEquals(2, executor.size)
            if (shutdown) { f.ca.shutdown(); f.cb.shutdown() } else f.ca.hangup()
            f.pump(); executor.runAll()
            assertEquals(0, a.audioStarted); assertEquals(0, a.started)
            assertEquals(0, b.audioStarted); assertEquals(0, b.started)
            assertEquals(1, a.closed); assertEquals(1, b.closed)
            assertFalse(f.ca.snapshot().connected)
            if (shutdown) assertTrue(f.ga.newLease().acquire())
            f.close()
        }
    }

    @Test fun queuedCameraToggleCannotTouchAReplacementCall() {
        val executor = ManualExecutor(); val f = Fixture(executor)
        f.inviteAndAccept(); f.descriptions()
        val old = f.fa.calls.single()
        old.events.connected(); executor.runAll()
        f.ca.turnCameraOff(); assertEquals(1, executor.size)
        f.ca.hangup(); f.pump()
        assertTrue(f.ca.start(id)); f.pump()
        assertEquals(VideoInvitation.Phase.RINGING_IN, f.cb.snapshot().invitation.phase)
        assertTrue(f.cb.accept()); f.pump()
        val replacement = f.fa.calls[1]; val remote = f.fb.calls[1]
        replacement.events.description(VideoCallCoordinator.DescriptionType.OFFER, sdp); f.pump()
        remote.events.description(VideoCallCoordinator.DescriptionType.ANSWER, sdp); f.pump()
        replacement.events.connected(); executor.runAll()
        val stopsAfterClose = old.stops
        executor.runAll()
        assertEquals(stopsAfterClose, old.stops); assertEquals(0, old.switches)
        assertEquals(1, replacement.audioStarted); assertEquals(1, replacement.started)
        assertTrue(f.ca.snapshot().connected); f.close()
    }

    @Test fun cameraStartRechecksPermissionAfterItsTaskWasQueued() {
        val executor = ManualExecutor(); val f = Fixture(executor)
        f.inviteAndAccept(); f.descriptions()
        val a = f.fa.calls.single(); a.events.connected(); executor.runAll()
        f.ca.turnCameraOff(); executor.runAll()
        assertTrue(f.ca.turnCameraOn()); assertEquals(1, executor.size)
        f.permissionA = false; executor.runAll()
        assertEquals(1, a.started); assertFalse(f.ca.snapshot().cameraOn)
        assertTrue(f.ca.snapshot().connected); f.close()
    }

    @Test fun explicitCameraStartFailureRequiresConfirmedRelease() {
        for (stopOk in listOf(true, false)) {
            val f = Fixture(); f.inviteAndAccept(); f.descriptions()
            val a = f.fa.calls.single(); a.events.connected()
            f.ca.turnCameraOff()
            a.cameraOk = false; a.stopOk = stopOk
            assertTrue(f.ca.turnCameraOn())
            if (stopOk) {
                assertTrue(f.ca.snapshot().connected); assertFalse(f.ca.snapshot().cameraOn)
                assertEquals(2, a.stops) // initial camera-off plus failed-start cleanup
            } else {
                assertEquals("camera", f.ca.snapshot().error); assertEquals(1, a.closed)
            }
            f.close()
        }
    }

    @Test fun permissionLostDuringExplicitCameraStartEndsCallRatherThanLeavingCaptureOn() {
        val f = Fixture(); f.inviteAndAccept(); f.descriptions()
        val a = f.fa.calls.single(); a.events.connected()
        f.ca.turnCameraOff()
        a.beforeCameraStart = { f.permissionA = false }
        assertTrue(f.ca.turnCameraOn())
        assertEquals("permission", f.ca.snapshot().error)
        assertFalse(f.ca.snapshot().connected); assertEquals(1, a.closed)
        f.close()
    }

    @Test fun cameraStartRunsOffTheCallerAndOutsideTheCoordinatorMonitor() {
        val executor = Executors.newSingleThreadExecutor { Thread(it, "test-video-capture") }
        val entered = CountDownLatch(1); val release = CountDownLatch(1); val connected = CountDownLatch(1)
        try {
            val f = Fixture(executor); f.inviteAndAccept(); f.descriptions()
            val a = f.fa.calls.single()
            f.afterAState = { if (it.connected) connected.countDown() }
            a.beforeCameraStart = { entered.countDown(); release.await(5, TimeUnit.SECONDS) }
            a.events.connected()
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            assertNotEquals(Thread.currentThread().name, a.captureThread)
            val readFinished = AtomicBoolean(false)
            val reader = Thread { f.ca.snapshot(); readFinished.set(true) }
            reader.start(); reader.join(1_000)
            assertTrue("coordinator monitor held during camera start", readFinished.get())
            release.countDown(); reader.join(1_000)
            assertTrue(connected.await(5, TimeUnit.SECONDS))
            assertTrue(f.ca.snapshot().connected)
            f.close()
        } finally {
            release.countDown(); executor.shutdownNow()
        }
    }

    @Test fun injectedCaptureExecutorRemainsOwnedByTheCaller() {
        val executor = Executors.newSingleThreadExecutor()
        try {
            val f = Fixture(executor); f.close()
            assertFalse(executor.isShutdown)
        } finally { executor.shutdownNow() }
    }
}
