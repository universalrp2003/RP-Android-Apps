package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.VideoSink
import org.webrtc.VideoTrack
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** One real media adapter and one raw WebRTC peer on the emulator. No MLS or two real phones. */
@RunWith(AndroidJUnit4::class)
class VideoMediaIntegrationNativeTest {
    @Test fun syntheticFrontCameraFramesReachAnotherNativePeerAndClose() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(PackageManager.PERMISSION_GRANTED, ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA))
        assertEquals(PackageManager.PERMISSION_GRANTED, ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO))
        VoiceWebRtcRuntime.initialize(context)
        val egl = EglBase.create()
        val factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .createPeerConnectionFactory()
        val candidatesToA = ConcurrentLinkedQueue<IceCandidate>()
        val candidatesToB = ConcurrentLinkedQueue<IceCandidate>()
        val localDescription = AtomicReference<String>()
        val localConnected = AtomicBoolean(false)
        val remoteConnected = AtomicBoolean(false)
        val failed = AtomicBoolean(false)
        val frames = CountDownLatch(1)
        val remoteTrack = AtomicReference<VideoTrack>()
        val sink = VideoSink { frames.countDown() }
        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) = Unit
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidate(candidate: IceCandidate?) { if (candidate != null) candidatesToA.add(candidate) }
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onAddStream(stream: MediaStream?) = Unit
            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(channel: DataChannel?) { channel?.close() }
            override fun onRenegotiationNeeded() = Unit
            override fun onConnectionChange(state: PeerConnection.PeerConnectionState?) {
                if (state == PeerConnection.PeerConnectionState.CONNECTED) remoteConnected.set(true)
                if (state == PeerConnection.PeerConnectionState.FAILED) failed.set(true)
            }
            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track() as? VideoTrack ?: return
                remoteTrack.set(track); track.addSink(sink)
            }
        }
        val b = requireNotNull(factory.createPeerConnection(emptyList(), observer))
        val bAudioSource = factory.createAudioSource(MediaConstraints())
        val bAudioTrack = factory.createAudioTrack("remote-voice", bAudioSource)
        b.setAudioRecording(false)
        val allowed = AtomicBoolean(true)
        val events = object : VideoCallCoordinator.MediaEvents {
            override fun description(type: VideoCallCoordinator.DescriptionType, sdp: String) {
                if (type != VideoCallCoordinator.DescriptionType.OFFER || VideoSdpPolicy.authenticatedFingerprint(sdp) == null) failed.set(true)
                else localDescription.set(sdp)
            }
            override fun candidate(mid: String, line: Int, text: String) { candidatesToB.add(IceCandidate(mid, line, text)) }
            override fun connected() { localConnected.set(true) }
            override fun failed() { failed.set(true) }
        }
        val a = requireNotNull(VideoMediaPeer.start(context, true, true, true, true, { allowed.get() }, events, {}, {}))
        fun await(label: String, timeout: Long, test: () -> Boolean) {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeout)
            while (!test() && !failed.get() && System.nanoTime() < deadline) Thread.sleep(20)
            assertTrue(label, !failed.get() && test())
        }
        fun setDescription(sdp: SessionDescription, local: Boolean) {
            val done = CountDownLatch(1); val ok = AtomicBoolean(false)
            val callback = object : SdpObserver {
                override fun onCreateSuccess(value: SessionDescription?) = Unit
                override fun onCreateFailure(error: String?) = Unit
                override fun onSetSuccess() { ok.set(true); done.countDown() }
                override fun onSetFailure(error: String?) { done.countDown() }
            }
            if (local) b.setLocalDescription(callback, sdp) else b.setRemoteDescription(callback, sdp)
            assertTrue("Description setup timed out", done.await(20, TimeUnit.SECONDS)); assertTrue("Description rejected", ok.get())
        }
        try {
            await("Offer was not created", 25) { localDescription.get() != null }
            setDescription(SessionDescription(SessionDescription.Type.OFFER, localDescription.get()), false)
            // After the remote description, attach a return audio track to its audio transceiver.
            assertNotNull("Could not add return audio", b.addTrack(bAudioTrack, listOf("call")))
            val answer = AtomicReference<SessionDescription>(); val answerDone = CountDownLatch(1)
            b.createAnswer(object : SdpObserver {
                override fun onCreateSuccess(value: SessionDescription?) { answer.set(value); answerDone.countDown() }
                override fun onCreateFailure(error: String?) { answerDone.countDown() }
                override fun onSetSuccess() = Unit
                override fun onSetFailure(error: String?) = Unit
            }, MediaConstraints())
            assertTrue("Answer creation timed out", answerDone.await(20, TimeUnit.SECONDS))
            val description = requireNotNull(answer.get())
            assertNotNull(VideoSdpPolicy.authenticatedFingerprint(description.description))
            setDescription(description, true)
            a.description(VideoCallCoordinator.DescriptionType.ANSWER, description.description)
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(40)
            while ((!localConnected.get() || !remoteConnected.get()) && !failed.get() && System.nanoTime() < deadline) {
                while (true) { val c = candidatesToA.poll() ?: break; a.candidate(c.sdpMid, c.sdpMLineIndex, c.sdp) }
                while (true) { val c = candidatesToB.poll() ?: break; assertTrue(b.addIceCandidate(c)) }
                Thread.sleep(20)
            }
            assertFalse("Native peer failed", failed.get())
            assertTrue("Local transport did not connect", localConnected.get())
            assertTrue("Remote transport did not connect", remoteConnected.get())
            // Connected ICE/video alone is not proof that audio RTP is flowing. The emulator does
            // not prove audible speech or speaker routing; exercise the native video audio sender
            // and a camera-less receiving peer separately from the camera frame test.
            assertTrue("Video microphone track did not start", a.startAudio())
            b.setAudioRecording(true)
            val localAudio = AtomicReference<VideoAudioDiagnostics>()
            val remoteAudio = AtomicReference<VideoAudioDiagnostics>()
            val audioDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
            while (((localAudio.get()?.sent ?: 0L) == 0L || (remoteAudio.get()?.received ?: 0L) == 0L ||
                    (remoteAudio.get()?.sent ?: 0L) == 0L || (localAudio.get()?.received ?: 0L) == 0L) &&
                !failed.get() && System.nanoTime() < audioDeadline) {
                a.sampleAudio { localAudio.set(it) }
                b.getStats { report -> remoteAudio.set(VideoAudioDiagnostics.from(report.statsMap.values.map { it.type to it.members })) }
                Thread.sleep(500)
            }
            assertTrue("No audio packets sent by video peer", (localAudio.get()?.sent ?: 0L) > 0L)
            assertTrue("No audio packets received by camera-less peer", (remoteAudio.get()?.received ?: 0L) > 0L)
            assertTrue("No return audio packets sent by camera-less peer", (remoteAudio.get()?.sent ?: 0L) > 0L)
            assertTrue("No return audio packets received by video peer", (localAudio.get()?.received ?: 0L) > 0L)
            assertTrue("Front camera did not start", a.startFrontCamera())
            assertTrue("Remote peer saw no synthetic video", frames.await(25, TimeUnit.SECONDS))
            assertTrue("Camera did not stop", a.stopCamera())
        } finally {
            allowed.set(false)
            val released = CountDownLatch(1)
            a.closeWhenReleased { released.countDown() }
            assertTrue("Media not released", released.await(30, TimeUnit.SECONDS))
            remoteTrack.get()?.removeSink(sink)
            b.setAudioRecording(false); b.close(); b.dispose(); bAudioTrack.dispose(); bAudioSource.dispose(); factory.dispose(); egl.release()
        }
    }
}
