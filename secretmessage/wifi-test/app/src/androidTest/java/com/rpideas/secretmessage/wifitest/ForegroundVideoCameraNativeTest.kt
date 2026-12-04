package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.webrtc.EglBase
import org.webrtc.PeerConnectionFactory

/** Tests the denied-camera boundary only; it does not open a camera or prove physical video. */
@RunWith(AndroidJUnit4::class)
class ForegroundVideoCameraNativeTest {
    @Test fun peerCannotStartWithoutVideoConsentAndCameraPermission() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val events = object : VideoCallCoordinator.MediaEvents {
            override fun description(type: VideoCallCoordinator.DescriptionType, sdp: String) = Unit
            override fun candidate(mid: String, line: Int, text: String) = Unit
            override fun connected() = Unit
            override fun failed() = Unit
        }
        var eglCallbacks = 0
        fun open(verified: Boolean, local: Boolean, remote: Boolean, allowed: Boolean) = VideoMediaPeer.start(
            app, true, verified, local, remote, { allowed }, events, { eglCallbacks++ }, {})
        assertNull(open(false, true, true, true))
        assertNull(open(true, false, true, true))
        assertNull(open(true, true, false, true))
        assertNull(open(true, true, true, false))
        assertNull(open(true, true, true, true)) // Android camera permission has not been granted.
        assertEquals(0, eglCallbacks)
    }

    @Test fun noCameraPermissionCannotStartOrSwitchCapture() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        assertNotEquals(PackageManager.PERMISSION_GRANTED, ContextCompat.checkSelfPermission(app, Manifest.permission.CAMERA))
        VoiceWebRtcRuntime.initialize(app)
        val egl = EglBase.create()
        val factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
        val source = factory.createVideoSource(false)
        val track = factory.createVideoTrack("video-test", source)
        var failures = 0; var facingChanges = 0
        val camera = ForegroundVideoCamera(app, egl.eglBaseContext, source, track, { true }, { failures++ }, { facingChanges++ })
        try {
            assertFalse(track.enabled())
            assertFalse(camera.startFront())
            assertFalse(camera.switchCamera())
            assertFalse(track.enabled())
            assertEquals(0, failures); assertEquals(0, facingChanges)
            assertTrue(camera.stop())
        } finally {
            camera.stop(); track.dispose(); source.dispose(); factory.dispose(); egl.release()
        }
    }
}
