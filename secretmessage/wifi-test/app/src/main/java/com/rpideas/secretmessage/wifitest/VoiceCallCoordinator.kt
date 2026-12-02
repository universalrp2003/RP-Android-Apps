package com.rpideas.secretmessage.wifitest

import org.webrtc.IceCandidate
import org.webrtc.SessionDescription

/**
 * Candidate direct-call orchestration for one verified MLS session. No TURN relay is configured.
 * Caller must serialize lifecycle/permission updates and call [shutdown] on app background,
 * permission loss, peer/session close and process/service teardown. No audio is stored here.
 */
internal class VoiceCallCoordinator(
    private val channel: VerifiedVoiceChannel,
    private val handle: VerifiedVoiceChannel.Handle,
    private val now: () -> Long,
    private val canUseMicrophone: () -> Boolean,
    private val mediaFactory: MediaFactory,
    private val onState: (State) -> Unit,
) : VerifiedVoiceChannel.Listener {
    interface Media {
        fun description(type: SessionDescription.Type, sdp: String)
        fun candidate(mid: String, line: Int, text: String)
        fun mute(value: Boolean)
        fun close()
    }
    interface MediaEvents {
        fun description(type: SessionDescription.Type, sdp: String)
        fun candidate(mid: String, line: Int, text: String)
        fun connected()
        fun failed()
    }
    fun interface MediaFactory { fun open(initiator: Boolean, events: MediaEvents): Media? }
    data class State(val handshake: VoiceHandshake.State = VoiceHandshake.State(), val connecting: Boolean = false,
                     val connected: Boolean = false, val error: String? = null, val muted: Boolean = false)

    private var state = State()
    private var media: Media? = null
    private var initiator = false
    private var disposed = false
    private var connectionDeadline = 0L
    private var incomingCandidates = 0
    private var outgoingCandidates = 0

    /** Attach only to the exact current verified chat; never reuse this controller across sessions. */
    @Synchronized fun attach(): Boolean = !disposed && channel.attach(handle, this)
    @Synchronized fun snapshot(): State = state

    /** Explicit caller action, after Android permission is granted in a foreground-safe context. */
    @Synchronized fun start(id: String): Boolean {
        if (!usable() || !canUseMicrophone()) return false
        if (state.handshake.phase == VoiceHandshake.Phase.ENDED) state = State()
        val result = VoiceHandshake.start(state.handshake, id, now())
        if (result.state == state.handshake) return false
        initiator = true
        return apply(result)
    }
    /** Explicit callee action, after Android permission is granted; otherwise do not answer. */
    @Synchronized fun accept(): Boolean {
        if (!usable() || !canUseMicrophone() || state.handshake.phase != VoiceHandshake.Phase.RINGING_IN) return false
        initiator = false
        val result = VoiceHandshake.accept(state.handshake, now())
        if (!apply(result) || state.handshake.phase != VoiceHandshake.Phase.ACCEPTED) return false
        return startMedia()
    }
    @Synchronized fun decline() { if (usable()) apply(VoiceHandshake.decline(state.handshake)) }
    @Synchronized fun hangup() { if (usable()) apply(VoiceHandshake.hangup(state.handshake)) }
    @Synchronized fun tick() {
        if (!usable()) return
        apply(VoiceHandshake.expire(state.handshake, now()))
        if (state.connecting && connectionDeadline != 0L && now() >= connectionDeadline) abort("Connection timed out", notifyPeer = true)
        else if (media != null && !canUseMicrophone()) abort("Microphone is unavailable", notifyPeer = true)
    }
    @Synchronized fun mute(value: Boolean) {
        if (!usable() || !state.connected || !canUseMicrophone()) return
        media?.mute(value)
        state = state.copy(muted = value); emit()
    }
    override fun onSignal(handle: VerifiedVoiceChannel.Handle, signal: VoiceSignalCodec.Signal) {
        synchronized(this) {
        if (this.handle != handle || !usable()) return@synchronized
        if (state.handshake.phase == VoiceHandshake.Phase.ENDED && signal.kind == VoiceSignalCodec.Kind.PROBE) state = State()
        val old = state.handshake
        if (signal.kind in CONTROL) {
            // The lower call ID wins glare; only the winner becomes offerer.
            if (signal.kind == VoiceSignalCodec.Kind.PROBE && old.phase == VoiceHandshake.Phase.PROBING &&
                old.id != null && signal.callId < old.id) initiator = false
            val next = VoiceHandshake.receive(old, signal, now())
            if (!apply(next)) return@synchronized
            if (old.phase == VoiceHandshake.Phase.RINGING_OUT && state.handshake.phase == VoiceHandshake.Phase.ACCEPTED) startMedia()
            return@synchronized
        }
        if (old.phase != VoiceHandshake.Phase.ACCEPTED || old.id != signal.callId || media == null) return@synchronized
        when (signal.kind) {
            VoiceSignalCodec.Kind.OFFER, VoiceSignalCodec.Kind.ANSWER -> {
                if (!canUseMicrophone() || VoiceSdpPolicy.authenticatedFingerprint(signal.text) == null) {
                    abort("Invalid media description", notifyPeer = true); return@synchronized
                }
                val type = if (signal.kind == VoiceSignalCodec.Kind.OFFER) SessionDescription.Type.OFFER else SessionDescription.Type.ANSWER
                if ((initiator && type != SessionDescription.Type.ANSWER) || (!initiator && type != SessionDescription.Type.OFFER)) {
                    abort("Unexpected media description", notifyPeer = true); return@synchronized
                }
                media?.description(type, signal.text)
            }
            VoiceSignalCodec.Kind.ICE -> {
                if (++incomingCandidates > MAX_CANDIDATES) abort("Too many connection candidates", true)
                else media?.candidate(signal.mid, signal.line, signal.text)
            }
            else -> Unit
        }
        }
    }
    override fun onClosed(handle: VerifiedVoiceChannel.Handle) = synchronized(this) {
        if (this.handle == handle) shutdown()
    }
    @Synchronized fun shutdown() {
        if (disposed) return
        disposed = true
        channel.detach(handle, this)
        media?.close(); media = null
        state = state.copy(connecting = false, connected = false, error = "Chat ended")
        emit()
    }
    private fun usable() = !disposed && channel.handle() == handle
    private fun apply(result: VoiceHandshake.Result): Boolean {
        if (result.state == state.handshake && result.send.isEmpty()) return true
        for (message in result.send) if (!channel.send(handle, message)) {
            abort("Could not send call control", notifyPeer = false); return false
        }
        state = state.copy(handshake = result.state)
        if (result.state.phase == VoiceHandshake.Phase.ENDED) {
            media?.close(); media = null; connectionDeadline = 0L
            state = state.copy(connecting = false, connected = false)
        }
        emit()
        return true
    }
    private fun startMedia(): Boolean {
        if (!usable() || !canUseMicrophone() || media != null) { abort("Microphone is unavailable", notifyPeer = true); return false }
        val id = state.handshake.id ?: return false
        incomingCandidates = 0; outgoingCandidates = 0
        state = state.copy(connecting = true, connected = false)
        connectionDeadline = now().let { if (it > Long.MAX_VALUE - CONNECTION_WAIT_MS) Long.MAX_VALUE else it + CONNECTION_WAIT_MS }
        val events = object : MediaEvents {
            override fun description(type: SessionDescription.Type, sdp: String) = synchronized(this@VoiceCallCoordinator) {
                if (!active(id) || VoiceSdpPolicy.authenticatedFingerprint(sdp) == null) { if (active(id)) abort("Invalid local description", true); return@synchronized }
                val kind = when (type) {
                    SessionDescription.Type.OFFER -> VoiceSignalCodec.Kind.OFFER
                    SessionDescription.Type.ANSWER -> VoiceSignalCodec.Kind.ANSWER
                    else -> { abort("Unexpected local description", true); return@synchronized }
                }
                if ((initiator && kind != VoiceSignalCodec.Kind.OFFER) || (!initiator && kind != VoiceSignalCodec.Kind.ANSWER)) {
                    abort("Unexpected local description", true); return@synchronized
                }
                if (!channel.send(handle, VoiceSignalCodec.Signal(kind, id, text = sdp))) abort("Could not send media description", false)
            }
            override fun candidate(mid: String, line: Int, text: String) = synchronized(this@VoiceCallCoordinator) {
                if (!active(id)) return@synchronized
                if (++outgoingCandidates > MAX_CANDIDATES) { abort("Too many connection candidates", true); return@synchronized }
                if (!channel.send(handle, VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.ICE, id, text, mid, line))) abort("Could not send connection data", false)
            }
            override fun connected() = synchronized(this@VoiceCallCoordinator) {
                if (!active(id)) return@synchronized
                if (!canUseMicrophone()) { abort("Microphone is unavailable", true); return@synchronized }
                connectionDeadline = 0L
                state = state.copy(connecting = false, connected = true); emit()
            }
            override fun failed() = synchronized(this@VoiceCallCoordinator) { if (active(id)) abort("Voice connection failed", true) }
        }
        val opened = try { mediaFactory.open(initiator, events) } catch (_: Exception) { null }
        // A factory may synchronously report failure or the session may close while opening.
        // Never retain a newly opened capture device after the call has already ended.
        if (!active(id) || !canUseMicrophone()) {
            opened?.close()
            if (active(id)) abort("Microphone is unavailable", notifyPeer = true)
            return false
        }
        if (opened == null) { abort("Voice connection could not start", notifyPeer = true); return false }
        media = opened
        emit(); return true
    }
    private fun active(id: String) = usable() && state.handshake.phase == VoiceHandshake.Phase.ACCEPTED && state.handshake.id == id
    private fun abort(message: String, notifyPeer: Boolean) {
        val id = state.handshake.id
        if (notifyPeer && id != null && usable()) channel.send(handle, VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.END, id))
        media?.close(); media = null; connectionDeadline = 0L
        state = state.copy(handshake = VoiceHandshake.State(VoiceHandshake.Phase.ENDED, failure = VoiceHandshake.Failure.CANCELLED),
            connecting = false, connected = false, error = message)
        emit()
    }
    private fun emit() { runCatching { onState(state) } }
    private companion object {
        const val CONNECTION_WAIT_MS = 60_000L
        const val MAX_CANDIDATES = 128
        val CONTROL = setOf(VoiceSignalCodec.Kind.PROBE, VoiceSignalCodec.Kind.READY, VoiceSignalCodec.Kind.INVITE,
            VoiceSignalCodec.Kind.ACCEPT, VoiceSignalCodec.Kind.DECLINE, VoiceSignalCodec.Kind.END)
    }
}

/** Adapter receives direct-only ICE configuration after user consent. */
internal class WebRtcVoiceMediaFactory(
    private val context: android.content.Context,
    private val servers: List<org.webrtc.PeerConnection.IceServer>,
) : VoiceCallCoordinator.MediaFactory {
    override fun open(initiator: Boolean, events: VoiceCallCoordinator.MediaEvents): VoiceCallCoordinator.Media? {
        val peer = VoiceMediaPeer.start(context, initiator, servers, verifiedMlsPeer = true, localAccepted = true, remoteAccepted = true,
            callbacks = object : VoiceMediaPeer.Callbacks {
                override fun localDescription(type: SessionDescription.Type, sdp: String) = events.description(type, sdp)
                override fun localCandidate(candidate: IceCandidate) = events.candidate(candidate.sdpMid, candidate.sdpMLineIndex, candidate.sdp)
                override fun connected() = events.connected()
                override fun failed() = events.failed()
            }) ?: return null
        return object : VoiceCallCoordinator.Media {
            override fun description(type: SessionDescription.Type, sdp: String) = peer.remoteDescription(type, sdp)
            override fun candidate(mid: String, line: Int, text: String) = peer.remoteCandidate(mid, line, text)
            override fun mute(value: Boolean) = peer.mute(value)
            override fun close() = peer.close()
        }
    }
}
