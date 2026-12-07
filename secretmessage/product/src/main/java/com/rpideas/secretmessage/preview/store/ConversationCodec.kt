package com.rpideas.secretmessage.preview.store

import com.rpideas.secretmessage.preview.model.EphemeralMessage
import com.rpideas.secretmessage.preview.model.InlineSegment
import com.rpideas.secretmessage.preview.model.MessageContent
import com.rpideas.secretmessage.preview.model.MessageDeliveryState
import com.rpideas.secretmessage.preview.model.NormalizedPoint
import com.rpideas.secretmessage.preview.model.VectorStroke
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException

/**
 * Turns a conversation into bytes for the encrypted store, and back.
 *
 * This is the same shape of format the wire uses, for the same reasons: explicit version, explicit
 * field order, every length bounded before it is trusted, and a decode that returns null rather
 * than a half-read conversation. What it is *not* is a serializer for anything else — it only ever
 * describes the fields of [EphemeralMessage], so a new model field is a compile error here rather
 * than something quietly dropped and lost on the next restart.
 *
 * Time is stored as a **wall-clock** stamp, because the store outlives a process. The lifetime is
 * stored alongside it, so the expiry point is recomputed rather than frozen: a message saved with
 * seven days left is still seven days from its own send time after a reboot, which `elapsedRealtime`
 * alone cannot express.
 */
object ConversationCodec {
    private const val FORMAT = 3
    private const val PIN_FORMAT = 2
    private const val LEGACY_FORMAT = 1

    // The two segment types an inline message can hold. Named constants rather than a bare 0/1 so
    // a third segment type cannot silently reuse a number that is already on disk.
    private const val SEGMENT_TEXT = 0
    private const val SEGMENT_GLYPH = 1

    private const val MAX_ID_BYTES = 128
    private const val MAX_TEXT_BYTES = 64 * 1024
    private const val MAX_STROKES = 4_096
    private const val MAX_POINTS_PER_STROKE = 4_096
    private const val MAX_SEGMENTS = 4_096
    private const val MAX_MESSAGES = 4_096

    /** One stored message and the moment it was stored, which the expiry rule needs. */
    data class StoredMessage(
        val message: EphemeralMessage,
        val storedAtMillis: Long,
        val lifetimeSeconds: Long,
        /** How long the sender had left when this was saved, so a restart cannot extend its life. */
        val remainingSecondsAtSave: Long,
    ) {
        /**
         * The same message, with its countdown re-based onto the new process's clock.
         *
         * The stored deadline is elapsed-realtime milliseconds from the process that wrote it, and
         * elapsed time restarts at zero when the app is reopened. Replaying it unchanged left every
         * restored message looking expired — or, worse, alive forever — depending on how long the
         * phone had been up. What survived the restart is [remainingSecondsAtSave], so the deadline
         * is rebuilt from that.
         */
        fun restoredDeadline(nowElapsedMillis: Long): EphemeralMessage =
            message.copy(deadlineElapsedMillis = if (
                (message.isFromLocalUser && message.deliveryState == MessageDeliveryState.QUEUED_FOR_PEER) ||
                remainingSecondsAtSave <= 0L
            ) null else nowElapsedMillis + remainingSecondsAtSave * 1_000L)
    }

    fun encode(messages: List<StoredMessage>): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeByte(FORMAT)
            out.writeInt(messages.size)
            for (stored in messages) writeMessage(out, stored)
        }
        return bytes.toByteArray()
    }

    /** The saved conversation, or null if the bytes are not a conversation this build understands. */
    fun decode(bytes: ByteArray): List<StoredMessage>? {
        if (bytes.isEmpty()) return null
        return try {
            val input = DataInputStream(ByteArrayInputStream(bytes))
            val version = input.readUnsignedByte()
            if (version != FORMAT && version != PIN_FORMAT && version != LEGACY_FORMAT) return null
            val count = input.readInt()
            if (count < 0 || count > MAX_MESSAGES) return null
            val messages = ArrayList<StoredMessage>(count)
            repeat(count) { messages.add(readStoredMessage(input, version) ?: return null) }
            if (input.available() != 0) null else messages
        } catch (malformed: IllegalArgumentException) {
            null
        } catch (truncated: EOFException) {
            null
        } catch (unreadable: IOException) {
            null
        }
    }

    private fun writeMessage(out: DataOutputStream, stored: StoredMessage) {
        val message = stored.message
        writeString(out, message.id, MAX_ID_BYTES)
        out.writeBoolean(message.isFromLocalUser)
        out.writeInt(message.configuredViewSeconds)
        out.writeByte(message.deliveryState.ordinal)
        out.writeLong(message.deadlineElapsedMillis ?: NO_DEADLINE)
        out.writeLong(stored.storedAtMillis)
        out.writeLong(stored.lifetimeSeconds)
        out.writeLong(stored.remainingSecondsAtSave)
        out.writeInt(message.content.inlineSegments.size)
        for (segment in message.content.inlineSegments) {
            when (segment) {
                is InlineSegment.EnglishText -> {
                    out.writeByte(SEGMENT_TEXT)
                    writeString(out, segment.text, MAX_TEXT_BYTES)
                }
                is InlineSegment.DrawnGlyph -> {
                    out.writeByte(SEGMENT_GLYPH)
                    out.writeFloat(segment.displayHeightDp)
                    writeStrokes(out, segment.strokes)
                }
            }
        }
        writeStrokes(out, message.content.fullPictureStrokes)
        val pin = message.peerPin.orEmpty()
        require(pin.toByteArray(Charsets.UTF_8).size <= MAX_ID_BYTES)
        require(pin.isEmpty() || (pin.count { it == ' ' } == 1 &&
            pin.substringBefore(' ').isNotEmpty() && pin.substringAfter(' ').isNotEmpty()))
        writeString(out, pin, MAX_ID_BYTES)
        require(message.timelineMillis == null || message.timelineMillis >= 0L)
        out.writeLong(message.timelineMillis ?: -1L)
    }

    private fun readStoredMessage(input: DataInputStream, version: Int): StoredMessage? {
        val id = readString(input, MAX_ID_BYTES) ?: return null
        val fromLocal = input.readBoolean()
        val viewSeconds = input.readInt()
        val stateOrdinal = input.readUnsignedByte()
        val state = MessageDeliveryState.entries.getOrNull(stateOrdinal) ?: return null
        val deadlineRaw = input.readLong()
        val storedAt = input.readLong()
        val lifetime = input.readLong()
        val remaining = input.readLong()
        val segmentCount = input.readInt()
        if (segmentCount !in 0..MAX_SEGMENTS) return null
        val segments = ArrayList<InlineSegment>(segmentCount)
        repeat(segmentCount) {
            when (input.readUnsignedByte()) {
                SEGMENT_TEXT -> segments.add(InlineSegment.EnglishText(readString(input, MAX_TEXT_BYTES) ?: return null))
                SEGMENT_GLYPH -> {
                    val heightDp = input.readFloat()
                    if (!heightDp.isFinite() || heightDp < 0f) return null
                    val strokes = readStrokes(input) ?: return null
                    segments.add(InlineSegment.DrawnGlyph(strokes, heightDp))
                }
                else -> return null
            }
        }
        val picture = readStrokes(input) ?: return null
        val pin = if (version >= PIN_FORMAT) (readString(input, MAX_ID_BYTES) ?: return null).ifEmpty { null } else null
        if (pin != null && (pin.count { it == ' ' } != 1 || pin.substringBefore(' ').isEmpty() ||
                pin.substringAfter(' ').isEmpty())) return null
        val timeline = if (version >= FORMAT) input.readLong().let { if (it == -1L) null else if (it >= 0) it else return null } else null
        return StoredMessage(
            message = EphemeralMessage(
                id = id,
                isFromLocalUser = fromLocal,
                content = MessageContent(inlineSegments = segments, fullPictureStrokes = picture),
                configuredViewSeconds = viewSeconds,
                deliveryState = state,
                deadlineElapsedMillis = if (deadlineRaw == NO_DEADLINE) null else deadlineRaw,
                peerPin = pin,
                timelineMillis = timeline,
            ),
            storedAtMillis = storedAt,
            lifetimeSeconds = lifetime,
            remainingSecondsAtSave = remaining,
        )
    }

    private fun writeStrokes(out: DataOutputStream, strokes: List<VectorStroke>) {
        out.writeInt(strokes.size)
        for (stroke in strokes) {
            out.writeFloat(stroke.widthFraction)
            out.writeInt(stroke.points.size)
            for (point in stroke.points) {
                out.writeFloat(point.x)
                out.writeFloat(point.y)
            }
        }
    }

    private fun readStrokes(input: DataInputStream): List<VectorStroke>? {
        val count = input.readInt()
        if (count !in 0..MAX_STROKES) return null
        val strokes = ArrayList<VectorStroke>(count)
        repeat(count) {
            val width = input.readFloat()
            val pointCount = input.readInt()
            if (pointCount !in 0..MAX_POINTS_PER_STROKE) return null
            val points = ArrayList<NormalizedPoint>(pointCount)
            repeat(pointCount) { points.add(NormalizedPoint(input.readFloat(), input.readFloat())) }
            strokes.add(VectorStroke(points, width))
        }
        return strokes
    }

    private fun writeString(out: DataOutputStream, value: String, cap: Int) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        val safe = if (bytes.size > cap) bytes.copyOf(cap) else bytes
        out.writeInt(safe.size)
        out.write(safe)
    }

    private fun readString(input: DataInputStream, cap: Int): String? {
        val length = input.readInt()
        if (length < 0 || length > cap) return null
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    /** `Long.MIN_VALUE` marks "no deadline"; a real deadline is never negative. */
    private const val NO_DEADLINE = Long.MIN_VALUE
}
