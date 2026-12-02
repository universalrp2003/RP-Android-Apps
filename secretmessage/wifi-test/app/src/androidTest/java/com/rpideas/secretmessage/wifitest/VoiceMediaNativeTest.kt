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
        // The candidate explicitly removes RECORD_AUDIO, so even three true flags cannot open it.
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
}
