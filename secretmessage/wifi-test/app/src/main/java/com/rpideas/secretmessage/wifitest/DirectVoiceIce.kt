package com.rpideas.secretmessage.wifitest

import org.webrtc.PeerConnection

/** STUN discovers direct paths; an explicitly enabled diagnostic TURN configuration can relay media. */
internal object DirectVoiceIce {
    // WebRTC can gather and check candidates from both providers during the same connection
    // attempt. This is not a second call, a guaranteed sequential retry, or a NAT traversal fix.
    fun servers(turn: DirectTurnConfiguration? = null): List<PeerConnection.IceServer> = buildList {
        add(PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer())
        add(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
        turn?.urls?.forEach { url ->
            add(PeerConnection.IceServer.builder(url)
                .setUsername(turn.username)
                .setPassword(turn.password)
                .createIceServer())
        }
    }

    fun hasTurn(servers: List<PeerConnection.IceServer>): Boolean = servers.any { server ->
        server.urls.any { it.startsWith("turn:", ignoreCase = true) || it.startsWith("turns:", ignoreCase = true) }
    }
}
