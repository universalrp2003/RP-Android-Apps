package com.rpideas.secretmessage.wifitest

import org.webrtc.IceCandidate
import org.webrtc.SessionDescription

/**
 * Candidate call orchestration for one verified MLS session. ICE is STUN-only unless the Phone to
 * Phone diagnostic has an explicit runtime TURN opt-in. Caller must serialize lifecycle/permission
 * updates and call [shutdown] on app background,
 * permission loss, peer/session close and process/service teardown. No audio is stored here.
 */
internal class VoiceCallCoordinator(
    private val channel: VerifiedVoiceChannel,
    private val handle: VerifiedVoiceChannel.Handle,
    private val now: () -> Long,
    private val canUseMicrophone: () -> Boolean,
    private val mediaFactory: MediaFactory,
    private val onState: (State) -> Unit,
    private val audio: AudioReservation = UnrestrictedAudio,
    private val callsEnabled: () -> Boolean = { true },
) : VerifiedVoiceChannel.Listener {
    interface AudioReservation {
        fun acquire(): Boolean
        fun held(): Boolean
        fun release()
    }
    private object UnrestrictedAudio : AudioReservation {
        override fun acquire() = true
        override fun held() = true
        override fun release() = Unit
    }
    interface Media {
        fun description(type: SessionDescription.Type, sdp: String)
        fun candidate(mid: String, line: Int, text: String)
        fun mute(value: Boolean)
        fun close()
        /** Local-only coarse WebRTC evidence; default keeps fake/legacy adapters source-compatible. */
        fun sampleDiagnostics() = Unit
        /** Real WebRTC overrides this: close() only schedules native audio disposal. */
        fun closeWhenReleased(onReleased: () -> Unit) { close(); onReleased() }
    }
    interface MediaEvents {
        fun description(type: SessionDescription.Type, sdp: String)
        fun candidate(mid: String, line: Int, text: String)
        fun connected()
        fun failed()
        fun failed(reason: VoiceMediaFailure) = failed()
        fun networkChanged() = failed()
        fun diagnostics(diagnostics: DirectMediaDiagnostics) = Unit
    }
    fun interface MediaFactory { fun open(initiator: Boolean, events: MediaEvents): Media? }
    /** Counts and sanitized selected endpoints; never SDP, raw candidates, credentials or audio. */
    data class SetupSummary(val descriptionsSent: Int = 0, val descriptionsReceived: Int = 0,
                            val candidatesSent: Int = 0, val candidatesReceived: Int = 0,
                            val reflexiveSent: Int = 0, val reflexiveReceived: Int = 0,
                            val started: Boolean = false, val failureCode: String? = null,
                            val media: DirectMediaDiagnostics = DirectMediaDiagnostics())
    data class State(val handshake: VoiceHandshake.State = VoiceHandshake.State(), val connecting: Boolean = false,
                     val connected: Boolean = false, val error: String? = null, val muted: Boolean = false,
                     val setup: SetupSummary = SetupSummary(), val peerSpeaker: Boolean? = null)

    private var state = State()
    private var media: Media? = null
    private var openingMedia = false
    private var releasingMedia = false
    private var releaseRequested = false
    private var initiator = false
    private var disposed = false
    private var connectionDeadline = 0L
    private var nextProbeAt = 0L
    private var incomingCandidates = 0
    private var outgoingCandidates = 0
    private var localSpeaker = false
    private var nextSpeakerAt = 0L

    /** Attach only to the exact current verified chat; never reuse this controller across sessions. */
    @Synchronized fun attach(): Boolean = !disposed && channel.attach(handle, this)
    @Synchronized fun snapshot(): State = state

    /** Explicit caller action, after Android permission is granted in a foreground-safe context. */
    @Synchronized fun start(id: String): Boolean {
        if (!usable() || !callsEnabled() || openingMedia || releasingMedia || !canUseMicrophone() ||
            state.handshake.phase !in setOf(VoiceHandshake.Phase.IDLE, VoiceHandshake.Phase.ENDED)) return false
        if (!audio.acquire()) return false
        if (state.handshake.phase == VoiceHandshake.Phase.ENDED) state = State()
        val startedAt = now()
        val result = VoiceHandshake.start(state.handshake, id, startedAt)
        if (result.state == state.handshake) { audio.release(); return false }
        initiator = true
        nextProbeAt = nextProbe(startedAt)
        return apply(result)
    }
    /** Explicit callee action, after Android permission is granted; otherwise do not answer. */
    @Synchronized fun accept(): Boolean {
        if (!usable() || !callsEnabled() || openingMedia || releasingMedia || !canUseMicrophone() || state.handshake.phase != VoiceHandshake.Phase.RINGING_IN) return false
        if (!audio.acquire()) return false
        initiator = false
        val result = VoiceHandshake.accept(state.handshake, now())
        if (!apply(result) || state.handshake.phase != VoiceHandshake.Phase.ACCEPTED) { audio.release(); return false }
        return startMedia()
    }
    @Synchronized fun decline() { if (usable()) apply(VoiceHandshake.decline(state.handshake)) }
    @Synchronized fun hangup() { if (usable()) apply(VoiceHandshake.hangup(state.handshake)) }
    @Synchronized fun tick() {
        if (!usable()) return
        val time = now()
        if (!callsEnabled()) { hangup(); return }
        apply(VoiceHandshake.expire(state.handshake, time))
        if (state.connected && time >= nextSpeakerAt) sendSpeaker(time)
        // The peer's chat may open just before its voice UI attaches. Retry only the
        // idempotent probe, bounded by the existing handshake deadline; never accept for them.
        if (state.handshake.phase == VoiceHandshake.Phase.PROBING && time >= nextProbeAt) {
            val id = state.handshake.id ?: return
            if (!channel.send(handle, VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.PROBE, id))) {
                abort("Could not send call control", notifyPeer = false); return
            }
            nextProbeAt = nextProbe(time)
        }
        if (state.connecting && connectionDeadline != 0L && time >= connectionDeadline) abort("Connection timed out", notifyPeer = true)
        else if (media != null && !canUseMicrophone()) abort("Microphone is unavailable", notifyPeer = true)
        if (media != null && (state.connecting || state.connected)) media?.sampleDiagnostics()
    }
    @Synchronized fun mute(value: Boolean) {
        if (!usable() || !state.connected || !canUseMicrophone()) return
        media?.mute(value)
        state = state.copy(muted = value); emit()
    }
    @Synchronized fun setLocalSpeaker(value: Boolean) {
        localSpeaker = value
        if (state.connected) sendSpeaker(now())
    }
    private fun sendSpeaker(time: Long) {
        val id = state.handshake.id ?: return
        channel.send(handle, VoiceSignalCodec.Signal(if (localSpeaker) VoiceSignalCodec.Kind.SPEAKER_ON else VoiceSignalCodec.Kind.SPEAKER_OFF, id))
        nextSpeakerAt = if (time > Long.MAX_VALUE - 5_000L) Long.MAX_VALUE else time + 5_000L
    }
    override fun onSignal(handle: VerifiedVoiceChannel.Handle, signal: VoiceSignalCodec.Signal) {
        synchronized(this) {
        if (this.handle != handle || !usable()) return@synchronized
        if (!callsEnabled()) {
            if (signal.kind == VoiceSignalCodec.Kind.PROBE) channel.send(handle, VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.DECLINE, signal.callId))
            return@synchronized
        }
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
            VoiceSignalCodec.Kind.SPEAKER_ON, VoiceSignalCodec.Kind.SPEAKER_OFF -> {
                if (state.connected) {
                    val speaker = signal.kind == VoiceSignalCodec.Kind.SPEAKER_ON
                    if (state.peerSpeaker != speaker) { state = state.copy(peerSpeaker = speaker); emit() }
                }
            }
            VoiceSignalCodec.Kind.OFFER, VoiceSignalCodec.Kind.ANSWER -> {
                if (!canUseMicrophone() || VoiceSdpPolicy.authenticatedFingerprint(signal.text) == null) {
                    abort("Invalid media description", notifyPeer = true); return@synchronized
                }
                val type = if (signal.kind == VoiceSignalCodec.Kind.OFFER) SessionDescription.Type.OFFER else SessionDescription.Type.ANSWER
                if ((initiator && type != SessionDescription.Type.ANSWER) || (!initiator && type != SessionDescription.Type.OFFER)) {
                    abort("Unexpected media description", notifyPeer = true); return@synchronized
                }
                state = state.copy(setup = state.setup.copy(descriptionsReceived = minOf(2, state.setup.descriptionsReceived + 1)))
                media?.description(type, signal.text)
                emit()
            }
            VoiceSignalCodec.Kind.ICE -> {
                if (++incomingCandidates > MAX_CANDIDATES) abort("Too many connection candidates", true)
                else {
                    state = state.copy(setup = state.setup.copy(candidatesReceived = incomingCandidates,
                        reflexiveReceived = state.setup.reflexiveReceived + if (serverReflexive(signal.text)) 1 else 0))
                    media?.candidate(signal.mid, signal.line, signal.text)
                    emit()
                }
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
        releaseMedia()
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
            releaseMedia(); connectionDeadline = 0L
            localSpeaker = false; nextSpeakerAt = 0L
            state = state.copy(connecting = false, connected = false, peerSpeaker = null)
        }
        emit()
        return true
    }
    private fun startMedia(): Boolean {
        if (!usable() || !audio.held() || !canUseMicrophone() || media != null) { abort("Microphone is unavailable", notifyPeer = true); return false }
        val id = state.handshake.id ?: return false
        incomingCandidates = 0; outgoingCandidates = 0
        state = state.copy(connecting = true, connected = false, setup = state.setup.copy(started = true))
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
                else { state = state.copy(setup = state.setup.copy(descriptionsSent = state.setup.descriptionsSent + 1)); emit() }
            }
            override fun candidate(mid: String, line: Int, text: String) = synchronized(this@VoiceCallCoordinator) {
                if (!active(id)) return@synchronized
                if (++outgoingCandidates > MAX_CANDIDATES) { abort("Too many connection candidates", true); return@synchronized }
                if (!channel.send(handle, VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.ICE, id, text, mid, line))) abort("Could not send connection data", false)
                else {
                    state = state.copy(setup = state.setup.copy(candidatesSent = outgoingCandidates,
                        reflexiveSent = state.setup.reflexiveSent + if (serverReflexive(text)) 1 else 0))
                    emit()
                }
            }
            override fun connected() = synchronized(this@VoiceCallCoordinator) {
                if (!active(id)) return@synchronized
                if (!canUseMicrophone()) { abort("Microphone is unavailable", true); return@synchronized }
                connectionDeadline = 0L
                state = state.copy(connecting = false, connected = true); emit()
            }
            override fun failed() = failed(VoiceMediaFailure.INTERNAL)
            override fun failed(reason: VoiceMediaFailure) = synchronized(this@VoiceCallCoordinator) {
                if (active(id)) {
                    state = state.copy(setup = state.setup.copy(failureCode = reason.code))
                    abort("Voice connection failed", true)
                }
            }
            override fun networkChanged() = synchronized(this@VoiceCallCoordinator) {
                if (active(id)) abort("Network changed. Start a new voice call.", true)
            }
            override fun diagnostics(diagnostics: DirectMediaDiagnostics) = synchronized(this@VoiceCallCoordinator) {
                if (active(id) && state.setup.media != diagnostics) {
                    state = state.copy(setup = state.setup.copy(media = diagnostics))
                    emit()
                }
            }
        }
        openingMedia = true
        val opened = try { mediaFactory.open(initiator, events) } catch (_: Exception) { null }
        openingMedia = false
        // A synchronous failure may request release before the factory returns its device.
        if (!active(id) || !canUseMicrophone()) {
            if (opened != null) closeMediaThenRelease(opened)
            else if (releaseRequested) { releaseRequested = false; audio.release() }
            if (active(id)) abort("Microphone is unavailable", notifyPeer = true)
            return false
        }
        if (opened == null) { abort("Voice connection could not start", notifyPeer = true); return false }
        releaseRequested = false
        media = opened
        emit(); return true
    }
    private fun releaseMedia() {
        val old = media
        media = null
        when {
            old != null -> closeMediaThenRelease(old)
            openingMedia -> releaseRequested = true
            !releasingMedia -> audio.release()
        }
    }
    private fun closeMediaThenRelease(old: Media) {
        releaseRequested = false
        releasingMedia = true
        // A failure to prove disposal deliberately keeps the reservation held.
        runCatching { old.closeWhenReleased {
            synchronized(this) { releasingMedia = false; audio.release() }
        } }
    }
    private fun active(id: String) = usable() && state.handshake.phase == VoiceHandshake.Phase.ACCEPTED && state.handshake.id == id
    private fun abort(message: String, notifyPeer: Boolean) {
        val id = state.handshake.id
        if (notifyPeer && id != null && usable()) channel.send(handle, VoiceSignalCodec.Signal(VoiceSignalCodec.Kind.END, id))
        releaseMedia(); connectionDeadline = 0L
        val code = state.setup.failureCode ?: when (message) {
            "Connection timed out" -> "C01"
            "Network changed. Start a new voice call." -> "C02"
            "Microphone is unavailable" -> "C03"
            "Invalid media description", "Invalid local description", "Unexpected media description", "Unexpected local description" -> "C04"
            "Could not send call control", "Could not send media description", "Could not send connection data" -> "C05"
            "Too many connection candidates" -> "C06"
            "Voice connection could not start" -> "C07"
            else -> "C00"
        }
        state = state.copy(handshake = VoiceHandshake.State(VoiceHandshake.Phase.ENDED, failure = VoiceHandshake.Failure.CANCELLED),
            connecting = false, connected = false, error = message, setup = state.setup.copy(failureCode = code))
        emit()
    }
    private fun serverReflexive(candidate: String): Boolean {
        val parts = candidate.split(' ')
        return parts.zipWithNext().any { (a, b) -> a == "typ" && b == "srflx" }
    }
    private fun emit() { runCatching { onState(state) } }
    private fun nextProbe(time: Long) = if (time > Long.MAX_VALUE - PROBE_RETRY_MS) Long.MAX_VALUE else time + PROBE_RETRY_MS
    private companion object {
        const val PROBE_RETRY_MS = 2_000L
        const val CONNECTION_WAIT_MS = 60_000L
        const val MAX_CANDIDATES = 128
        val CONTROL = setOf(VoiceSignalCodec.Kind.PROBE, VoiceSignalCodec.Kind.READY, VoiceSignalCodec.Kind.INVITE,
            VoiceSignalCodec.Kind.ACCEPT, VoiceSignalCodec.Kind.DECLINE, VoiceSignalCodec.Kind.END)
    }
}

/** Adapter snapshots the approved ICE configuration when each new call opens. */
internal class WebRtcVoiceMediaFactory(
    private val context: android.content.Context,
    private val servers: () -> List<org.webrtc.PeerConnection.IceServer>,
) : VoiceCallCoordinator.MediaFactory {
    constructor(context: android.content.Context, servers: List<org.webrtc.PeerConnection.IceServer>) : this(context, { servers })

    override fun open(initiator: Boolean, events: VoiceCallCoordinator.MediaEvents): VoiceCallCoordinator.Media? {
        val peer = VoiceMediaPeer.start(context, initiator, servers(), verifiedMlsPeer = true, localAccepted = true, remoteAccepted = true,
            callbacks = object : VoiceMediaPeer.Callbacks {
                override fun localDescription(type: SessionDescription.Type, sdp: String) = events.description(type, sdp)
                override fun localCandidate(candidate: IceCandidate) = events.candidate(candidate.sdpMid, candidate.sdpMLineIndex, candidate.sdp)
                override fun connected() = events.connected()
                override fun failed() = events.failed()
                override fun failed(reason: VoiceMediaFailure) = events.failed(reason)
                override fun networkChanged() = events.networkChanged()
                override fun diagnostics(diagnostics: DirectMediaDiagnostics) = events.diagnostics(diagnostics)
            }) ?: return null
        return object : VoiceCallCoordinator.Media {
            override fun description(type: SessionDescription.Type, sdp: String) = peer.remoteDescription(type, sdp)
            override fun candidate(mid: String, line: Int, text: String) = peer.remoteCandidate(mid, line, text)
            override fun mute(value: Boolean) = peer.mute(value)
            override fun close() = peer.close()
            override fun sampleDiagnostics() = peer.sampleDiagnostics()
            override fun closeWhenReleased(onReleased: () -> Unit) = peer.closeWhenReleased(onReleased)
        }
    }
}
