package com.rpideas.secretmessage.wifitest

/**
 * Foreground-only candidate video-call controller, bound to one verified chat.
 * The media adapter must verify DTLS against the authenticated SDP and must not capture
 * audio/video before CONNECTED, consent and current Android permissions. No media, IDs, SDP,
 * candidates or addresses are logged. The owner must invoke foregroundLost on pause, close on
 * session teardown, and serialize UI/lifecycle actions against the exact verified handle.
 */
internal class VideoCallCoordinator(
    private val channel: VerifiedVideoChannel,
    private val handle: VerifiedVideoChannel.Handle,
    private val now: () -> Long,
    private val allowed: () -> Boolean,
    private val mediaFactory: MediaFactory,
    private val audio: VoiceCallCoordinator.AudioReservation,
    private val onState: (State) -> Unit,
    private val hasCamera: () -> Boolean = { true },
    private val cameraPermitted: () -> Boolean = { true },
) : VerifiedVideoChannel.Listener {
    enum class DescriptionType { OFFER, ANSWER }
    interface Media {
        fun description(type: DescriptionType, sdp: String)
        fun candidate(mid: String, line: Int, text: String)
        /** Start audio only after verified transport and current consent/permission. */
        fun startAudio(): Boolean
        /** Start a camera only after verified transport and current consent/permission. */
        fun startFrontCamera(): Boolean
        fun switchCamera(): Boolean
        fun stopCamera(): Boolean
        fun mute(value: Boolean)
        /** Disable outgoing capture promptly; callback only after camera, mic and devices are closed. */
        fun closeWhenReleased(onReleased: () -> Unit)
    }
    interface MediaEvents {
        fun description(type: DescriptionType, sdp: String)
        fun candidate(mid: String, line: Int, text: String)
        fun connected()
        fun failed()
    }
    fun interface MediaFactory { fun open(initiator: Boolean, events: MediaEvents): Media? }
    enum class RemoteCamera { ON, OFF, UNAVAILABLE }
    data class State(val invitation: VideoInvitation.State = VideoInvitation.State(),
                     val connecting: Boolean = false, val connected: Boolean = false,
                     val cameraOn: Boolean = false, val muted: Boolean = false, val error: String? = null,
                     val remoteCamera: RemoteCamera? = null)

    private var state = State()
    private var media: Media? = null
    private var opening = false
    private var releasing = false
    private var releaseRequested = false
    private var disposed = false
    private var initiator = false
    private var deadline = 0L
    private var nextProbe = 0L
    private var incomingCandidates = 0
    private var outgoingCandidates = 0
    private var localDescriptionSent = false
    private var remoteDescriptionReceived = false

    @Synchronized fun attach(): Boolean = !disposed && channel.attach(handle, this)
    @Synchronized fun snapshot(): State = state
    private fun current() = !disposed && channel.handle() == handle
    private fun active(id: String) = current() && state.invitation.phase == VideoInvitation.Phase.ACCEPTED && state.invitation.id == id

    /** Explicit start button. No camera or microphone is opened by this operation. */
    @Synchronized fun start(id: String): Boolean {
        if (!current() || !allowed() || opening || releasing ||
            state.invitation.phase !in setOf(VideoInvitation.Phase.IDLE, VideoInvitation.Phase.ENDED)) return false
        if (!audio.acquire()) return false
        if (state.invitation.phase == VideoInvitation.Phase.ENDED) state = State()
        val time = now()
        val result = VideoInvitation.start(state.invitation, id, time)
        if (result.state == state.invitation) { audio.release(); return false }
        initiator = true
        nextProbe = future(time, PROBE_RETRY_MS)
        return apply(result)
    }
    /** Explicit acceptance of a VIDEO invitation, not an audio-only call. */
    @Synchronized fun accept(): Boolean {
        if (!current() || !allowed() || opening || releasing || state.invitation.phase != VideoInvitation.Phase.RINGING_IN) return false
        if (!audio.acquire()) return false
        initiator = false
        if (!apply(VideoInvitation.accept(state.invitation, now())) || state.invitation.phase != VideoInvitation.Phase.ACCEPTED) {
            audio.release(); return false
        }
        return startMedia()
    }
    @Synchronized fun decline() { if (current()) apply(VideoInvitation.decline(state.invitation)) }
    @Synchronized fun hangup() {
        if (!current()) return
        // Disable outgoing capture before potentially blocking on signaling.
        releaseMedia()
        apply(VideoInvitation.hangup(state.invitation))
    }
    /** End the entire foreground-only video call when the activity pauses. */
    @Synchronized fun foregroundLost() { if (current()) hangup() else releaseMedia() }
    @Synchronized fun tick() {
        if (!current()) return
        if (!allowed()) { foregroundLost(); return }
        val time = now()
        apply(VideoInvitation.expire(state.invitation, time))
        if (state.invitation.phase == VideoInvitation.Phase.PROBING && time >= nextProbe) {
            val id = state.invitation.id ?: return
            if (!channel.send(handle, VideoInvitationCodec.Signal(VideoInvitationCodec.Kind.PROBE, id))) { abort("signaling"); return }
            nextProbe = future(time, PROBE_RETRY_MS)
        }
        if (state.connecting && deadline != 0L && time >= deadline) abort("timeout")
    }
    @Synchronized fun switchCamera(): Boolean = current() && allowed() && state.connected && state.cameraOn && media?.switchCamera() == true
    @Synchronized fun turnCameraOff() {
        if (!current() || !state.connected || !state.cameraOn) return
        if (media?.stopCamera() != true) { abort("camera"); return }
        state = state.copy(cameraOn = false); announceCamera(); emit()
    }
    /** Restarting capture is another explicit user action and rechecks every permission. */
    @Synchronized fun turnCameraOn(): Boolean {
        if (!current() || !allowed() || !state.connected || state.cameraOn || !cameraPermitted()) return false
        if (media?.startFrontCamera() != true) return false
        state = state.copy(cameraOn = true); announceCamera(); emit(); return true
    }
    @Synchronized fun mute(value: Boolean) {
        if (!current() || !allowed() || !state.connected) return
        media?.mute(value); state = state.copy(muted = value); emit()
    }

    override fun onSignal(handle: VerifiedVideoChannel.Handle, signal: VideoInvitationCodec.Signal) = synchronized(this) {
        if (this.handle != handle || !current()) return@synchronized
        if (!allowed()) { foregroundLost(); return@synchronized }
        if (state.invitation.phase == VideoInvitation.Phase.ENDED && signal.kind == VideoInvitationCodec.Kind.PROBE) state = State()
        val old = state.invitation
        if (signal.kind in CONTROL) {
            if (signal.kind == VideoInvitationCodec.Kind.PROBE && old.phase == VideoInvitation.Phase.PROBING &&
                old.id != null && signal.callId < old.id) initiator = false
            if (!apply(VideoInvitation.receive(old, signal, now()))) return@synchronized
            if (old.phase == VideoInvitation.Phase.RINGING_OUT && state.invitation.phase == VideoInvitation.Phase.ACCEPTED) startMedia()
            return@synchronized
        }
        if (old.phase != VideoInvitation.Phase.ACCEPTED || old.id != signal.callId) return@synchronized
        val remoteCamera = when (signal.kind) {
            VideoInvitationCodec.Kind.CAMERA_ON -> RemoteCamera.ON
            VideoInvitationCodec.Kind.CAMERA_OFF -> RemoteCamera.OFF
            VideoInvitationCodec.Kind.CAMERA_UNAVAILABLE -> RemoteCamera.UNAVAILABLE
            else -> null
        }
        if (remoteCamera != null) { state = state.copy(remoteCamera = remoteCamera); emit(); return@synchronized }
        if (media == null) return@synchronized
        when (signal.kind) {
            VideoInvitationCodec.Kind.OFFER, VideoInvitationCodec.Kind.ANSWER -> {
                val type = if (signal.kind == VideoInvitationCodec.Kind.OFFER) DescriptionType.OFFER else DescriptionType.ANSWER
                if (remoteDescriptionReceived || (initiator && type != DescriptionType.ANSWER) || (!initiator && type != DescriptionType.OFFER) ||
                    VideoSdpPolicy.authenticatedFingerprint(signal.text) == null) { abort("description"); return@synchronized }
                remoteDescriptionReceived = true
                media?.description(type, signal.text)
            }
            VideoInvitationCodec.Kind.ICE -> {
                if (++incomingCandidates > MAX_CANDIDATES) abort("candidates") else media?.candidate(signal.mid, signal.line, signal.text)
            }
            else -> Unit
        }
    }
    override fun onClosed(handle: VerifiedVideoChannel.Handle) = synchronized(this) { if (this.handle == handle) shutdown() }
    @Synchronized fun shutdown() {
        if (disposed) return
        disposed = true; channel.detach(handle, this); releaseMedia()
        state = state.copy(connecting = false, connected = false, cameraOn = false, error = "closed"); emit()
    }
    private fun apply(result: VideoInvitation.Result): Boolean {
        if (result.state == state.invitation && result.send.isEmpty()) return true
        for (signal in result.send) if (!channel.send(handle, signal)) { abort("signaling", notifyPeer = false); return false }
        state = state.copy(invitation = result.state)
        if (result.state.phase == VideoInvitation.Phase.ENDED) {
            deadline = 0; releaseMedia(); state = state.copy(connecting = false, connected = false, cameraOn = false)
        }
        emit(); return true
    }
    private fun startMedia(): Boolean {
        if (!current() || !audio.held() || !allowed() || media != null) { abort("permission"); return false }
        val id = state.invitation.id ?: return false
        incomingCandidates = 0; outgoingCandidates = 0; localDescriptionSent = false; remoteDescriptionReceived = false
        state = state.copy(connecting = true); deadline = future(now(), CONNECT_MS)
        val events = object : MediaEvents {
            override fun description(type: DescriptionType, sdp: String) = synchronized(this@VideoCallCoordinator) {
                if (!active(id)) return@synchronized
                if (!allowed() || localDescriptionSent || VideoSdpPolicy.authenticatedFingerprint(sdp) == null ||
                    (initiator && type != DescriptionType.OFFER) || (!initiator && type != DescriptionType.ANSWER)) {
                    abort("description"); return@synchronized
                }
                val kind = if (type == DescriptionType.OFFER) VideoInvitationCodec.Kind.OFFER else VideoInvitationCodec.Kind.ANSWER
                if (!channel.send(handle, VideoInvitationCodec.Signal(kind, id, text = sdp))) abort("signaling", notifyPeer = false)
                else localDescriptionSent = true
            }
            override fun candidate(mid: String, line: Int, text: String) = synchronized(this@VideoCallCoordinator) {
                if (!active(id)) return@synchronized
                if (!allowed()) { foregroundLost(); return@synchronized }
                if (++outgoingCandidates > MAX_CANDIDATES) { abort("candidates"); return@synchronized }
                if (!channel.send(handle, VideoInvitationCodec.Signal(VideoInvitationCodec.Kind.ICE, id, text, mid, line))) abort("signaling", notifyPeer = false)
            }
            override fun connected() = synchronized(this@VideoCallCoordinator) {
                if (!active(id) || state.connected) return@synchronized
                if (!allowed()) { foregroundLost(); return@synchronized }
                if (!localDescriptionSent || !remoteDescriptionReceived) { abort("description"); return@synchronized }
                val opened = media ?: run { abort("media"); return@synchronized }
                if (!opened.startAudio()) { abort("media"); return@synchronized }
                val tryCamera = hasCamera() && cameraPermitted()
                val cameraOn = tryCamera && opened.startFrontCamera()
                // A failed camera start may hold resources; keep the call only when shutdown is confirmed.
                if (tryCamera && !cameraOn && !opened.stopCamera()) { abort("camera"); return@synchronized }
                deadline = 0; state = state.copy(connecting = false, connected = true, cameraOn = cameraOn)
                announceCamera(); emit()
            }
            override fun failed() = synchronized(this@VideoCallCoordinator) { if (active(id)) abort("media") }
        }
        opening = true
        val opened = try { mediaFactory.open(initiator, events) } catch (_: Exception) { null }
        opening = false
        if (!active(id) || !allowed()) {
            if (opened != null) closeMediaThenRelease(opened) else if (releaseRequested) { releaseRequested = false; audio.release() }
            if (active(id)) abort("permission")
            return false
        }
        if (opened == null) { abort("media"); return false }
        releaseRequested = false; media = opened; emit(); return true
    }
    private fun releaseMedia() {
        val old = media; media = null
        when {
            old != null -> closeMediaThenRelease(old)
            opening -> releaseRequested = true
            !releasing -> audio.release()
        }
    }
    private fun closeMediaThenRelease(old: Media) {
        releaseRequested = false; releasing = true
        // The adapter must disable capture promptly and confirm full release before this lease ends.
        runCatching { old.closeWhenReleased { synchronized(this) { releasing = false; audio.release() } } }
    }
    private fun abort(reason: String, notifyPeer: Boolean = true) {
        val id = state.invitation.id
        deadline = 0; releaseMedia()
        if (notifyPeer && id != null && current()) channel.send(handle, VideoInvitationCodec.Signal(VideoInvitationCodec.Kind.END, id))
        state = state.copy(invitation = VideoInvitation.State(VideoInvitation.Phase.ENDED, failure = VideoInvitation.Failure.CANCELLED),
            connecting = false, connected = false, cameraOn = false, error = reason); emit()
    }
    private fun announceCamera() {
        val id = state.invitation.id ?: return
        val kind = if (state.cameraOn) VideoInvitationCodec.Kind.CAMERA_ON
            else if (!hasCamera()) VideoInvitationCodec.Kind.CAMERA_UNAVAILABLE else VideoInvitationCodec.Kind.CAMERA_OFF
        // Optional display hint; older peers ignore it. Never treat it as consent or media proof.
        channel.send(handle, VideoInvitationCodec.Signal(kind, id))
    }
    private fun emit() { runCatching { onState(state) } }
    private fun future(time: Long, duration: Long) = if (time > Long.MAX_VALUE - duration) Long.MAX_VALUE else time + duration
    private companion object {
        const val PROBE_RETRY_MS = 2_000L
        const val CONNECT_MS = 60_000L
        const val MAX_CANDIDATES = 128
        val CONTROL = setOf(VideoInvitationCodec.Kind.PROBE, VideoInvitationCodec.Kind.READY, VideoInvitationCodec.Kind.INVITE,
            VideoInvitationCodec.Kind.ACCEPT, VideoInvitationCodec.Kind.DECLINE, VideoInvitationCodec.Kind.END)
    }
}
