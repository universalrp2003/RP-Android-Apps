package com.rpideas.secretmessage.wifitest

import java.util.Base64

/**
 * Reserved, video-specific invitation controls. These are not wired into the app yet. They must
 * only be delivered over a verified MLS chat and bound to its peer and generation. Older builds
 * must not interpret a video invitation as an audio invitation. Camera permission and explicit
 * local acceptance are separate requirements; decoding a packet never starts capture.
 */
internal object VideoInvitationCodec {
    private const val FORMAT = 1
    private const val KIND_VIDEO = 8 // chat/card 1–5, voice 6, attachment 7
    private const val VERSION = 1
    private const val LENGTH = 36

    enum class Kind(val wire: Int) { PROBE(1), READY(2), INVITE(3), ACCEPT(4), DECLINE(5), END(6) }
    data class Signal(val kind: Kind, val callId: String)

    fun validId(id: String): Boolean = id.length == 32 && id.all { it in '0'..'9' || it in 'a'..'f' }

    fun encode(signal: Signal): String {
        require(validId(signal.callId))
        val bytes = byteArrayOf(FORMAT.toByte(), KIND_VIDEO.toByte(), VERSION.toByte(), signal.kind.wire.toByte()) +
            signal.callId.toByteArray(Charsets.US_ASCII)
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun decode(encoded: String): Signal? {
        if (encoded.length != 48) return null
        return try {
            val bytes = Base64.getDecoder().decode(encoded)
            if (bytes.size != LENGTH || bytes[0].toInt() != FORMAT || bytes[1].toInt() != KIND_VIDEO || bytes[2].toInt() != VERSION) return null
            val kind = Kind.entries.firstOrNull { it.wire == bytes[3].toInt() } ?: return null
            val rawId = bytes.copyOfRange(4, LENGTH)
            // Decode ASCII strictly rather than replacing non-ASCII bytes with a placeholder.
            if (rawId.any { it.toInt() !in 0..127 }) return null
            val id = String(rawId, Charsets.US_ASCII)
            Signal(kind, id).takeIf { validId(id) }
        } catch (_: IllegalArgumentException) { null }
    }
}
