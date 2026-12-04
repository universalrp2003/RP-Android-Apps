package com.rpideas.secretmessage.wifitest

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Base64

/**
 * Versioned, size-bounded control messages intended ONLY for an already verified MLS session.
 * This is not a media transport. In particular, SDP and ICE must never be accepted from a URL,
 * notification, relay metadata, unverified chat, or a different peer/session/call.
 * Older clients reject this unknown kind without interpreting it as a chat message.
 */
internal object VoiceSignalCodec {
    private const val FORMAT = 1
    private const val KIND_VOICE = 6
    private const val VERSION = 1
    private const val MAX_BYTES = 32 * 1024
    private const val MAX_TEXT = 24 * 1024
    private const val MAX_CANDIDATE = 2048
    private const val MAX_MID = 128

    enum class Kind(val wire: Int) { PROBE(1), READY(2), INVITE(3), ACCEPT(4), DECLINE(5), OFFER(6), ANSWER(7), ICE(8), END(9), SPEAKER_ON(10), SPEAKER_OFF(11) }
    data class Signal(val kind: Kind, val callId: String, val text: String = "", val mid: String = "", val line: Int = 0)

    fun encode(signal: Signal): String {
        require(valid(signal)) { "invalid voice signal" }
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { output ->
            output.writeByte(FORMAT); output.writeByte(KIND_VOICE); output.writeByte(VERSION)
            output.writeByte(signal.kind.wire)
            output.write(signal.callId.toByteArray(Charsets.US_ASCII)) // 128-bit random call ID in lowercase hex
            when (signal.kind) {
                Kind.OFFER, Kind.ANSWER -> writeText(output, signal.text)
                Kind.ICE -> { writeText(output, signal.text); writeText(output, signal.mid); output.writeShort(signal.line) }
                else -> Unit
            }
        }
        require(bytes.size() <= MAX_BYTES)
        return Base64.getEncoder().encodeToString(bytes.toByteArray())
    }

    /** Strict decoding: unknown versions, trailing data, malformed UTF-8 and oversize are rejected. */
    fun decode(encoded: String): Signal? {
        if (encoded.isEmpty() || encoded.length > ((MAX_BYTES + 2) / 3) * 4) return null
        return try {
            val bytes = Base64.getDecoder().decode(encoded)
            if (bytes.size > MAX_BYTES) return null
            val input = DataInputStream(ByteArrayInputStream(bytes))
            if (input.readUnsignedByte() != FORMAT || input.readUnsignedByte() != KIND_VOICE || input.readUnsignedByte() != VERSION) return null
            val wire = input.readUnsignedByte()
            val kind = Kind.entries.firstOrNull { it.wire == wire } ?: return null
            val idBytes = ByteArray(32); input.readFully(idBytes)
            val id = String(idBytes, Charsets.US_ASCII)
            val signal = when (kind) {
                Kind.OFFER, Kind.ANSWER -> Signal(kind, id, text = readText(input, MAX_TEXT))
                Kind.ICE -> Signal(kind, id, text = readText(input, MAX_CANDIDATE), mid = readText(input, MAX_MID), line = input.readUnsignedShort())
                else -> Signal(kind, id)
            }
            signal.takeIf { input.available() == 0 && valid(it) }
        } catch (_: Exception) { null }
    }

    private fun valid(s: Signal): Boolean {
        if (s.callId.length != 32 || !s.callId.all { it in '0'..'9' || it in 'a'..'f' }) return false
        if (s.line !in 0..255) return false
        fun validText(text: String, max: Int) = text.isNotEmpty() && text.toByteArray(Charsets.UTF_8).size <= max &&
            text.none { it == '\u0000' } && !text.any { Character.isSurrogate(it) }
        return when (s.kind) {
            Kind.OFFER, Kind.ANSWER -> s.mid.isEmpty() && s.line == 0 && validText(s.text, MAX_TEXT)
            Kind.ICE -> validText(s.text, MAX_CANDIDATE) && validText(s.mid, MAX_MID) &&
                s.text.none { it == '\r' || it == '\n' } && s.mid.none { it == '\r' || it == '\n' }
            else -> s.text.isEmpty() && s.mid.isEmpty() && s.line == 0
        }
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
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
    }
}
