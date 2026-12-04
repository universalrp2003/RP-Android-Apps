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
}
