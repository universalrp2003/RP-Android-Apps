package com.rpideas.secretmessage.wifitest

/**
 * Local, in-memory safety gate for future one-to-one voice. This is NOT a signaling protocol or
 * an audio implementation. All events must ultimately come from authenticated, call-ID-bound
 * signaling and a correctly verified media transport; this class cannot establish either trust.
 * The caller must serialize events and close microphone/transport whenever canCapture is false.
 */
internal object VoiceCallLifecycle {
    enum class Phase { IDLE, INCOMING, OUTGOING, CONNECTING, ACTIVE, ENDED }
    enum class EndReason { DECLINED, HUNG_UP, PERMISSION_DENIED, DISCONNECTED, ERROR }
    data class State(
        val phase: Phase = Phase.IDLE,
        val callId: String? = null,
        val localConsent: Boolean = false,
        val remoteConsent: Boolean = false,
        val microphoneAllowed: Boolean = false,
        val mediaIdentityVerified: Boolean = false,
        val endReason: EndReason? = null,
    ) {
        // The transport adapter must check this again before capture, not only when first connecting.
        val canCapture get() = phase == Phase.ACTIVE && localConsent && remoteConsent &&
            microphoneAllowed && mediaIdentityVerified
    }

    sealed interface Event {
        data class Incoming(val id: String) : Event
        data class StartOutgoing(val id: String) : Event
        data class Accept(val id: String) : Event
        data class RemoteAccept(val id: String) : Event
        data class Permission(val id: String, val allowed: Boolean) : Event
        data class VerifiedMedia(val id: String) : Event
        data class Connected(val id: String) : Event
        data class End(val id: String, val reason: EndReason) : Event
        data object Reset : Event
    }

    fun reduce(state: State, event: Event): State {
        if (event == Event.Reset) return if (state.phase == Phase.ENDED) State() else state
        if (state.phase == Phase.IDLE) return when (event) {
            is Event.Incoming -> if (validId(event.id)) State(Phase.INCOMING, event.id, remoteConsent = true) else state
            is Event.StartOutgoing -> if (validId(event.id)) State(Phase.OUTGOING, event.id, localConsent = true) else state
            else -> state
        }
        if (state.phase == Phase.ENDED) return state
        val id = when (event) {
            is Event.Incoming -> event.id
            is Event.StartOutgoing -> event.id
            is Event.Accept -> event.id
            is Event.RemoteAccept -> event.id
            is Event.Permission -> event.id
            is Event.VerifiedMedia -> event.id
            is Event.Connected -> event.id
            is Event.End -> event.id
            Event.Reset -> return state
        }
        if (id != state.callId) return state
        return when (event) {
            is Event.Accept -> if (state.phase == Phase.INCOMING) state.copy(phase = Phase.CONNECTING, localConsent = true) else state
            is Event.RemoteAccept -> if (state.phase == Phase.OUTGOING) state.copy(phase = Phase.CONNECTING, remoteConsent = true) else state
            is Event.Permission -> when {
                !event.allowed -> ended(state, EndReason.PERMISSION_DENIED)
                state.phase == Phase.CONNECTING && state.localConsent && state.remoteConsent -> state.copy(microphoneAllowed = true)
                else -> state
            }
            is Event.VerifiedMedia -> if (state.phase == Phase.CONNECTING && state.localConsent && state.remoteConsent)
                state.copy(mediaIdentityVerified = true) else state
            is Event.Connected -> if (state.phase == Phase.CONNECTING && state.localConsent && state.remoteConsent &&
                state.microphoneAllowed && state.mediaIdentityVerified) state.copy(phase = Phase.ACTIVE) else state
            is Event.End -> ended(state, event.reason)
            else -> state // Other invites are busy; stale/duplicate events never change this call.
        }
    }

    private fun validId(id: String) = id.length in 16..64 && id.all { it in '0'..'9' || it in 'a'..'f' }
    private fun ended(state: State, reason: EndReason) = state.copy(phase = Phase.ENDED,
        localConsent = false, remoteConsent = false, microphoneAllowed = false, mediaIdentityVerified = false, endReason = reason)
}
