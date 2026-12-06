package com.rpideas.secretmessage.wifitest

/** Incoming signaling can ring in the background; capture still requires a resumed screen. */
internal object VideoForegroundPolicy {
    fun canSignal(resumed: Boolean, prompt: Boolean, phase: VideoInvitation.Phase,
                  permissions: Boolean, callsEnabled: Boolean, closed: Boolean): Boolean {
        if (closed || !callsEnabled) return false
        if (resumed) return phase != VideoInvitation.Phase.ACCEPTED || permissions
        // An idle/awaiting/ringing listener may receive control frames without capture. Outgoing
        // or accepted media never continues just because the app is in the background.
        return phase in setOf(VideoInvitation.Phase.IDLE, VideoInvitation.Phase.ENDED,
            VideoInvitation.Phase.AWAITING_INVITE, VideoInvitation.Phase.RINGING_IN)
    }
    fun canCapture(resumed: Boolean, permissions: Boolean, callsEnabled: Boolean, closed: Boolean, current: Boolean) =
        resumed && permissions && callsEnabled && !closed && current
}
