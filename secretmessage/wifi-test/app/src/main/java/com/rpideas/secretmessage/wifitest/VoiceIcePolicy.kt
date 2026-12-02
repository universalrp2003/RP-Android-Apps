package com.rpideas.secretmessage.wifitest

import org.webrtc.PeerConnection

/**
 * Accept only owner's chosen Cloudflare ICE endpoints and short-lived broker-issued credentials.
 * This policy does not fetch or mint credentials. The broker must authenticate, limit abuse and
 * send the remaining TTL over TLS; elapsed time is used after receipt, never stored/logged.
 */
internal object VoiceIcePolicy {
    private val allowedTurn = setOf(
        "turn:turn.cloudflare.com:3478?transport=udp", "turn:turn.cloudflare.com:443?transport=udp",
        "turn:turn.cloudflare.com:3478?transport=tcp", "turn:turn.cloudflare.com:80?transport=tcp",
        "turns:turn.cloudflare.com:5349?transport=tcp", "turns:turn.cloudflare.com:443?transport=tcp",
    )
    private const val REQUIRED_UDP = "turn:turn.cloudflare.com:3478?transport=udp"
    private const val REQUIRED_TLS = "turns:turn.cloudflare.com:443?transport=tcp"
    private const val MIN_TTL_SECONDS = 60L
    private const val MAX_TTL_SECONDS = 48 * 60 * 60L

    /** Deliberately not a data class: accidental logs must not expose TURN credentials. */
    class TemporaryTurn(val urls: List<String>, val username: String, val password: String, val expiresElapsedMs: Long) {
        override fun toString() = "TemporaryTurn(<redacted>)"
    }

    fun accept(urls: List<String>, username: String, password: String, ttlSeconds: Long, receivedElapsedMs: Long): TemporaryTurn? {
        fun safeSecret(text: String) = text.length in 1..256 && text.all { it.code in 33..126 }
        if (urls.isEmpty() || urls.size > allowedTurn.size || urls.distinct().size != urls.size ||
            urls.any { it !in allowedTurn } || REQUIRED_UDP !in urls || REQUIRED_TLS !in urls ||
            !safeSecret(username) || !safeSecret(password) || ttlSeconds !in MIN_TTL_SECONDS..MAX_TTL_SECONDS ||
            receivedElapsedMs < 0 || receivedElapsedMs > Long.MAX_VALUE - ttlSeconds * 1000L) return null
        return TemporaryTurn(java.util.Collections.unmodifiableList(urls.toList()), username, password, receivedElapsedMs + ttlSeconds * 1000L)
    }

    /** Require at least a minute left; callers must refresh before expiry on a long call. */
    fun servers(config: TemporaryTurn, elapsedMs: Long): List<PeerConnection.IceServer>? {
        if (elapsedMs < 0 || config.expiresElapsedMs < elapsedMs || config.expiresElapsedMs - elapsedMs !in 60_000L..(MAX_TTL_SECONDS * 1000L) ||
            accept(config.urls, config.username, config.password, MIN_TTL_SECONDS, 0) == null) return null
        // The WebRTC IceServer.toString() includes both secrets: never log this returned list.
        return listOf(
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
            PeerConnection.IceServer.builder(config.urls).setUsername(config.username).setPassword(config.password).createIceServer(),
        )
    }
}
