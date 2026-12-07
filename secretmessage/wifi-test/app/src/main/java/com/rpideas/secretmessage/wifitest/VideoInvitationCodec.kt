package com.rpideas.secretmessage.wifitest

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.charset.CodingErrorAction
import java.util.Base64

/**
 * Video-specific, versioned control and media-setup frames. They must travel only inside a
 * verified MLS chat and be bound to its peer, session generation and call ID.
 * Older builds must not interpret video as voice. Parsing never opens a camera or starts capture.
 */
internal object VideoInvitationCodec {
    private const val FORMAT = 1
    private const val KIND_VIDEO = 8 // chat/card 1–5, voice 6, attachment 7
    private const val VERSION = 1
    private const val MAX_BYTES = 32 * 1024
    private const val MAX_SDP = 24 * 1024
    private const val MAX_CANDIDATE = 2048
    private const val MAX_MID = 128

    enum class Kind(val wire: Int) { PROBE(1), READY(2), INVITE(3), ACCEPT(4), DECLINE(5), END(6), OFFER(7), ANSWER(8), ICE(9), CAMERA_ON(10), CAMERA_OFF(11), CAMERA_UNAVAILABLE(12) }
    data class Signal(val kind: Kind, val callId: String, val text: String = "", val mid: String = "", val line: Int = 0)

    fun validId(id: String): Boolean = id.length == 32 && id.all { it in '0'..'9' || it in 'a'..'f' }
    private fun validText(text: String, max: Int): Boolean = text.isNotEmpty() && text.toByteArray(Charsets.UTF_8).size <= max &&
        text.none { it == '\u0000' || Character.isSurrogate(it) }
    private fun valid(signal: Signal): Boolean {
        if (!validId(signal.callId) || signal.line !in 0..255) return false
        return when (signal.kind) {
            Kind.OFFER, Kind.ANSWER -> signal.mid.isEmpty() && signal.line == 0 && validText(signal.text, MAX_SDP)
            Kind.ICE -> validText(signal.text, MAX_CANDIDATE) && validText(signal.mid, MAX_MID) &&
                signal.text.none { it == '\r' || it == '\n' } && signal.mid.none { it == '\r' || it == '\n' }
            else -> signal.text.isEmpty() && signal.mid.isEmpty() && signal.line == 0
        }
    }

    fun encode(signal: Signal): String {
        require(valid(signal)) { "invalid video signal" }
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { output ->
            output.writeByte(FORMAT); output.writeByte(KIND_VIDEO); output.writeByte(VERSION); output.writeByte(signal.kind.wire)
            output.write(signal.callId.toByteArray(Charsets.US_ASCII))
            when (signal.kind) {
                Kind.OFFER, Kind.ANSWER -> writeText(output, signal.text)
                Kind.ICE -> { writeText(output, signal.text); writeText(output, signal.mid); output.writeShort(signal.line) }
                else -> Unit
            }
        }
        require(bytes.size() <= MAX_BYTES)
        return Base64.getEncoder().encodeToString(bytes.toByteArray())
    }

    fun decode(encoded: String): Signal? {
        if (encoded.isEmpty() || encoded.length > ((MAX_BYTES + 2) / 3) * 4) return null
        return try {
            val bytes = Base64.getDecoder().decode(encoded)
            if (bytes.size !in 36..MAX_BYTES) return null
            val input = DataInputStream(ByteArrayInputStream(bytes))
            if (input.readUnsignedByte() != FORMAT || input.readUnsignedByte() != KIND_VIDEO || input.readUnsignedByte() != VERSION) return null
            val wire = input.readUnsignedByte()
            val kind = Kind.entries.firstOrNull { it.wire == wire } ?: return null
            val rawId = ByteArray(32); input.readFully(rawId)
            if (rawId.any { it.toInt() !in 0..127 }) return null
            val id = String(rawId, Charsets.US_ASCII)
            val signal = when (kind) {
                Kind.OFFER, Kind.ANSWER -> Signal(kind, id, text = readText(input, MAX_SDP))
                Kind.ICE -> Signal(kind, id, text = readText(input, MAX_CANDIDATE), mid = readText(input, MAX_MID), line = input.readUnsignedShort())
                else -> Signal(kind, id)
            }
            signal.takeIf { input.available() == 0 && valid(it) }
        } catch (_: Exception) { null }
    }
    private fun writeText(output: DataOutputStream, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        output.writeShort(bytes.size); output.write(bytes)
    }
    private fun readText(input: DataInputStream, max: Int): String {
        val size = input.readUnsignedShort()
        require(size in 1..max && size <= input.available())
        val bytes = ByteArray(size); input.readFully(bytes)
        return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes)).toString()
    }
}
