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
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean

/** Privacy-safe categories only; never include native error text, addresses or SDP. */
internal enum class VoiceMediaFailure(val code: String) {
    INITIALIZATION("M01"), MICROPHONE("M02"), LOCAL_DESCRIPTION("M03"), REMOTE_DESCRIPTION("M04"),
    CANDIDATE("M05"), TRANSPORT("M06"), INTERNAL("M07"),
    INITIAL_DISCONNECTED("M08"), TRANSPORT_FAILED("M09"), TRANSPORT_CLOSED("M10")
}

/**
 * Candidate audio-only WebRTC adapter, connected to the foreground chat controls.
 *
 * The owner MUST construct it only after a verified MLS session, explicit consent on both phones,
 * local Android microphone permission and a foreground-safe lifecycle. SDP and ICE callbacks must
 * travel exclusively inside that same MLS session and be bound to the peer and call ID. The owner
 * must close on hangup, background/permission loss, timeout, failure and chat/session teardown.
 * Never call this from an unverified invitation. The caller supplies STUN plus any explicitly
 * enabled diagnostic TURN configuration, snapshotted for this call.
 */
internal class VoiceMediaPeer private constructor(
    private val context: Context,
    private val initiator: Boolean,
    private val iceServers: List<PeerConnection.IceServer>,
    private val callbacks: Callbacks,
) {
    interface Callbacks {
        /** Contains sensitive network information; send only over the verified MLS channel, never log. */
        fun localDescription(type: SessionDescription.Type, sdp: String)
        fun localCandidate(candidate: IceCandidate)
        fun connected()
        /** Generic failure only: never log SDP, IPs, credentials or user audio. */
        fun failed()
        fun failed(reason: VoiceMediaFailure) = failed()
        fun networkChanged() = failed()
        /** Local-only coarse states/counters; never raw stats, addresses, SDP or audio. */
        fun diagnostics(diagnostics: DirectMediaDiagnostics) = Unit
    }

    // Keep the executor's default shutdown policy: close() queues native disposal before
    // shutdown, and cancelling queued immediate work could leak the audio/camera lease.
    private val worker = ScheduledThreadPoolExecutor(1).apply { removeOnCancelPolicy = true }
    private val transport = InitialMediaTransport()
    @Volatile private var pendingGrace: ScheduledFuture<*>? = null
    private val closed = AtomicBoolean(false)
    private val releaseLock = Any()
    private var released = false
    private val releaseListeners = ArrayList<() -> Unit>()
    private var factory: PeerConnectionFactory? = null
    private var audioDevice: JavaAudioDeviceModule? = null
    private var peer: PeerConnection? = null
    private var source: AudioSource? = null
    private var track: AudioTrack? = null
    private var remoteSet = false
    private var descriptionStarted = false
    private var muted = false
    private val pendingIce = ArrayList<IceCandidate>()
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val diagnosticsLock = Any()
    private var latestDiagnostics = DirectMediaDiagnostics(turnConfigured = DirectVoiceIce.hasTurn(iceServers))
    private val statsInFlight = AtomicBoolean(false)

    private fun post(action: () -> Unit) {
        if (closed.get()) return
        try { worker.execute { if (!closed.get()) try { action() } catch (_: Exception) { fail(VoiceMediaFailure.INTERNAL) } } }
        catch (_: RejectedExecutionException) { /* closed concurrently */ }
    }
    private fun hasMicrophone() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Caller must confirm both people accepted and the current MLS peer is verified. */
    private fun initialize() = post {
        if (!hasMicrophone()) { fail(VoiceMediaFailure.MICROPHONE); return@post }
        watchDefaultNetwork()
        VoiceWebRtcRuntime.initialize(context)
        val audio = JavaAudioDeviceModule.builder(context).createAudioDeviceModule().also { audioDevice = it }
        val f = PeerConnectionFactory.builder().setAudioDeviceModule(audio).createPeerConnectionFactory().also { factory = it }
        val config = PeerConnection.RTCConfiguration(iceServers).apply { sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN }
        val connection = f.createPeerConnection(config, observer) ?: run { fail(VoiceMediaFailure.INITIALIZATION); return@post }
        peer = connection
        publishDiagnostics { it } // Publish the call's TURN snapshot even if setup fails before any observer event.
        // Neither negotiation nor track creation grants permission to capture. Keep recording off
        // until WebRTC has connected and verified the remote certificate against authenticated SDP.
        connection.setAudioRecording(false)
        val input = f.createAudioSource(MediaConstraints()).also { source = it }
        val microphone = f.createAudioTrack("voice", input).also { track = it; it.setEnabled(false) }
        if (connection.addTrack(microphone, listOf("voice")) == null) { fail(VoiceMediaFailure.INITIALIZATION); return@post }
        if (initiator) createDescription(offer = true)
    }

    /** Existing ICE credentials belong to one call. On a handover, discard them and ask for a
     * new explicit call rather than reusing stale candidates or silently restarting capture. */
    private fun watchDefaultNetwork() {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return
        val tracker = NetworkHandover<Network>()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (synchronized(tracker) { tracker.available(network) }) post { fail(networkChanged = true) }
            }
            override fun onLost(network: Network) {
                if (synchronized(tracker) { tracker.lost(network) }) post { fail(networkChanged = true) }
            }
            override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
                if (synchronized(tracker) { tracker.addresses(network, networkAddressSignature(properties)) })
                    post { fail(networkChanged = true) }
            }
        }
        networkCallback = callback
        runCatching { connectivity.registerDefaultNetworkCallback(callback) }.onFailure { networkCallback = null }
    }

    fun remoteDescription(type: SessionDescription.Type, sdp: String) = post {
        if (descriptionStarted || (initiator && type != SessionDescription.Type.ANSWER) ||
            (!initiator && type != SessionDescription.Type.OFFER) || VoiceSdpPolicy.authenticatedFingerprint(sdp) == null) {
            fail(VoiceMediaFailure.REMOTE_DESCRIPTION); return@post
        }
        val connection = peer ?: run { fail(VoiceMediaFailure.REMOTE_DESCRIPTION); return@post }
        descriptionStarted = true
        connection.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() = post {
                remoteSet = true
                pendingIce.forEach { if (!connection.addIceCandidate(it)) { fail(VoiceMediaFailure.CANDIDATE); return@post } }
                pendingIce.clear()
                if (!initiator) createDescription(offer = false)
            }
            override fun onSetFailure(error: String?) = post { fail(VoiceMediaFailure.REMOTE_DESCRIPTION) }
        }, SessionDescription(type, sdp))
    }

    fun remoteCandidate(mid: String, line: Int, value: String) = post {
        // Strict signal decoding happens before this adapter; keep an independent bound too.
        if (mid.isEmpty() || mid.length > 128 || line !in 0..255 || value.isEmpty() || value.length > 2048 ||
            value.any { it == '\n' || it == '\r' || it == '\u0000' }) { fail(VoiceMediaFailure.CANDIDATE); return@post }
        val c = IceCandidate(mid, line, value)
        if (remoteSet) { if (peer?.addIceCandidate(c) != true) fail(VoiceMediaFailure.CANDIDATE) }
        else if (pendingIce.size < 64) pendingIce.add(c) else fail(VoiceMediaFailure.CANDIDATE)
    }

    /** Called by the coordinator timer while setup or an established call is active. */
    fun sampleDiagnostics() = post { requestDiagnosticsStats() }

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
        if (!closed.get()) runCatching { callbacks.diagnostics(next) }
    }

    fun mute(value: Boolean) = post {
        muted = value
        if (!hasMicrophone()) { fail(VoiceMediaFailure.MICROPHONE); return@post }
        track?.setEnabled(!value && peer?.connectionState() == PeerConnection.PeerConnectionState.CONNECTED)
    }

    private fun createDescription(offer: Boolean) {
        val connection = peer ?: run { fail(VoiceMediaFailure.LOCAL_DESCRIPTION); return }
        val callback = object : SimpleSdpObserver() {
            override fun onCreateSuccess(description: SessionDescription?) = post {
                if (description == null || VoiceSdpPolicy.authenticatedFingerprint(description.description) == null) { fail(VoiceMediaFailure.LOCAL_DESCRIPTION); return@post }
                connection.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() = post { callbacks.localDescription(description.type, description.description) }
                    override fun onSetFailure(error: String?) = post { fail(VoiceMediaFailure.LOCAL_DESCRIPTION) }
                }, description)
            }
            override fun onCreateFailure(error: String?) = post { fail(VoiceMediaFailure.LOCAL_DESCRIPTION) }
        }
        if (offer) connection.createOffer(callback, MediaConstraints()) else connection.createAnswer(callback, MediaConstraints())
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
        override fun onIceCandidate(candidate: IceCandidate?) { if (candidate != null) post { callbacks.localCandidate(candidate) } }
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
        override fun onAddStream(stream: MediaStream?) = Unit
        override fun onRemoveStream(stream: MediaStream?) = Unit
        override fun onDataChannel(channel: DataChannel?) { channel?.close() }
        override fun onRenegotiationNeeded() = Unit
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
                    if (!remoteSet) { fail(VoiceMediaFailure.REMOTE_DESCRIPTION); return@post }
                    if (!hasMicrophone()) { fail(VoiceMediaFailure.MICROPHONE); return@post }
                    peer?.setAudioRecording(true)
                    track?.setEnabled(!muted)
                    callbacks.connected()
                }
                is InitialMediaTransport.Action.Wait -> {
                    // Before the first CONNECTED state, neither the recorder nor the track is on.
                    // Never keep capture alive through a disconnection after an established call.
                    pendingGrace = worker.schedule({
                        if (!closed.get() && transport.expired(action.token)) fail(VoiceMediaFailure.INITIAL_DISCONNECTED)
                    }, InitialMediaTransport.GRACE_MS, TimeUnit.MILLISECONDS)
                }
                is InitialMediaTransport.Action.Stop -> fail(when (action.state) {
                    InitialMediaTransport.State.FAILED -> VoiceMediaFailure.TRANSPORT_FAILED
                    InitialMediaTransport.State.CLOSED -> VoiceMediaFailure.TRANSPORT_CLOSED
                    else -> VoiceMediaFailure.TRANSPORT
                })
                InitialMediaTransport.Action.None -> Unit
            }
        }
    }

    /** Invoke only after the serial worker has released the native audio device. */
    fun closeWhenReleased(onReleased: () -> Unit) {
        val alreadyReleased = synchronized(releaseLock) {
            if (released) true else { releaseListeners.add(onReleased); false }
        }
        if (alreadyReleased) runCatching { onReleased() } else close()
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        pendingGrace?.cancel(false)
        try { worker.execute { dispose() } } catch (_: RejectedExecutionException) { }
        worker.shutdown()
    }
    private fun fail(reason: VoiceMediaFailure = VoiceMediaFailure.INTERNAL, networkChanged: Boolean = false) {
        if (!closed.compareAndSet(false, true)) return
        pendingGrace?.cancel(false)
        dispose(); worker.shutdown()
        runCatching { if (networkChanged) callbacks.networkChanged() else callbacks.failed(reason) }
    }
    private fun dispose() {
        // Release on the same serial executor. No network, audio or credential logging.
        networkCallback?.let { callback ->
            runCatching { context.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(callback) }
        }
        networkCallback = null
        runCatching { track?.setEnabled(false) }
        runCatching { peer?.setAudioRecording(false) }
        runCatching { peer?.close() }; runCatching { peer?.dispose() }; peer = null
        runCatching { track?.dispose() }; track = null
        runCatching { source?.dispose() }; source = null
        runCatching { factory?.dispose() }; factory = null
        val audioReleased = runCatching { audioDevice?.release() }.isSuccess; audioDevice = null
        pendingIce.clear()
        // If native release fails, keep the audio lease held rather than starting another capture.
        if (audioReleased) {
            val listeners = synchronized(releaseLock) {
                released = true
                releaseListeners.toList().also { releaseListeners.clear() }
            }
            listeners.forEach { runCatching { it() } }
        }
    }

    companion object {
        /** Never bypass these gates; the OS permission check is repeated when audio connects. */
        fun start(context: Context, initiator: Boolean, iceServers: List<PeerConnection.IceServer>,
                  verifiedMlsPeer: Boolean, localAccepted: Boolean, remoteAccepted: Boolean,
                  callbacks: Callbacks): VoiceMediaPeer? {
            if (!verifiedMlsPeer || !localAccepted || !remoteAccepted ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return null
            return VoiceMediaPeer(context.applicationContext, initiator, iceServers.toList(), callbacks).also { it.initialize() }
        }
    }
}

private open class SimpleSdpObserver : SdpObserver {
    override fun onCreateSuccess(description: SessionDescription?) = Unit
    override fun onSetSuccess() = Unit
    override fun onCreateFailure(error: String?) = Unit
    override fun onSetFailure(error: String?) = Unit
}
