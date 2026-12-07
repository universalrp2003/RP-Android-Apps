package com.rpideas.secretmessage.wifitest

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Native startup only: no microphone, real phone, relay or audible call is exercised here. */
@RunWith(AndroidJUnit4::class)
class VoiceMediaNativeTest {
    @Test fun permissionAndConsentGateDoesNotStartCapture() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val callbacks = object : VoiceMediaPeer.Callbacks {
            override fun localDescription(type: SessionDescription.Type, sdp: String) = Unit
            override fun localCandidate(candidate: IceCandidate) = Unit
            override fun connected() = Unit
            override fun failed() = Unit
        }
        assertNull(VoiceMediaPeer.start(context, true, emptyList(), false, true, true, callbacks))
        assertNull(VoiceMediaPeer.start(context, true, emptyList(), true, false, true, callbacks))
        assertNull(VoiceMediaPeer.start(context, true, emptyList(), true, true, false, callbacks))
        // The debug APK requests RECORD_AUDIO but this test has not granted it.
        assertNull(VoiceMediaPeer.start(context, true, emptyList(), true, true, true, callbacks))
    }

    @Test fun webRtcGeneratesAudioOnlyFingerprintSdpWithoutRecording() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())
        val factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
        val peer = requireNotNull(factory.createPeerConnection(emptyList(), object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) = Unit
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidate(candidate: IceCandidate?) = Unit
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onAddStream(stream: MediaStream?) = Unit
            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(channel: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
        }))
        try {
            peer.setAudioRecording(false)
            peer.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO)
            val finished = CountDownLatch(1)
            var description: SessionDescription? = null
            peer.createOffer(object : SdpObserver {
                override fun onCreateSuccess(value: SessionDescription?) { description = value; finished.countDown() }
                override fun onCreateFailure(error: String?) { finished.countDown() }
                override fun onSetSuccess() = Unit
                override fun onSetFailure(error: String?) = Unit
            }, MediaConstraints())
            assertTrue("WebRTC offer timed out", finished.await(20, TimeUnit.SECONDS))
            assertNotNull("WebRTC did not create an SDP offer", description)
            assertNotNull("Generated audio offer failed secure SDP preflight", VoiceSdpPolicy.authenticatedFingerprint(description!!.description))
        } finally {
            peer.close(); peer.dispose(); factory.dispose()
        }
    }
    @Test fun twoNativePeersNegotiateEncryptedAudioOnlyWithoutMicrophone() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())
        val factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
        val connected = CountDownLatch(2)
        // WebRTC invokes observers on its own signaling threads. Never synchronously call a
        // peer from the other peer's ICE callback while holding the endpoint lock: the native
        // thread can wait for a callback that needs that same lock.
        val candidates = java.util.concurrent.Executors.newSingleThreadExecutor()
        val candidateFailure = java.util.concurrent.atomic.AtomicReference<String?>(null)
        class Endpoint {
            lateinit var peer: PeerConnection
            lateinit var other: Endpoint
            private var remoteReady = false
            private val queue = mutableListOf<IceCandidate>()
            private var seenConnected = false
            private var stopped = false
            private fun enqueue(candidate: IceCandidate) {
                candidates.execute {
                    try { if (!peer.addIceCandidate(candidate)) candidateFailure.compareAndSet(null, "ICE candidate rejected") }
                    catch (failure: Exception) { candidateFailure.compareAndSet(null, failure.toString()) }
                }
            }
            val observer = object : PeerConnection.Observer {
                override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) = Unit
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidate(candidate: IceCandidate?) { if (candidate != null) other.accept(candidate) }
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                override fun onAddStream(stream: MediaStream?) = Unit
                override fun onRemoveStream(stream: MediaStream?) = Unit
                override fun onDataChannel(channel: DataChannel?) = Unit
                override fun onRenegotiationNeeded() = Unit
                override fun onConnectionChange(state: PeerConnection.PeerConnectionState?) {
                    synchronized(this@Endpoint) {
                        if (state == PeerConnection.PeerConnectionState.CONNECTED && !seenConnected) {
                            seenConnected = true
                            connected.countDown()
                        }
                    }
                }
            }
            @Synchronized fun accept(candidate: IceCandidate) {
                if (stopped) return
                if (remoteReady) enqueue(candidate) else queue.add(candidate)
            }
            @Synchronized fun ready() {
                remoteReady = true
                queue.forEach { enqueue(it) }
                queue.clear()
            }
            @Synchronized fun stopCandidates() { stopped = true; queue.clear() }
        }
        fun description(peer: PeerConnection, offer: Boolean): SessionDescription {
            val latch = CountDownLatch(1)
            var result: SessionDescription? = null
            val observer = object : SdpObserver {
                override fun onCreateSuccess(value: SessionDescription?) { result = value; latch.countDown() }
                override fun onCreateFailure(error: String?) { latch.countDown() }
                override fun onSetSuccess() = Unit
                override fun onSetFailure(error: String?) = Unit
            }
            if (offer) peer.createOffer(observer, MediaConstraints()) else peer.createAnswer(observer, MediaConstraints())
            assertTrue("SDP creation timed out", latch.await(20, TimeUnit.SECONDS))
            return requireNotNull(result)
        }
        fun apply(peer: PeerConnection, value: SessionDescription, local: Boolean) {
            val latch = CountDownLatch(1)
            var ok = false
            val observer = object : SdpObserver {
                override fun onCreateSuccess(value: SessionDescription?) = Unit
                override fun onCreateFailure(error: String?) = Unit
                override fun onSetSuccess() { ok = true; latch.countDown() }
                override fun onSetFailure(error: String?) { latch.countDown() }
            }
            if (local) peer.setLocalDescription(observer, value) else peer.setRemoteDescription(observer, value)
            assertTrue("Setting SDP timed out", latch.await(20, TimeUnit.SECONDS))
            assertTrue("WebRTC rejected SDP", ok)
        }
        val a = Endpoint(); val b = Endpoint(); a.other = b; b.other = a
        a.peer = requireNotNull(factory.createPeerConnection(emptyList(), a.observer))
        b.peer = requireNotNull(factory.createPeerConnection(emptyList(), b.observer))
        try {
            a.peer.setAudioRecording(false); b.peer.setAudioRecording(false)
            a.peer.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO)
            val offer = description(a.peer, true)
            assertNotNull(VoiceSdpPolicy.authenticatedFingerprint(offer.description))
            apply(a.peer, offer, true); apply(b.peer, offer, false); b.ready()
            val answer = description(b.peer, false)
            assertNotNull(VoiceSdpPolicy.authenticatedFingerprint(answer.description))
            apply(b.peer, answer, true); apply(a.peer, answer, false); a.ready()
            assertTrue("Two local WebRTC peers did not connect", connected.await(35, TimeUnit.SECONDS))
            assertNull(candidateFailure.get())
        } finally {
            a.stopCandidates(); b.stopCandidates()
            candidates.shutdown()
            assertTrue("ICE worker did not stop", candidates.awaitTermination(20, TimeUnit.SECONDS))
            a.peer.close(); b.peer.close(); a.peer.dispose(); b.peer.dispose(); factory.dispose()
        }
    }

}
