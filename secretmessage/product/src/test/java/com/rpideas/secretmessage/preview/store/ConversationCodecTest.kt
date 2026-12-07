package com.rpideas.secretmessage.preview.store

import com.rpideas.secretmessage.preview.model.EphemeralMessage
import com.rpideas.secretmessage.preview.model.InlineSegment
import com.rpideas.secretmessage.preview.model.MessageContent
import com.rpideas.secretmessage.preview.model.MessageDeliveryState
import com.rpideas.secretmessage.preview.model.NormalizedPoint
import com.rpideas.secretmessage.preview.model.VectorStroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Saving and reloading a conversation. A round trip that loses a field loses a message. */
class ConversationCodecTest {
    private val stroke = VectorStroke(
        points = listOf(NormalizedPoint(0f, 0f), NormalizedPoint(0.5f, 0.5f), NormalizedPoint(1f, 1f)),
        widthFraction = 0.05f,
    )

    private fun message(
        id: String = "m-1",
        fromLocal: Boolean = true,
        state: MessageDeliveryState = MessageDeliveryState.DELIVERED_WAITING_VIEW,
        deadline: Long? = null,
    ) = EphemeralMessage(
        id = id,
        isFromLocalUser = fromLocal,
        content = MessageContent(
            inlineSegments = listOf(
                InlineSegment.EnglishText("Hello there"),
                InlineSegment.DrawnGlyph(listOf(stroke), 32f),
            ),
        ),
        configuredViewSeconds = 120,
        deliveryState = state,
        deadlineElapsedMillis = deadline,
    )

    private fun stored(
        message: EphemeralMessage = message(),
        storedAt: Long = 1_000L,
        lifetime: Long = 300L,
        remaining: Long = 250L,
    ) = ConversationCodec.StoredMessage(message, storedAt, lifetime, remaining)

    @Test
    fun `a conversation survives a round trip`() {
        val original = listOf(stored(), stored(message(id = "m-2", fromLocal = false)))
        val decoded = ConversationCodec.decode(ConversationCodec.encode(original))
        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun `text and drawn glyphs both come back`() {
        val decoded = ConversationCodec.decode(ConversationCodec.encode(listOf(stored())))!!
        val segments = decoded.single().message.content.inlineSegments
        assertEquals(2, segments.size)
        assertTrue(segments[0] is InlineSegment.EnglishText)
        assertTrue(segments[1] is InlineSegment.DrawnGlyph)
        assertEquals(32f, (segments[1] as InlineSegment.DrawnGlyph).displayHeightDp, 0.001f)
    }

    @Test
    fun `a deadline is preserved, and so is having none`() {
        val withDeadline = ConversationCodec.decode(
            ConversationCodec.encode(listOf(stored(message(deadline = 31_000L)))),
        )!!
        assertEquals(31_000L, withDeadline.single().message.deadlineElapsedMillis)
        val without = ConversationCodec.decode(ConversationCodec.encode(listOf(stored())))!!
        assertNull(without.single().message.deadlineElapsedMillis)
    }

    @Test
    fun `the lifetime travels with the message`() {
        val decoded = ConversationCodec.decode(
            ConversationCodec.encode(listOf(stored(lifetime = 7 * 86_400L))),
        )!!
        assertEquals(7 * 86_400L, decoded.single().lifetimeSeconds)
    }

    @Test
    fun `an unknown version is refused rather than guessed`() {
        val bytes = ConversationCodec.encode(listOf(stored()))
        bytes[0] = 99
        assertNull(ConversationCodec.decode(bytes))
    }

    @Test
    fun `a truncated file is refused`() {
        val bytes = ConversationCodec.encode(listOf(stored()))
        assertNull(ConversationCodec.decode(bytes.copyOf(bytes.size - 8)))
    }

    @Test
    fun `an empty file is refused`() {
        assertNull(ConversationCodec.decode(ByteArray(0)))
    }

    @Test
    fun `a corrupted count does not allocate without bound`() {
        // A negative or enormous message count must be rejected before any allocation loop runs.
        val bytes = ConversationCodec.encode(listOf(stored()))
        bytes[1] = 0x7f
        bytes[2] = 0xff.toByte()
        bytes[3] = 0xff.toByte()
        bytes[4] = 0xff.toByte()
        assertNull(ConversationCodec.decode(bytes))
    }

    @Test
    fun `a restored message counts down from what was left, not from the old process clock`() {
        // Elapsed-realtime milliseconds restart at zero when the app is reopened, so a stored
        // deadline is meaningless in the new process. Replaying it unchanged made a restored
        // message look long expired — the "come back and everything is gone" report.
        val saved = stored(message = message(deadline = 900_000L), remaining = 250L)
        val restored = saved.restoredDeadline(nowElapsedMillis = 5_000L)
        assertEquals(5_000L + 250_000L, restored.deadlineElapsedMillis)

        // A message whose time had already run out when it was saved does not come back at all.
        assertNull(stored(remaining = 0L).restoredDeadline(5_000L).deadlineElapsedMillis)
    }

    @Test
    fun `a queued message has no running deadline after reloading`() {
        val queued = stored(message(state = MessageDeliveryState.QUEUED_FOR_PEER), remaining = 86_400L)
        val decoded = ConversationCodec.decode(ConversationCodec.encode(listOf(queued)))!!.single()
        assertNull(decoded.restoredDeadline(5_000L).deadlineElapsedMillis)
    }

    @Test
    fun `an empty conversation round trips`() {
        assertEquals(emptyList<ConversationCodec.StoredMessage>(), ConversationCodec.decode(ConversationCodec.encode(emptyList())))
    }
}

class ConversationPinCodecTest {
    private fun message(pin: String?) = EphemeralMessage(
        "id", true, MessageContent(inlineSegments = listOf(InlineSegment.EnglishText("hi"))),
        60, MessageDeliveryState.QUEUED_FOR_PEER, null, peerPin = pin,
    )
    private fun stored(pin: String?) = ConversationCodec.StoredMessage(message(pin), 10, 60, 60)

    @Test fun exactKeySurvivesEncryptedStorePayloadRoundTrip() {
        val original = listOf(stored("peer " + "a".repeat(64)))
        assertEquals(original, ConversationCodec.decode(ConversationCodec.encode(original)))
    }

    @Test fun legacyHistoryLoadsWithoutInventingAPeerKey() {
        // Version 1 has the exact same fields except the final peer-pin string.
        val bytes = ConversationCodec.encode(listOf(stored(null)))
        val legacy = bytes.copyOf(bytes.size - 12)
        legacy[0] = 1
        assertEquals(listOf(stored(null)), ConversationCodec.decode(legacy))
    }

    @Test fun versionTwoWithoutTimelineStillLoadsAndKeepsPin() {
        val original = stored("peer " + "a".repeat(64))
        val bytes = ConversationCodec.encode(listOf(original))
        val old = bytes.copyOf(bytes.size - 8)
        old[0] = 2
        assertEquals(listOf(original), ConversationCodec.decode(old))
    }

    @Test fun timelineRoundTripsSeparatelyFromExpiryTime() {
        val original = stored("peer " + "b".repeat(64)).let { it.copy(message = it.message.copy(timelineMillis = 4L), storedAtMillis = 20L) }
        assertEquals(listOf(original), ConversationCodec.decode(ConversationCodec.encode(listOf(original))))
    }

    @Test fun oversizedPinIsNotSilentlyTruncated() {
        assertTrue(runCatching { ConversationCodec.encode(listOf(stored("peer " + "a".repeat(130)))) }.isFailure)
    }
}
