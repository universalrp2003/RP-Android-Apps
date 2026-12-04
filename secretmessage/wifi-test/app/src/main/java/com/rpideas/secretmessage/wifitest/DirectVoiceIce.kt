package com.rpideas.secretmessage.wifitest

import org.webrtc.PeerConnection

/** Both providers see connection metadata. STUN discovers direct paths; it does not relay media. */
internal object DirectVoiceIce {
    // WebRTC can gather and check candidates from either provider during the same connection
    // attempt. This is not a second call, a guaranteed sequential retry, or a NAT traversal fix.
    fun servers(): List<PeerConnection.IceServer> = listOf(
        PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
    )
}
