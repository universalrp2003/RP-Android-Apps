package com.rpideas.secretmessage.wifitest

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Base64

/**
 * Experimental bounded frames for attachments, ONLY inside a verified MLS session. This codec is
 * not itself a transport or proof that a peer consented. Callers
 * must bind every transfer ID to one authenticated peer and session, require explicit acceptance,
 * bound outstanding transfers, apply backpressure, and discard partial files on failure.
 */
internal object AttachmentSignalCodec {
    private const val FORMAT = 1
    private const val KIND_ATTACHMENT = 7 // 1–5 are chat/card, 6 is voice control
    private const val VERSION = 1
    private const val MAX_WIRE = 17 * 1024
    private const val MAX_NAME_BYTES = 160
    private const val MAX_MIME_BYTES = 127

    sealed interface Frame {
        val id: String
        data class Offer(override val id: String, val name: String, val mime: String,
                         val size: Long, val sha256: ByteArray, val voice: Boolean,
                         /** Kind 10 requires a durable-resume response, never a legacy ACCEPT. */
                         val durable: Boolean = false,
                         /** Captured at send time; a waiting item does not expire before receipt. */
                         val lifetimeSeconds: Long = 10_080L,
                         /** Metadata only: never starts the one-transfer engine. */
                         val manifest: Boolean = false) : Frame
        data class Chunk(override val id: String, val offset: Long, val data: ByteArray) : Frame
        /** Next byte expected, sent only after one chunk is safely written. */
        data class Progress(override val id: String, val nextOffset: Long) : Frame
        /** Receiver's durable prefix after reconnect; sent only to a resume-capable peer. */
        data class Resume(override val id: String, val nextOffset: Long) : Frame
        data class Control(override val id: String, val kind: ControlKind) : Frame
    }
    enum class ControlKind(val wire: Int) { ACCEPT(2), DECLINE(3), FINISH(5), RECEIVED(6), CANCEL(7), ALREADY_RECEIVED(11), BUSY(12), REQUEST(14), WITHDRAW(15) }

    fun encode(frame: Frame): String {
        require(valid(frame)) { "invalid attachment frame" }
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeByte(FORMAT); out.writeByte(KIND_ATTACHMENT); out.writeByte(VERSION)
            out.writeByte(when (frame) { is Frame.Offer -> if (frame.manifest) 13 else if (frame.durable) 10 else 1; is Frame.Chunk -> 4; is Frame.Progress -> 8; is Frame.Resume -> 9; is Frame.Control -> frame.kind.wire })
            out.write(frame.id.toByteArray(Charsets.US_ASCII))
            when (frame) {
                is Frame.Offer -> {
                    out.writeByte(if (frame.voice) 1 else 0)
                    writeString(out, frame.name); writeString(out, frame.mime)
                    out.writeLong(frame.size); out.write(frame.sha256)
                    if (frame.durable) out.writeLong(frame.lifetimeSeconds)
                }
                is Frame.Chunk -> { out.writeLong(frame.offset); out.writeShort(frame.data.size); out.write(frame.data) }
                is Frame.Progress -> out.writeLong(frame.nextOffset)
                is Frame.Resume -> out.writeLong(frame.nextOffset)
                is Frame.Control -> Unit
            }
        }
        require(bytes.size() <= MAX_WIRE)
        return Base64.getEncoder().encodeToString(bytes.toByteArray())
    }

    fun decode(encoded: String): Frame? {
        if (encoded.isEmpty() || encoded.length > ((MAX_WIRE + 2) / 3) * 4) return null
        return try {
            val bytes = Base64.getDecoder().decode(encoded)
            if (bytes.size > MAX_WIRE) return null
            val input = DataInputStream(ByteArrayInputStream(bytes))
            if (input.readUnsignedByte() != FORMAT || input.readUnsignedByte() != KIND_ATTACHMENT ||
                input.readUnsignedByte() != VERSION) return null
            val kind = input.readUnsignedByte()
            val idBytes = ByteArray(32); input.readFully(idBytes)
            val id = String(idBytes, Charsets.US_ASCII)
            val frame = when (kind) {
                1, 10, 13 -> {
                    val voice = input.readUnsignedByte()
                    if (voice !in 0..1) return null
                    val name = readString(input, MAX_NAME_BYTES); val mime = readString(input, MAX_MIME_BYTES)
                    val size = input.readLong(); val hash = ByteArray(32); input.readFully(hash)
                    // Early development snapshots used kind 10 without a lifetime. They migrate
                    // to the shortest preset rather than becoming unreadable.
                    val lifetime = if (kind in setOf(10, 13) && input.available() > 0) input.readLong() else 10_080L
                    Frame.Offer(id, name, mime, size, hash, voice == 1, durable = kind != 1, lifetimeSeconds = lifetime, manifest = kind == 13)
                }
                4 -> {
                    val offset = input.readLong(); val length = input.readUnsignedShort()
                    if (length !in 1..AttachmentReceiveGuard.MAX_CHUNK || length > input.available()) return null
                    val data = ByteArray(length); input.readFully(data); Frame.Chunk(id, offset, data)
                }
                8 -> Frame.Progress(id, input.readLong())
                9 -> Frame.Resume(id, input.readLong())
                else -> {
                    val control = ControlKind.entries.firstOrNull { it.wire == kind } ?: return null
                    Frame.Control(id, control)
                }
            }
            frame.takeIf { input.available() == 0 && valid(it) }
        } catch (_: Exception) { null }
    }

    private fun valid(frame: Frame): Boolean {
        if (frame.id.length != 32 || !frame.id.all { it in '0'..'9' || it in 'a'..'f' }) return false
        return when (frame) {
            is Frame.Offer -> (!frame.manifest || frame.durable) && frame.size in 1..AttachmentReceiveGuard.MAX_BYTES && frame.sha256.size == 32 &&
                (!frame.durable || frame.lifetimeSeconds in setOf(10_080L, 86_400L, 604_800L)) &&
                frame.name.isNotBlank() && frame.name != "." && frame.name != ".." &&
                frame.name.toByteArray(Charsets.UTF_8).size <= MAX_NAME_BYTES &&
                frame.name.none { it == '/' || it == '\\' || Character.isISOControl(it) || Character.isSurrogate(it) } &&
                frame.mime.toByteArray(Charsets.UTF_8).size <= MAX_MIME_BYTES &&
                frame.mime.matches(Regex("[a-zA-Z0-9!#&^_.+\\-]+/[a-zA-Z0-9!#&^_.+\\-]+")) &&
                (!frame.voice || frame.mime.startsWith("audio/", ignoreCase = true))
            is Frame.Chunk -> frame.offset >= 0 && frame.offset <= AttachmentReceiveGuard.MAX_BYTES &&
                frame.data.size in 1..AttachmentReceiveGuard.MAX_CHUNK &&
                frame.data.size.toLong() <= AttachmentReceiveGuard.MAX_BYTES - frame.offset
            is Frame.Progress -> frame.nextOffset in 1..AttachmentReceiveGuard.MAX_BYTES
            is Frame.Resume -> frame.nextOffset in 0..AttachmentReceiveGuard.MAX_BYTES
            is Frame.Control -> true
        }
    }
    private fun writeString(out: DataOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8); out.writeShort(bytes.size); out.write(bytes)
    }
    private fun readString(input: DataInputStream, max: Int): String {
        val size = input.readUnsignedShort()
        require(size in 1..max && size <= input.available())
        val bytes = ByteArray(size); input.readFully(bytes)
        return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
    }
}
