package com.rpideas.secretmessage.wifitest

/**
 * Narrow preflight for an audio-only WebRTC description carried by an authenticated MLS peer.
 * The WebRTC implementation must also verify the DTLS certificate against this fingerprint;
 * this parser alone is neither transport authentication nor proof that a call is encrypted.
 */
internal object VoiceSdpPolicy {
    private val fingerprint = Regex("^a=fingerprint:sha-256 ([0-9A-Fa-f]{2}(?::[0-9A-Fa-f]{2}){31})$")
    private val allowedProtocol = setOf("UDP/TLS/RTP/SAVPF", "TCP/TLS/RTP/SAVPF")
    private const val MAX_BYTES = 24 * 1024

    /** Returns a canonical fingerprint, or null: malformed, ambiguous or non-audio fails closed. */
    fun authenticatedFingerprint(sdp: String): String? {
        if (sdp.length > MAX_BYTES || sdp.isEmpty() || sdp.any { it.code !in 0x20..0x7e && it != '\r' && it != '\n' }) return null
        if (sdp.replace("\r\n", "").contains('\r')) return null
        val lines = sdp.split('\n').map { it.removeSuffix("\r") }.filter { it.isNotEmpty() }
        if (lines.firstOrNull() != "v=0") return null
        val sections = lines.filter { it.startsWith("m=") }
        if (sections.size != 1) return null
        val media = sections.single().split(' ').filter { it.isNotEmpty() }
        if (media.size < 4 || media[0] != "m=audio" || media[2] !in allowedProtocol) return null
        val port = media[1].toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        if (lines.none { it == "a=rtcp-mux" } || lines.any { it.startsWith("a=crypto:") }) return null
        val setups = lines.filter { it.startsWith("a=setup:") }.distinct()
        if (setups.size != 1 || setups.single() !in setOf("a=setup:actpass", "a=setup:active", "a=setup:passive")) return null
        val fingerprints = lines.filter { it.startsWith("a=fingerprint:") }.map { fingerprint.matchEntire(it)?.groupValues?.get(1)?.uppercase() ?: return null }
        return fingerprints.takeIf { it.isNotEmpty() && it.distinct().size == 1 }?.first()
    }
}
