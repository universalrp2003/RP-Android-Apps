package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.ConcurrentLinkedQueue

/** Real WebRTC adapters on one emulator. Signaling is in-memory, not real MLS or two phones. */
@RunWith(AndroidJUnit4::class)
class VoiceCallIntegrationNativeTest {
    @Test fun twoCoordinatorsNegotiateAndCloseThroughRealNativeAdapters() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assertEquals(PackageManager.PERMISSION_GRANTED, ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO))
        val callbacks = object : VoiceMediaPeer.Callbacks {
            override fun localDescription(type: org.webrtc.SessionDescription.Type, sdp: String) = Unit
            override fun localCandidate(candidate: org.webrtc.IceCandidate) = Unit
            override fun connected() = Unit
            override fun failed() = Unit
        }
        // Even with Android permission, neither missing consent nor an unverified chat starts media.
        assertNull(VoiceMediaPeer.start(context, true, emptyList(), false, true, true, callbacks))
        assertNull(VoiceMediaPeer.start(context, true, emptyList(), true, false, true, callbacks))
        assertNull(VoiceMediaPeer.start(context, true, emptyList(), true, true, false, callbacks))
        val toA = ConcurrentLinkedQueue<String>()
        val toB = ConcurrentLinkedQueue<String>()
        val a = VerifiedVoiceChannel { toB.add(it); true }
        val b = VerifiedVoiceChannel { toA.add(it); true }
        val ca = VoiceCallCoordinator(a, a.openVerified("0123456789abcdef " + "ab".repeat(32))!!,
            SystemClock::elapsedRealtime, { true }, WebRtcVoiceMediaFactory(context, emptyList()), {})
        val cb = VoiceCallCoordinator(b, b.openVerified("fedcba9876543210 " + "cd".repeat(32))!!,
            SystemClock::elapsedRealtime, { true }, WebRtcVoiceMediaFactory(context, emptyList()), {})
        fun pump() {
            while (true) a.receive(toA.poll() ?: break)
            while (true) b.receive(toB.poll() ?: break)
        }
        fun await(description: String, timeoutMs: Long, condition: () -> Boolean) {
            val deadline = SystemClock.elapsedRealtime() + timeoutMs
            while (SystemClock.elapsedRealtime() < deadline) {
                pump()
                if (condition()) return
                if (ca.snapshot().error != null || cb.snapshot().error != null) break
                Thread.sleep(20)
            }
            fail("$description: caller=${ca.snapshot().error}, callee=${cb.snapshot().error}")
        }
        try {
            assertTrue(ca.attach()); assertTrue(cb.attach())
            assertTrue(ca.start("0123456789abcdef0123456789abcdef"))
            await("incoming invitation", 5_000) { cb.snapshot().handshake.phase == VoiceHandshake.Phase.RINGING_IN }
            assertFalse(ca.snapshot().connected); assertFalse(cb.snapshot().connected)
            assertTrue(cb.accept())
            await("native peers connected", 35_000) { ca.snapshot().connected && cb.snapshot().connected }
            // Upstream forbids global initialization with live factories; this must be a no-op.
            repeat(3) { VoiceWebRtcRuntime.initialize(context) }
            ca.mute(true)
            assertTrue(ca.snapshot().muted)
            ca.hangup()
            await("callee saw hangup", 5_000) { cb.snapshot().handshake.phase == VoiceHandshake.Phase.ENDED }
            assertFalse(ca.snapshot().connected); assertFalse(cb.snapshot().connected)
        } finally {
            ca.shutdown(); cb.shutdown(); a.close(); b.close()
        }
    }
}
