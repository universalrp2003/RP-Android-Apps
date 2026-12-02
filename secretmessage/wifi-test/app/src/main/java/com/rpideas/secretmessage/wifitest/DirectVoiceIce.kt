package com.rpideas.secretmessage.wifitest

import org.webrtc.PeerConnection

/** Free STUN helps discover direct paths; it is not a media relay and sees client IP metadata. */
internal object DirectVoiceIce {
    fun servers(): List<PeerConnection.IceServer> = listOf(
        PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
    )
}
