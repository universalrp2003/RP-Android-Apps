package com.rpideas.secretmessage.wifitest

/**
 * Strict preflight for a future authenticated video call. Not connected to a call or camera yet.
 * The transport must independently verify DTLS certificates against the authenticated SDP; this
 * parser cannot establish peer identity or consent. Do not loosen the existing audio-only policy.
 */
internal object VideoSdpPolicy {
    private val fingerprint = Regex("^a=fingerprint:sha-256 ([0-9A-Fa-f]{2}(?::[0-9A-Fa-f]{2}){31})$")
    private val protocols = setOf("UDP/TLS/RTP/SAVPF", "TCP/TLS/RTP/SAVPF")
    private val setup = setOf("a=setup:actpass", "a=setup:active", "a=setup:passive")
    private const val MAX_BYTES = 24 * 1024

    fun authenticatedFingerprint(sdp: String): String? {
        if (sdp.isEmpty() || sdp.length > MAX_BYTES || sdp.any { it.code !in 0x20..0x7e && it != '\r' && it != '\n' }) return null
        if (sdp.replace("\r\n", "").contains('\r')) return null
        val lines = sdp.split('\n').map { it.removeSuffix("\r") }.filter { it.isNotEmpty() }
        if (lines.firstOrNull() != "v=0" || lines.any { it.startsWith("a=crypto:") }) return null
        val mediaStarts = lines.indices.filter { lines[it].startsWith("m=") }
        if (mediaStarts.size != 2) return null
        val session = lines.subList(0, mediaStarts.first())
        val media = mediaStarts.mapIndexed { index, from ->
            lines.subList(from, mediaStarts.getOrElse(index + 1) { lines.size })
        }
        val names = HashSet<String>()
        val allFingerprints = ArrayList<String>()
        // Validate all fingerprint and setup attributes, not merely the first one.
        for (part in listOf(session) + media) {
            for (line in part.filter { it.startsWith("a=fingerprint:") }) {
                allFingerprints.add(fingerprint.matchEntire(line)?.groupValues?.get(1)?.uppercase() ?: return null)
            }
            if (part.any { it.startsWith("a=setup:") && it !in setup }) return null
        }
        if (allFingerprints.isEmpty() || allFingerprints.distinct().size != 1) return null
        for (part in media) {
            val fields = part.first().split(' ').filter { it.isNotEmpty() }
            if (fields.size < 4 || fields[0] !in setOf("m=audio", "m=video") || !names.add(fields[0]) || fields[2] !in protocols) return null
            if ((fields[1].toIntOrNull() ?: return null) !in 1..65535 || "a=rtcp-mux" !in part) return null
            if ((session + part).none { it.startsWith("a=fingerprint:") }) return null
            val effectiveSetup = part.filter { it.startsWith("a=setup:") }.ifEmpty { session.filter { it.startsWith("a=setup:") } }
            val selectedSetup = effectiveSetup.distinct().singleOrNull() ?: return null
            if (selectedSetup !in setup) return null
        }
        return allFingerprints.singleOrNull() ?: allFingerprints.first()
    }
}
