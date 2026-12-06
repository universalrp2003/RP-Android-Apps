package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.EglBase
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Foreground-only WebRTC camera resource, owned by the candidate video media peer.
 *
 * The owner must serialize operations on its media worker, call startFront only after local and
 * peer VIDEO consent, authenticated DTLS connection, and current permission checks; call stop on
 * pause, lock, permission loss, disconnect or hangup. `allowed` must recheck that entire gate.
 * The supplied source, track and EGL context remain owned by the media peer. `onFailure` and
 * `onFacingChanged` run on WebRTC threads and MUST post back to the owner's serial worker; they
 * must not synchronously call stop(), which blocks waiting for camera teardown. Never log camera
 * names, WebRTC errors, images or frames. A false stop result is not proof the camera was released.
 */
internal class ForegroundVideoCamera(
    context: Context,
    private val eglContext: EglBase.Context,
    private val source: VideoSource,
    private val track: VideoTrack,
    private val allowed: () -> Boolean,
    private val onFailure: () -> Unit,
    private val onFacingChanged: (Boolean) -> Unit,
) {
    private val app = context.applicationContext
    private val epoch = AtomicLong()
    // Held only while enabling/disabling the track, never while waiting for camera shutdown.
    private val trackGate = Any()
    private val active = AtomicBoolean(false)
    private val switching = AtomicBoolean(false)
    private var enumerator: CameraEnumerator? = null
    private var capturer: CameraVideoCapturer? = null
    private var helper: SurfaceTextureHelper? = null
    private var captureRequested = false
    @Volatile private var frontFacing = true

    init {
        // A new WebRTC track is enabled by default; keep it disabled until capture is authorized.
        track.setEnabled(false)
        check(!track.enabled()) { "Video track could not be disabled" }
    }

    private fun permitted(): Boolean = runCatching {
        allowed() && ContextCompat.checkSelfPermission(app, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    /** Prefer the front camera; a rear-only device can still share its available camera. */
    @Synchronized fun startFront(): Boolean {
        if (!permitted() || capturer != null || helper != null) return false
        val generation = epoch.incrementAndGet()
        return try {
            val devices: CameraEnumerator = if (Camera2Enumerator.isSupported(app)) Camera2Enumerator(app) else Camera1Enumerator(true)
            val selected = devices.deviceNames.firstOrNull { devices.isFrontFacing(it) }
                ?: devices.deviceNames.firstOrNull() ?: return false
            enumerator = devices
            val camera = devices.createCapturer(selected, events(generation)) ?: run { enumerator = null; return false }
            capturer = camera
            val texture = SurfaceTextureHelper.create("SecretVideoCamera", eglContext) ?: run { stop(); return false }
            helper = texture
            camera.initialize(texture, app, source.capturerObserver)
            if (!permitted()) { stop(); return false }
            frontFacing = devices.isFrontFacing(selected)
            runCatching { onFacingChanged(frontFacing) }
            active.set(true)
            captureRequested = true // even a partially failed start must be stopped before release
            camera.startCapture(640, 480, 24)
            val enabled = synchronized(trackGate) {
                if (active.get() && epoch.get() == generation && permitted()) {
                    track.setEnabled(true); track.enabled()
                } else false
            }
            if (!enabled) { stop(); return false }
            true
        } catch (_: Exception) {
            stop()
            false
        }
    }

    /** An explicit user action; no silent switch if the other facing is unavailable. */
    @Synchronized fun switchCamera(): Boolean {
        if (!permitted() || !active.get() || !switching.compareAndSet(false, true)) return false
        val camera = capturer
        val devices = enumerator
        val target = if (camera != null && devices != null) devices.deviceNames.firstOrNull {
            if (frontFacing) devices.isBackFacing(it) else devices.isFrontFacing(it)
        } else null
        if (camera == null || target == null) { switching.set(false); return false }
        val generation = epoch.get()
        return try {
            camera.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                    if (active.get() && epoch.get() == generation) {
                        frontFacing = isFrontCamera; switching.set(false); runCatching { onFacingChanged(isFrontCamera) }
                    }
                }
                override fun onCameraSwitchError(errorDescription: String?) {
                    if (active.get() && epoch.get() == generation) switching.set(false)
                }
            }, target)
            true
        } catch (_: Exception) { switching.set(false); false }
    }

    /** Prevent new outgoing frames immediately; the owner must still call stop to close camera. */
    fun suspendFrames(): Boolean = synchronized(trackGate) {
        active.set(false); epoch.incrementAndGet(); switching.set(false)
        // WebRTC can return false when the track was already disabled; inspect actual state.
        runCatching { track.setEnabled(false); !track.enabled() }.getOrDefault(false)
    }

    /**
     * Disables the sending track, then synchronously stops and releases the capturer and helper.
     * A false result keeps outstanding references for retry and must keep the camera/audio lease.
     */
    @Synchronized fun stop(): Boolean {
        var success = suspendFrames()
        val camera = capturer
        if (camera != null && captureRequested) {
            val stopped = try { camera.stopCapture(); true }
                catch (_: InterruptedException) { Thread.currentThread().interrupt(); false }
                catch (_: Exception) { false }
            if (!stopped) return false
            captureRequested = false
        }
        if (camera != null) {
            if (runCatching { camera.dispose(); true }.getOrDefault(false)) capturer = null else success = false
        }
        // Do not destroy the helper while the capturer might still own it.
        if (capturer == null) {
            helper?.let { if (runCatching { it.dispose(); true }.getOrDefault(false)) helper = null else success = false }
        }
        if (capturer == null && helper == null) enumerator = null
        return success && capturer == null && helper == null
    }

    private fun events(generation: Long) = object : CameraVideoCapturer.CameraEventsHandler {
        private fun failed() {
            val notify = synchronized(trackGate) {
                if (active.get() && epoch.get() == generation) {
                    active.set(false)
                    // The owner must still stop and dispose even if disabling the track fails.
                    runCatching { track.setEnabled(false) }
                    true
                } else false
            }
            if (notify) runCatching { onFailure() }
        }
        override fun onCameraError(errorDescription: String?) = failed()
        override fun onCameraDisconnected() = failed()
        override fun onCameraFreezed(errorDescription: String?) = failed()
        override fun onCameraOpening(cameraName: String?) = Unit
        override fun onFirstFrameAvailable() = Unit
        override fun onCameraClosed() = Unit
    }
}
