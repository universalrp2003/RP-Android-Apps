package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import androidx.core.content.ContextCompat
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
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
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground-only audio/video WebRTC peer. Its owner binds signaling to a verified MLS peer/call,
 * requires both VIDEO consents and current camera/microphone permissions, and closes on foreground,
 * permission, session, network or consent loss. WebRTC verifies DTLS against authenticated SDP.
 * Renderer sinks may use a separately owned shared EGL root; its owner must retain that root until
 * this peer releases its context and detaches the sinks. No frames, SDP, identifiers, addresses,
 * camera names or native errors may be logged.
 */
internal class VideoMediaPeer private constructor(
    private val app: Context,
    private val initiator: Boolean,
    private val sharedEglContext: EglBase.Context?,
    private val iceServers: List<PeerConnection.IceServer>,
    private val allowed: () -> Boolean,
    private val events: VideoCallCoordinator.MediaEvents,
    private val onEglContext: (EglBase.Context) -> Unit,
    private val onFacingChanged: (Boolean) -> Unit,
) : VideoCallCoordinator.Media {
    // Keep the executor's default shutdown policy: close() queues native disposal before
    // shutdown, and cancelling queued immediate work could leak the audio/camera lease.
    private val worker = ScheduledThreadPoolExecutor(1).apply { removeOnCancelPolicy = true }
    private val transport = InitialMediaTransport()
    @Volatile private var pendingGrace: ScheduledFuture<*>? = null
    private val closed = AtomicBoolean(false)
    private val connected = AtomicBoolean(false)
    // Serializes audio start/mute only. Teardown never waits for this lock: the closed flag and
    // post-start checks make a racing audio start undo itself without blocking the UI thread.
    private val captureLock = Any()
    private val lock = Any()
    private var released = false
    private val listeners = ArrayList<() -> Unit>()
    private var factory: PeerConnectionFactory? = null
    private var audioDevice: JavaAudioDeviceModule? = null
    @Volatile private var peer: PeerConnection? = null
    private var egl: EglBase? = null
    private var audioSource: AudioSource? = null
    @Volatile private var audioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideo: VideoTrack? = null
    private var remoteVideo: VideoTrack? = null
    private var localSink: VideoSink? = null
    private var remoteSink: VideoSink? = null
    @Volatile private var camera: ForegroundVideoCamera? = null
    private var remoteSet = false
    private var descriptionStarted = false
    private var muted = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val pendingIce = ArrayList<IceCandidate>()
    private val diagnosticsLock = Any()
    private var latestDiagnostics = DirectMediaDiagnostics(turnConfigured = DirectVoiceIce.hasTurn(iceServers))
    private val statsInFlight = AtomicBoolean(false)

    /**
     * What this peer needs in order to keep a call open: the microphone, and the permission to use
     * it. The camera is checked separately by [cameraPermitted], because a television has none and
     * must still be able to take part.
     */
    private fun permitted(): Boolean = runCatching {
        !closed.get() && allowed() &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    /** True only when this device actually has a camera and may use it. */
    private fun cameraPermitted(): Boolean = hasCamera() &&
        ContextCompat.checkSelfPermission(app, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun hasCamera(): Boolean =
        app.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY)
    private fun post(action: () -> Unit) {
        if (closed.get()) return
        try { worker.execute { if (!closed.get()) try { action() } catch (_: Exception) { fail() } } }
        catch (_: RejectedExecutionException) { }
    }
    private fun initialize() = post {
        if (!permitted()) { fail(); return@post }
        watchNetwork()
        VoiceWebRtcRuntime.initialize(app)
        val graphics = (sharedEglContext?.let { EglBase.create(it, EglBase.CONFIG_PLAIN) } ?: EglBase.create()).also { egl = it }
        val audio = JavaAudioDeviceModule.builder(app).createAudioDeviceModule().also { audioDevice = it }
        val f = PeerConnectionFactory.builder().setAudioDeviceModule(audio)
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(graphics.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(graphics.eglBaseContext))
            .createPeerConnectionFactory().also { factory = it }
        // Match audio calls: STUN by default, plus TURN only after this phone's explicit test opt-in.
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        val connection = f.createPeerConnection(config, observer) ?: run { fail(); return@post }
        peer = connection; connection.setAudioRecording(false)
        publishDiagnostics { it } // Publish the call's TURN snapshot even if setup fails before any observer event.
        val audioInput = f.createAudioSource(MediaConstraints()).also { audioSource = it }
        val microphone = f.createAudioTrack("voice", audioInput).also { audioTrack = it; it.setEnabled(false); check(!it.enabled()) }
        val videoInput = f.createVideoSource(false).also { videoSource = it }
        val video = f.createVideoTrack("video", videoInput).also { localVideo = it; it.setEnabled(false); check(!it.enabled()) }
        if (connection.addTrack(microphone, listOf("call")) == null || connection.addTrack(video, listOf("call")) == null) { fail(); return@post }
        // No camera: skip the capture object entirely. The video track stays in the session but
        // disabled, so the call still connects and this side simply publishes nothing. A missing
        // camera must not be able to fail a call.
        if (hasCamera()) {
            // Constructing the disabled wrapper opens no camera. startFront rechecks permission.
            camera = ForegroundVideoCamera(app, graphics.eglBaseContext, videoInput, video,
                { permitted() && connected.get() }, { post { fail() } }, { facing -> post { onFacingChanged(facing) } })
        }
        if (!permitted()) { fail(); return@post }
        runCatching { onEglContext(graphics.eglBaseContext) }.onFailure { fail(); return@post }
        if (initiator) createDescription(true)
    }
    private fun watchNetwork() {
        val manager = app.getSystemService(ConnectivityManager::class.java) ?: return
        val tracker = NetworkHandover<Network>()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { if (synchronized(tracker) { tracker.available(network) }) post { fail() } }
            override fun onLost(network: Network) { if (synchronized(tracker) { tracker.lost(network) }) post { fail() } }
            override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
                if (synchronized(tracker) { tracker.addresses(network, networkAddressSignature(properties)) }) post { fail() }
            }
        }
        networkCallback = callback
        runCatching { manager.registerDefaultNetworkCallback(callback) }.onFailure { networkCallback = null }
    }

    override fun description(type: VideoCallCoordinator.DescriptionType, sdp: String) = post {
        val expected = if (initiator) VideoCallCoordinator.DescriptionType.ANSWER else VideoCallCoordinator.DescriptionType.OFFER
        if (!permitted() || descriptionStarted || type != expected || VideoSdpPolicy.authenticatedFingerprint(sdp) == null) { fail(); return@post }
        val connection = peer ?: run { fail(); return@post }
        descriptionStarted = true
        val nativeType = if (type == VideoCallCoordinator.DescriptionType.OFFER) SessionDescription.Type.OFFER else SessionDescription.Type.ANSWER
        connection.setRemoteDescription(object : VideoSdpObserver() {
            override fun onSetSuccess() = post {
                remoteSet = true
                pendingIce.forEach { if (!connection.addIceCandidate(it)) { fail(); return@post } }
                pendingIce.clear()
                if (!initiator) createDescription(false)
            }
            override fun onSetFailure(error: String?) = post { fail() }
        }, SessionDescription(nativeType, sdp))
    }
    override fun candidate(mid: String, line: Int, text: String) = post {
        if (!permitted() || mid.isEmpty() || mid.length > 128 || line !in 0..255 || text.isEmpty() || text.length > 2048 ||
            (mid + text).any { it == '\n' || it == '\r' || it == '\u0000' }) { fail(); return@post }
        val candidate = IceCandidate(mid, line, text)
        if (remoteSet) { if (peer?.addIceCandidate(candidate) != true) fail() }
        else if (pendingIce.size < 64) pendingIce.add(candidate) else fail()
    }
    private fun createDescription(offer: Boolean) {
        val connection = peer ?: run { fail(); return }
        val callback = object : VideoSdpObserver() {
            override fun onCreateSuccess(description: SessionDescription?) = post {
                if (!permitted() || description == null || VideoSdpPolicy.authenticatedFingerprint(description.description) == null) { fail(); return@post }
                connection.setLocalDescription(object : VideoSdpObserver() {
                    override fun onSetSuccess() = post {
                        val type = if (description.type == SessionDescription.Type.OFFER) VideoCallCoordinator.DescriptionType.OFFER else VideoCallCoordinator.DescriptionType.ANSWER
                        events.description(type, description.description)
                    }
                    override fun onSetFailure(error: String?) = post { fail() }
                }, description)
            }
            override fun onCreateFailure(error: String?) = post { fail() }
        }
        if (offer) connection.createOffer(callback, MediaConstraints()) else connection.createAnswer(callback, MediaConstraints())
    }
    /** Called by the coordinator timer during setup and while the call is connected. */
    override fun sampleDiagnostics() = post { requestDiagnosticsStats() }

    private fun requestDiagnosticsStats() {
        val connection = peer ?: return
        if (!statsInFlight.compareAndSet(false, true)) return
        runCatching {
            connection.getStats { report ->
                statsInFlight.set(false)
                val sample = runCatching {
                    DirectMediaDiagnostics.fromStats(report.statsMap.values.map {
                        DirectMediaStat(it.id, it.type, it.members)
                    })
                }.getOrNull() ?: return@getStats
                publishDiagnostics { it.withStats(sample) }
            }
        }.onFailure { statsInFlight.set(false) }
    }

    private fun publishDiagnostics(update: (DirectMediaDiagnostics) -> DirectMediaDiagnostics) {
        val next = synchronized(diagnosticsLock) {
            latestDiagnostics = update(latestDiagnostics)
            latestDiagnostics
        }
        if (!closed.get()) runCatching { events.diagnostics(next) }
    }

    private val observer = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) = post {
            if (state != null) publishDiagnostics { it.copy(iceState = DirectIceState.from(state.name)) }
        }
        override fun onIceConnectionReceivingChange(receiving: Boolean) = post {
            publishDiagnostics { it.copy(iceReceiving = receiving) }
        }
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = post {
            if (state != null) publishDiagnostics { it.copy(iceGatheringState = DirectIceGatheringState.from(state.name)) }
        }
        override fun onIceCandidate(candidate: IceCandidate?) { if (candidate != null) post { if (permitted()) events.candidate(candidate.sdpMid, candidate.sdpMLineIndex, candidate.sdp) else fail() } }
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
        override fun onAddStream(stream: MediaStream?) = Unit
        override fun onRemoveStream(stream: MediaStream?) = Unit
        override fun onDataChannel(channel: DataChannel?) { channel?.close() }
        override fun onRenegotiationNeeded() = Unit
        override fun onTrack(transceiver: RtpTransceiver?) {
            val video = transceiver?.receiver?.track() as? VideoTrack ?: return
            post {
                remoteSink?.let { sink -> remoteVideo?.removeSink(sink) }
                remoteVideo = video
                remoteSink?.let { sink -> video.addSink(sink) }
            }
        }
        override fun onConnectionChange(state: PeerConnection.PeerConnectionState?) = post {
            val kind = when (state) {
                PeerConnection.PeerConnectionState.NEW -> InitialMediaTransport.State.NEW
                PeerConnection.PeerConnectionState.CONNECTING -> InitialMediaTransport.State.CONNECTING
                PeerConnection.PeerConnectionState.CONNECTED -> InitialMediaTransport.State.CONNECTED
                PeerConnection.PeerConnectionState.DISCONNECTED -> InitialMediaTransport.State.DISCONNECTED
                PeerConnection.PeerConnectionState.FAILED -> InitialMediaTransport.State.FAILED
                PeerConnection.PeerConnectionState.CLOSED -> InitialMediaTransport.State.CLOSED
                null -> return@post
            }
            publishDiagnostics { it.copy(connectionState = DirectConnectionState.from(state?.name)) }
            requestDiagnosticsStats()
            val action = transport.changed(kind)
            if (kind != InitialMediaTransport.State.DISCONNECTED || action is InitialMediaTransport.Action.Wait) {
                pendingGrace?.cancel(false)
                pendingGrace = null
            }
            when (action) {
                InitialMediaTransport.Action.Connected -> {
                    if (!remoteSet || !permitted()) { fail(); return@post }
                    connected.set(true); events.connected()
                }
                is InitialMediaTransport.Action.Wait -> {
                    // No microphone or camera is started until the first CONNECTED event.
                    pendingGrace = worker.schedule({
                        if (!closed.get() && transport.expired(action.token)) fail()
                    }, InitialMediaTransport.GRACE_MS, TimeUnit.MILLISECONDS)
                }
                is InitialMediaTransport.Action.Stop -> fail()
                InitialMediaTransport.Action.None -> Unit
            }
        }
    }
    /** No recording or telemetry: local counters only while this permitted call is connected. */
    fun sampleAudio(callback: (VideoAudioDiagnostics) -> Unit) = post {
        if (!connected.get() || !permitted()) return@post
        peer?.getStats { report ->
            if (!closed.get() && connected.get()) {
                val values = report.statsMap.values.map { it.type to it.members }
                runCatching { callback(VideoAudioDiagnostics.from(values)) }
            }
        }
    }

    /** Sinks and their renderers remain owned by the UI; detach before releasing the EGL context. */
    fun setSinks(local: VideoSink?, remote: VideoSink?) = post {
        localSink?.let { localVideo?.removeSink(it) }; remoteSink?.let { remoteVideo?.removeSink(it) }
        localSink = local; remoteSink = remote
        local?.let { localVideo?.addSink(it) }; remote?.let { remoteVideo?.addSink(it) }
    }
    override fun startAudio(): Boolean = synchronized(captureLock) {
        if (!connected.get() || !permitted()) return@synchronized false
        try {
            peer?.setAudioRecording(true) ?: return@synchronized false
            val track = audioTrack ?: return@synchronized false
            track.setEnabled(!muted)
            // close() invalidates capture without waiting for a camera start. Undo a racing start.
            if (closed.get() || !connected.get() || !permitted()) {
                track.setEnabled(false); peer?.setAudioRecording(false); return@synchronized false
            }
            track.enabled() == !muted
        } catch (_: Exception) { false }
    }
    override fun startFrontCamera(): Boolean {
        if (!connected.get() || !permitted()) return false
        val device = camera ?: return false
        if (!device.startFront()) return false
        // Foreground/permission loss may race a blocking camera start. Never publish a stale track.
        if (!permitted() || !connected.get()) { device.stop(); return false }
        return true
    }
    override fun switchCamera(): Boolean = permitted() && connected.get() && camera?.switchCamera() == true
    override fun stopCamera(): Boolean = camera?.stop() == true
    override fun mute(value: Boolean) = post {
        val ok = synchronized(captureLock) {
            if (!permitted() || !connected.get()) false else {
                muted = value
                audioTrack?.let { it.setEnabled(!value); it.enabled() == !value } == true
            }
        }
        if (!ok && !closed.get()) fail()
    }
    override fun closeWhenReleased(onReleased: () -> Unit) {
        val done = synchronized(lock) { if (released) true else { listeners.add(onReleased); false } }
        if (done) runCatching { onReleased() } else close()
    }
    /** Stop outgoing audio and frames before asynchronously waiting for device teardown. */
    private fun disableCapture(): Boolean {
        if (!closed.compareAndSet(false, true)) return false
        connected.set(false)
        // Do not wait for a blocking camera start: atomically invalidate it and disable outgoing
        // tracks first. The camera's own track gate makes suspendFrames safe during startCapture().
        runCatching { audioTrack?.setEnabled(false) }
        runCatching { camera?.suspendFrames() }
        synchronized(captureLock) { runCatching { peer?.setAudioRecording(false) } }
        return true
    }
    private fun close() {
        if (!disableCapture()) return
        pendingGrace?.cancel(false)
        try { worker.execute { dispose() } } catch (_: RejectedExecutionException) { }
        worker.shutdown()
    }
    private fun fail() {
        if (!disableCapture()) return
        pendingGrace?.cancel(false)
        dispose(); worker.shutdown(); runCatching { events.failed() }
    }
    private fun dispose() {
        networkCallback?.let { callback -> runCatching { app.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(callback) } }
        networkCallback = null
        runCatching { audioTrack?.setEnabled(false) }; runCatching { peer?.setAudioRecording(false) }
        // Never release ownership if camera shutdown cannot be proven.
        if (camera?.stop() == false) return
        camera = null
        localSink?.let { sink -> runCatching { localVideo?.removeSink(sink) } }
        remoteSink?.let { sink -> runCatching { remoteVideo?.removeSink(sink) } }
        localSink = null; remoteSink = null; remoteVideo = null
        var success = true
        if (!runCatching { peer?.close(); peer?.dispose() }.isSuccess) success = false
        peer = null
        if (!runCatching { localVideo?.dispose() }.isSuccess) success = false
        localVideo = null
        if (!runCatching { videoSource?.dispose() }.isSuccess) success = false
        videoSource = null
        if (!runCatching { audioTrack?.dispose() }.isSuccess) success = false
        audioTrack = null
        if (!runCatching { audioSource?.dispose() }.isSuccess) success = false
        audioSource = null
        if (!runCatching { factory?.dispose() }.isSuccess) success = false
        factory = null
        if (!runCatching { audioDevice?.release() }.isSuccess) success = false
        audioDevice = null
        if (!runCatching { egl?.release() }.isSuccess) success = false
        egl = null
        pendingIce.clear()
        // Never release the shared audio lease after an unconfirmed native release.
        if (success) {
            val done = synchronized(lock) { released = true; listeners.toList().also { listeners.clear() } }
            done.forEach { runCatching { it() } }
        }
    }
    companion object {
        /** A denied or background request fails without creating a worker, camera or microphone. */
        fun start(context: Context, initiator: Boolean,
                  verifiedPeer: Boolean, localAcceptedVideo: Boolean, remoteAcceptedVideo: Boolean,
                  allowed: () -> Boolean, events: VideoCallCoordinator.MediaEvents,
                  onEglContext: (EglBase.Context) -> Unit, onFacingChanged: (Boolean) -> Unit,
                  sharedEglContext: EglBase.Context? = null,
                  iceServers: List<PeerConnection.IceServer> = DirectVoiceIce.servers(DirectTurnSettings.configuration())): VideoMediaPeer? {
            val app = context.applicationContext
            // The microphone is the baseline; a camera is optional.
            //
            // This used to require CAMERA as well, so a television — which has no camera and never
            // will — could not join a video call at all, and the sender saw "Video call ended". A
            // TV can receive video and send audio perfectly well. Whether this side publishes a
            // camera track is decided inside the peer, not here.
            if (!verifiedPeer || !localAcceptedVideo || !remoteAcceptedVideo ||
                ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
                !runCatching { allowed() }.getOrDefault(false)) return null
            return VideoMediaPeer(app, initiator, sharedEglContext, iceServers, allowed, events, onEglContext, onFacingChanged).also { it.initialize() }
        }
    }
}

private open class VideoSdpObserver : SdpObserver {
    override fun onCreateSuccess(description: SessionDescription?) = Unit
    override fun onSetSuccess() = Unit
    override fun onCreateFailure(error: String?) = Unit
    override fun onSetFailure(error: String?) = Unit
}
