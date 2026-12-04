package com.rpideas.secretmessage.wifitest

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
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Two native WebRTC peers on one emulator, with no camera, mic recording or real signaling. */
@RunWith(AndroidJUnit4::class)
class VideoSdpNativeTest {
    @Test fun nativeVideoOfferAnswerAndLocalTransportWithoutCapture() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        VoiceWebRtcRuntime.initialize(context)
        val egl = EglBase.create()
        val factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .createPeerConnectionFactory()
        val toA = ConcurrentLinkedQueue<IceCandidate>()
        val toB = ConcurrentLinkedQueue<IceCandidate>()
        val stateA = AtomicReference<PeerConnection.PeerConnectionState>()
        val stateB = AtomicReference<PeerConnection.PeerConnectionState>()
        fun observer(outgoing: ConcurrentLinkedQueue<IceCandidate>, state: AtomicReference<PeerConnection.PeerConnectionState>) = object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) = Unit
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidate(candidate: IceCandidate?) { if (candidate != null) outgoing.add(candidate) }
            override fun onConnectionChange(value: PeerConnection.PeerConnectionState?) { state.set(value) }
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onAddStream(stream: MediaStream?) = Unit
            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(channel: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
        }
        val a = requireNotNull(factory.createPeerConnection(emptyList(), observer(toB, stateA)))
        val b = requireNotNull(factory.createPeerConnection(emptyList(), observer(toA, stateB)))
        fun description(peer: PeerConnection, offer: Boolean): SessionDescription {
            val done = CountDownLatch(1); var value: SessionDescription? = null
            val callback = object : SdpObserver {
                override fun onCreateSuccess(description: SessionDescription?) { value = description; done.countDown() }
                override fun onCreateFailure(error: String?) { done.countDown() }
                override fun onSetSuccess() = Unit
                override fun onSetFailure(error: String?) = Unit
            }
            if (offer) peer.createOffer(callback, MediaConstraints()) else peer.createAnswer(callback, MediaConstraints())
            assertTrue("SDP creation timed out", done.await(20, TimeUnit.SECONDS))
            return requireNotNull(value)
        }
        fun set(peer: PeerConnection, sdp: SessionDescription, local: Boolean) {
            val done = CountDownLatch(1); var success = false
            val callback = object : SdpObserver {
                override fun onCreateSuccess(description: SessionDescription?) = Unit
                override fun onCreateFailure(error: String?) = Unit
                override fun onSetSuccess() { success = true; done.countDown() }
                override fun onSetFailure(error: String?) { done.countDown() }
            }
            if (local) peer.setLocalDescription(callback, sdp) else peer.setRemoteDescription(callback, sdp)
            assertTrue("SDP setup timed out", done.await(20, TimeUnit.SECONDS)); assertTrue("SDP rejected", success)
        }
        try {
            a.setAudioRecording(false); b.setAudioRecording(false)
            assertNotNull(a.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO))
            assertNotNull(a.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO))
            val offer = description(a, true)
            assertNotNull("Video offer rejected by policy", VideoSdpPolicy.authenticatedFingerprint(offer.description))
            assertNull(VoiceSdpPolicy.authenticatedFingerprint(offer.description))
            set(a, offer, true); set(b, offer, false)
            val answer = description(b, false)
            assertNotNull("Video answer rejected by policy", VideoSdpPolicy.authenticatedFingerprint(answer.description))
            assertNull(VoiceSdpPolicy.authenticatedFingerprint(answer.description))
            set(b, answer, true); set(a, answer, false)
            // In-memory signaling and host ICE only: this doesn't test MLS, STUN or real phones.
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(35)
            while (System.nanoTime() < deadline &&
                (stateA.get() != PeerConnection.PeerConnectionState.CONNECTED || stateB.get() != PeerConnection.PeerConnectionState.CONNECTED)) {
                while (true) { val c = toA.poll() ?: break; assertTrue(a.addIceCandidate(c)) }
                while (true) { val c = toB.poll() ?: break; assertTrue(b.addIceCandidate(c)) }
                if (stateA.get() == PeerConnection.PeerConnectionState.FAILED || stateB.get() == PeerConnection.PeerConnectionState.FAILED) break
                Thread.sleep(20)
            }
            assertEquals("Caller transport did not connect", PeerConnection.PeerConnectionState.CONNECTED, stateA.get())
            assertEquals("Callee transport did not connect", PeerConnection.PeerConnectionState.CONNECTED, stateB.get())
        } finally {
            a.close(); b.close(); a.dispose(); b.dispose(); factory.dispose(); egl.release()
        }
    }
}
