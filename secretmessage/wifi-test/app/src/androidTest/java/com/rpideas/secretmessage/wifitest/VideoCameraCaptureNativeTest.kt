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
import org.webrtc.VideoSink
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** The emulator's synthetic front camera only. Not a device, rear camera, rendering or call test. */
@RunWith(AndroidJUnit4::class)
class VideoCameraCaptureNativeTest {
    @Test fun explicitPermissionStartsFrontCaptureAndStopDisablesIt() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(PackageManager.PERMISSION_GRANTED, ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA))
        VoiceWebRtcRuntime.initialize(context)
        val egl = EglBase.create()
        val factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
        val source = factory.createVideoSource(false)
        val track = factory.createVideoTrack("camera-test", source)
        val allowed = AtomicBoolean(false)
        val failure = AtomicBoolean(false)
        val frames = CountDownLatch(1)
        val sink = VideoSink { frames.countDown() }
        track.addSink(sink)
        val camera = ForegroundVideoCamera(context, egl.eglBaseContext, source, track,
            { allowed.get() }, { failure.set(true) }, {})
        try {
            assertFalse(camera.startFront())
            assertFalse(track.enabled())
            allowed.set(true)
            assertTrue("Synthetic front camera could not start", camera.startFront())
            assertTrue("No synthetic front-camera frame", frames.await(20, TimeUnit.SECONDS))
            assertFalse("Camera failed", failure.get())
            allowed.set(false)
            assertTrue("Camera did not stop", camera.stop())
            assertFalse(track.enabled())
            assertFalse(camera.startFront())
        } finally {
            allowed.set(false); camera.stop(); track.removeSink(sink); track.dispose(); source.dispose(); factory.dispose(); egl.release()
        }
    }
}
