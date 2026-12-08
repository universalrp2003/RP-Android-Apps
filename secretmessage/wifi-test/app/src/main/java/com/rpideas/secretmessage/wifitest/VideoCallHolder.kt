package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.EglBase
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSink
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Session owns invitation signaling; media capture remains foreground-only. No Activity is retained. */
internal class VideoCallHolder private constructor(
    context: Context,
    private val session: LanChatSession,
    val handle: VerifiedVideoChannel.Handle,
) : AutoCloseable {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val resumed = AtomicBoolean(false)
    private val permissionPrompt = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private val activePeers = AtomicInteger(0)
    @Volatile private var videoPeer: VideoMediaPeer? = null
    private val mutableAudioDiagnostics = MutableStateFlow<VideoAudioDiagnostics?>(null)
    val audioDiagnostics: StateFlow<VideoAudioDiagnostics?> = mutableAudioDiagnostics.asStateFlow()
    private var lastAudioSample = 0L
    private val audio = session.audioUseGate.newLease()
    private val mutableState = MutableStateFlow(VideoCallCoordinator.State())
    // Phones still start on loudspeaker; TVs keep Android's default route, like working voice calls.
    // A television may play through HDMI or another non-speaker communication device.
    private val speakerRoute = VoiceSpeakerRoute(AndroidVoiceSpeakerRoute(app))
    private var speakerHeld = false
    private val mutableSpeaker = MutableStateFlow(false)
    val speaker: StateFlow<Boolean> = mutableSpeaker.asStateFlow()
    val state: StateFlow<VideoCallCoordinator.State> = mutableState.asStateFlow()
    private val mutableFront = MutableStateFlow(true)
    val front: StateFlow<Boolean> = mutableFront.asStateFlow()
    private val frameSeen = AtomicBoolean(false)
    private val mutableRemoteFrame = MutableStateFlow(false)
    val remoteFrame: StateFlow<Boolean> = mutableRemoteFrame.asStateFlow()
    @Volatile private var graphics: EglBase? = null
    @Volatile var localRenderer: SurfaceViewRenderer? = null
        private set
    @Volatile var remoteRenderer: SurfaceViewRenderer? = null
        private set
    private val incoming = AndroidIncomingVoiceAlert(app, video = true)
    private val ringback = AndroidRingbackTone(app)
    private var ringing = false
    private var calling = false

    /**
     * Video needs the microphone; the camera is optional.
     *
     * Requiring both was what kept a television out of every video call: a TV has no camera, the
     * permission can never be granted, `prepare()` failed, and the other phone was told the call had
     * ended. `hasCamera` is reported separately so the screen can say "no camera" instead of
     * "connection failed".
     */
    private fun permissions(): Boolean =
        ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED


    /**
     * Whether this device has a camera at all, independent of whether permission was granted.
     *
     * Used to decide whether to ask for the camera permission. A television has no camera, so
     * asking there produces a dialog that can never succeed — and previously a call that could
     * never start.
     */
    fun hasCamera(): Boolean =
        app.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    private fun cameraPermitted(): Boolean = hasCamera() &&
        ContextCompat.checkSelfPermission(app, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    private fun callsAllowed(): Boolean = session.features.choices.value.calls &&
        !AppSwitches.blocked(AppSwitches.frozen(app), AppSwitches.Action.RECEIVE_CALL_ALERT)
    private fun canCapture(): Boolean = VideoForegroundPolicy.canCapture(resumed.get(), permissions(),
        callsAllowed(), closed.get(), session.videoSignals.handle() == handle)
    private fun canSignal(): Boolean = VideoForegroundPolicy.canSignal(resumed.get(), permissionPrompt.get(),
        state.value.invitation.phase, permissions(), callsAllowed(), closed.get())
    private val coordinator = VideoCallCoordinator(session.videoSignals, handle, SystemClock::elapsedRealtime,
        ::canSignal, VideoCallCoordinator.MediaFactory { initiator, events ->
            val root = graphics ?: return@MediaFactory null
            val local = localRenderer ?: return@MediaFactory null
            val remote = remoteRenderer ?: return@MediaFactory null
            activePeers.incrementAndGet()
            // Select the call route after both people accepted but before WebRTC opens audio.
            // Some devices do not reliably switch a running AudioTrack to a new route.
            if (!RingPresentation.isTelevision(app)) applyVideoSpeaker(true)
            // A device without a camera still joins: it just does not publish a video track.
            // Audio and video capture are authorized independently after the connection.
            val peer = VideoMediaPeer.start(app, initiator, true, true, true, ::canCapture, events,
                {}, { front -> main.post { if (!closed.get()) { mutableFront.value = front; local.setMirror(front) } } }, root.eglBaseContext)
            if (peer == null) { activePeers.decrementAndGet(); return@MediaFactory null }
            videoPeer = peer
            // Track actual frames as well as optional status hints so older peers without those
            // hints still show their video rather than a permanent waiting overlay.
            val remoteSink = VideoSink { frame ->
                remote.onFrame(frame)
                if (frameSeen.compareAndSet(false, true)) main.post {
                    if (!closed.get()) mutableRemoteFrame.value = true
                }
            }
            peer.setSinks(local, remoteSink)
            object : VideoCallCoordinator.Media by peer {
                override fun closeWhenReleased(onReleased: () -> Unit) {
                    peer.closeWhenReleased {
                        if (videoPeer === peer) videoPeer = null
                        activePeers.decrementAndGet()
                        onReleased()
                        main.post { releaseGraphicsIfClosed() }
                    }
                }
            }
        }, audio, { next ->
            mutableState.value = next
            if (!next.connected) mutableAudioDiagnostics.value = null
            if (!next.connecting && !next.connected) applyVideoSpeaker(false)
            // Feed the connection-check screen a real outcome rather than a separate guess.
            session.report.noteCallState("video", next.connected, next.connecting, next.error)
            session.report.callDiagnostics("video", next.setup.media)
            // Keep alert state and UI objects on the main thread.
            main.post {
                if (!next.connected || next.remoteCamera == VideoCallCoordinator.RemoteCamera.OFF ||
                    next.remoteCamera == VideoCallCoordinator.RemoteCamera.UNAVAILABLE) {
                    frameSeen.set(false); mutableRemoteFrame.value = false; remoteRenderer?.clearImage()
                }
                updateAlerts()
                if (next.error == "closed") close()
            }
        }, ::hasCamera, ::cameraPermitted)
    private val timer = object : Runnable {
        override fun run() {
            if (closed.get()) return
            coordinator.tick()
            val peer = videoPeer
            val now = SystemClock.elapsedRealtime()
            if (peer != null && state.value.connected && now - lastAudioSample >= 3_000L) {
                lastAudioSample = now
                peer.sampleAudio { diagnostics ->
                    if (!closed.get() && videoPeer === peer && state.value.connected) mutableAudioDiagnostics.value = diagnostics
                }
            }
            if (!closed.get()) main.postDelayed(this, 1_000)
        }
    }
    private fun updateAlerts() {
        if (closed.get()) return
        val next = state.value
        val incomingCall = callsAllowed() && next.invitation.phase == VideoInvitation.Phase.RINGING_IN
        val outgoingCall = resumed.get() && next.invitation.phase in setOf(VideoInvitation.Phase.PROBING, VideoInvitation.Phase.RINGING_OUT)
        if (incomingCall != ringing) { ringing = incomingCall; if (ringing) incoming.start() else incoming.stop() }
        if (outgoingCall != calling) { calling = outgoingCall; if (calling) ringback.start() else ringback.stop() }
        if (next.invitation.phase == VideoInvitation.Phase.ENDED) {
            localRenderer?.clearImage(); remoteRenderer?.clearImage()
        }
    }
    /** Called on main, only after an explicit start/accept and the microphone permission. */
    fun prepare(): Boolean {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!canCapture()) return false
        if (graphics != null) return true
        var root: EglBase? = null
        var local: SurfaceViewRenderer? = null
        var remote: SurfaceViewRenderer? = null
        return try {
            val created = EglBase.create()
            root = created
            local = SurfaceViewRenderer(app).also { it.init(created.eglBaseContext, null); it.setMirror(true); it.setZOrderMediaOverlay(true) }
            remote = SurfaceViewRenderer(app).also { it.init(created.eglBaseContext, null) }
            graphics = created; localRenderer = local; remoteRenderer = remote
            true
        } catch (_: Exception) {
            runCatching { local?.release() }; runCatching { remote?.release() }; runCatching { root?.release() }
            false
        }
    }
    fun setPermissionPrompt(value: Boolean) { permissionPrompt.set(value) }
    fun setResumed(value: Boolean) {
        resumed.set(value)
        if (!value && state.value.invitation.phase in setOf(VideoInvitation.Phase.PROBING,
                VideoInvitation.Phase.RINGING_OUT, VideoInvitation.Phase.ACCEPTED) &&
            (!permissionPrompt.get() || state.value.invitation.phase == VideoInvitation.Phase.ACCEPTED)) coordinator.foregroundLost()
        main.post { updateAlerts() }
    }
    fun isResumed() = resumed.get() && !closed.get()
    fun isCurrent() = !closed.get() && session.videoSignals.handle() == handle
    fun owns(other: LanChatSession) = session === other
    fun protectsChatFromTimeout() = !closed.get() && (audio.held() || state.value.invitation.phase !in
        setOf(VideoInvitation.Phase.IDLE, VideoInvitation.Phase.ENDED))
    fun start(): Boolean = canCapture() && prepare() && coordinator.start(ByteArray(16).also { SecureRandom().nextBytes(it) }
        .joinToString("") { "%02x".format(it.toInt() and 255) })
    fun accept(): Boolean = canCapture() && prepare() && coordinator.accept()
    fun decline() = coordinator.decline()
    fun hangup() = coordinator.hangup()
    fun mute(value: Boolean) = coordinator.mute(value)
    fun cameraOff() = coordinator.turnCameraOff()
    fun cameraOn() = coordinator.turnCameraOn()
    fun switchCamera() = coordinator.switchCamera()
    /** Keep the selected route for setup and the connected call; release it on teardown. */
    @Synchronized private fun applyVideoSpeaker(enabled: Boolean): Boolean {
        if (enabled == speakerHeld) return true
        val ok = runCatching { speakerRoute.setSpeaker(enabled) }.getOrDefault(false)
        if (ok) { speakerHeld = enabled; mutableSpeaker.value = enabled }
        return ok
    }
    /** Explicit user override; switching off returns routing to Android. */
    @Synchronized fun setSpeaker(enabled: Boolean): Boolean =
        !closed.get() && state.value.connected && applyVideoSpeaker(enabled)

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        resumed.set(false); permissionPrompt.set(false); main.removeCallbacks(timer)
        // Always hand the audio route back, whoever took it last.
        applyVideoSpeaker(false)
        coordinator.hangup(); coordinator.shutdown()
        incoming.close(); ringback.close()
        main.post { releaseGraphicsIfClosed() }
        VideoCallHolders.remove(this)
    }
    private fun releaseGraphicsIfClosed() {
        if (!closed.get() || activePeers.get() != 0) return
        localRenderer?.let { runCatching { it.release() } }; localRenderer = null
        remoteRenderer?.let { runCatching { it.release() } }; remoteRenderer = null
        graphics?.let { runCatching { it.release() } }; graphics = null
    }
    companion object {
        fun create(context: Context, session: LanChatSession, handle: VerifiedVideoChannel.Handle): VideoCallHolder? {
            val holder = VideoCallHolder(context, session, handle)
            if (!holder.coordinator.attach()) { holder.close(); return null }
            holder.main.postDelayed(holder.timer, 1_000)
            return holder
        }
    }
}

internal object VideoCallHolders {
    @Volatile private var current: VideoCallHolder? = null
    private val mutableCurrent = MutableStateFlow<VideoCallHolder?>(null)
    val active: StateFlow<VideoCallHolder?> = mutableCurrent.asStateFlow()
    @Synchronized fun obtain(context: Context, session: LanChatSession, handle: VerifiedVideoChannel.Handle): VideoCallHolder? {
        current?.let { if (it.handle == handle && it.isCurrent() && it.owns(session)) return it else it.close() }
        return VideoCallHolder.create(context, session, handle)?.also { current = it; mutableCurrent.value = it }
    }
    fun hasOngoingCall(session: LanChatSession): Boolean = current?.let { it.owns(session) && it.protectsChatFromTimeout() } == true
    fun disableCalls(session: LanChatSession) { current?.takeIf { it.owns(session) }?.hangup() }
    @Synchronized fun remove(holder: VideoCallHolder) {
        if (current === holder) { current = null; mutableCurrent.value = null }
    }
}
