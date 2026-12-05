package com.rpideas.secretmessage.wifitest

/** The permission prompt may pause an unanswered call; an accepted call never survives a pause. */
internal object VideoForegroundPolicy {
    fun canSignal(resumed: Boolean, prompt: Boolean, phase: VideoInvitation.Phase,
                  permissions: Boolean, callsEnabled: Boolean, closed: Boolean): Boolean {
        if (closed || !callsEnabled) return false
        if (resumed) return phase != VideoInvitation.Phase.ACCEPTED || permissions
        return prompt && phase in setOf(VideoInvitation.Phase.IDLE, VideoInvitation.Phase.ENDED, VideoInvitation.Phase.RINGING_IN)
    }
    fun canCapture(resumed: Boolean, permissions: Boolean, callsEnabled: Boolean, closed: Boolean, current: Boolean) =
        resumed && permissions && callsEnabled && !closed && current

    /**
     * Whether this device can take part in a video call at all.
     *
     * The microphone is what makes a call a call. A camera only decides whether this side publishes
     * a picture — a television has none and must still be able to answer, see the other person and
     * speak. The old rule required both, which is why a TV could not join and the phone on the other
     * end simply saw the call end.
     */
    fun canJoin(hasMicrophonePermission: Boolean, callsEnabled: Boolean, closed: Boolean) =
        hasMicrophonePermission && callsEnabled && !closed
}
