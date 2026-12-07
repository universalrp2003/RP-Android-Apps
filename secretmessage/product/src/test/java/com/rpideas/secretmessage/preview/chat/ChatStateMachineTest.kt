package com.rpideas.secretmessage.preview.chat

import com.rpideas.secretmessage.preview.model.DecryptedChatPayload
import com.rpideas.secretmessage.preview.model.EphemeralMessage
import com.rpideas.secretmessage.preview.model.InlineSegment
import com.rpideas.secretmessage.preview.model.MessageContent
import com.rpideas.secretmessage.preview.model.MessageDeliveryState
import com.rpideas.secretmessage.preview.model.NormalizedPoint
import com.rpideas.secretmessage.preview.model.VectorStroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatStateMachineTest {
    private val text = MessageContent(inlineSegments = listOf(InlineSegment.EnglishText("hello")))
    private val picture = MessageContent(
        fullPictureStrokes = listOf(
            VectorStroke(listOf(NormalizedPoint(0.1f, 0.2f), NormalizedPoint(0.4f, 0.6f)), 0.03f),
        ),
    )

    @Test
    fun sendStartsThirtySecondUndeliveredTimerAndExpiresWithoutDelivery() {
        val sent = ChatStateMachine.send(emptyList(), "m-1", text, 1_000L)
        val message = sent.messages.single()

        assertTrue(message.isFromLocalUser)
        assertEquals(MessageDeliveryState.SENDING_UNDELIVERED, message.deliveryState)
        assertEquals(31_000L, message.deadlineElapsedMillis)
        // The payload carries the lifetime. With no lifetime chosen it is the default, because the
        // short view slider that used to supply a fallback no longer exists.
        val lifetime = MessageLifetime.DEFAULT_LIFETIME_SECONDS
        assertEquals(
            listOf(DecryptedChatPayload.ChatMessagePayload("m-1", lifetime.toInt(), text, lifetime)),
            sent.outbound,
        )

        assertEquals(1, ChatStateMachine.expire(sent.messages, 30_999L).messages.size)
        val expired = ChatStateMachine.expire(sent.messages, 31_000L)
        assertTrue(expired.messages.isEmpty())
        assertEquals(listOf(DecryptedChatPayload.PurgeNowSync("m-1")), expired.outbound)
    }

    @Test
    fun queuedMessageWaitsWithoutExpiryUntilDeliveryAcknowledgement() {
        val queued = ChatStateMachine.send(emptyList(), "queued-1", text, 0L, 86_400L, true)
        assertEquals(MessageDeliveryState.QUEUED_FOR_PEER, queued.messages.single().deliveryState)
        assertEquals(null, queued.messages.single().deadlineElapsedMillis)
        assertEquals(queued.messages, ChatStateMachine.expire(queued.messages, 999_999_999L).messages)
        val delivered = ChatStateMachine.receive(queued.messages, DecryptedChatPayload.DeliveryAck("queued-1"), 1_000L, false)
        assertEquals(MessageDeliveryState.DELIVERED_WAITING_VIEW, delivered.messages.single().deliveryState)
        assertEquals(86_401_000L, delivered.messages.single().deadlineElapsedMillis)
    }

    @Test
    fun retryOfSameIncomingMessageReacknowledgesWithoutDuplicatingOrResettingDeadline() {
        val payload = DecryptedChatPayload.ChatMessagePayload("r-1", 120, text, 86_400L)
        val first = ChatStateMachine.receive(emptyList(), payload, 1_000L, false)
        val retried = ChatStateMachine.receive(first.messages, payload, 20_000L, false)
        assertEquals(first.messages, retried.messages)
        assertEquals(listOf(DecryptedChatPayload.DeliveryAck("r-1")), retried.outbound)
    }

    @Test
    fun deliveryAckStopsUndeliveredTimerAndWaitsForView() {
        val sent = ChatStateMachine.send(emptyList(), "m-1", text, 0L).messages
        val delivered = ChatStateMachine.receive(sent, DecryptedChatPayload.DeliveryAck("m-1"), 5_000L, false)

        val message = delivered.messages.single()
        assertEquals(MessageDeliveryState.DELIVERED_WAITING_VIEW, message.deliveryState)
        // Delivered is not the same as immortal: the lifetime clock keeps running from Send, so
        // the message still has a deadline, and it is the chosen lifetime from the ack moment.
        val lifetime = MessageLifetime.DEFAULT_LIFETIME_SECONDS * 1_000L
        assertEquals(5_000L + lifetime, message.deadlineElapsedMillis)
        assertTrue(delivered.outbound.isEmpty())
        assertEquals(1, ChatStateMachine.expire(delivered.messages, 5_000L + lifetime - 1).messages.size)
        assertTrue(ChatStateMachine.expire(delivered.messages, 5_000L + lifetime).messages.isEmpty())
    }

    @Test
    fun lateDeliveryAckAfterExpiryDoesNotResurrectMessage() {
        val sent = ChatStateMachine.send(emptyList(), "m-1", text, 0L).messages
        val lateAck = ChatStateMachine.receive(sent, DecryptedChatPayload.DeliveryAck("m-1"), 30_000L, false)
        assertEquals(MessageDeliveryState.SENDING_UNDELIVERED, lateAck.messages.single().deliveryState)
        assertTrue(ChatStateMachine.expire(lateAck.messages, 30_000L).messages.isEmpty())

        val afterRemoval = ChatStateMachine.receive(emptyList(), DecryptedChatPayload.DeliveryAck("m-1"), 31_000L, false)
        assertTrue(afterRemoval.messages.isEmpty())
    }

    @Test
    fun viewedAckDoesNotRestartSenderLifetime() {
        // The peer's ack carries a duration, but the sender's own copy decides: the message's
        // duration is the lifetime, not whatever number came back over the wire.
        val lifetime = MessageLifetime.DEFAULT_LIFETIME_SECONDS
        val sent = ChatStateMachine.send(emptyList(), "m-1", text, 0L).messages
        val delivered = ChatStateMachine.receive(sent, DecryptedChatPayload.DeliveryAck("m-1"), 1_000L, false).messages
        val viewed = ChatStateMachine.receive(delivered, DecryptedChatPayload.ViewedAck("m-1", 300), 40_000L, false)

        val message = viewed.messages.single()
        assertEquals(MessageDeliveryState.VIEWED_COUNTING_DOWN, message.deliveryState)
        assertEquals(1_000L + lifetime * 1_000L, message.deadlineElapsedMillis)

        // A second ack cannot extend the message's life.
        val repeated = ChatStateMachine.receive(viewed.messages, DecryptedChatPayload.ViewedAck("m-1", 300), 70_000L, false)
        assertEquals(1_000L + lifetime * 1_000L, repeated.messages.single().deadlineElapsedMillis)
        assertEquals(1, ChatStateMachine.expire(viewed.messages, 1_000L + lifetime * 1_000L - 1).messages.size)
        assertTrue(ChatStateMachine.expire(viewed.messages, 1_000L + lifetime * 1_000L).messages.isEmpty())
    }

    @Test
    fun incomingMessageWhileViewingAcknowledgesDeliveryAndViewAndStartsCountdown() {
        val payload = DecryptedChatPayload.ChatMessagePayload("r-1", 120, text)
        val received = ChatStateMachine.receive(emptyList(), payload, 2_000L, true)

        val message = received.messages.single()
        assertFalse(message.isFromLocalUser)
        assertEquals(MessageDeliveryState.VIEWED_COUNTING_DOWN, message.deliveryState)
        // The payload names no lifetime, so the default applies — and it is the lifetime, not the
        // 120 seconds the payload used to carry as a view timer.
        val lifetime = MessageLifetime.DEFAULT_LIFETIME_SECONDS
        assertEquals(2_000L + lifetime * 1_000L, message.deadlineElapsedMillis)
        assertEquals(
            listOf(DecryptedChatPayload.DeliveryAck("r-1"), DecryptedChatPayload.ViewedAck("r-1", lifetime.toInt())),
            received.outbound,
        )
    }

    @Test
    fun anUnopenedMessageStillExpiresOnItsLifetime() {
        // The lifetime clock runs from arrival, not from being opened. A message nobody ever opens
        // must not accumulate on either phone, whatever lifetime was chosen.
        //
        // The payload carries one lifetime. Its second argument is the legacy view-timer field, and
        // it must NOT be read as the lifetime: that was the bug that cut a seven-day message down
        // to five minutes. So this payload states a short 60 seconds explicitly, and 60 is what
        // both phones must use.
        val payload = DecryptedChatPayload.ChatMessagePayload("r-1", 60, picture, 60L)
        val received = ChatStateMachine.receive(emptyList(), payload, 0L, false)

        assertEquals(MessageDeliveryState.DELIVERED_WAITING_VIEW, received.messages.single().deliveryState)
        assertEquals(60_000L, received.messages.single().deadlineElapsedMillis)
        assertEquals(listOf(DecryptedChatPayload.DeliveryAck("r-1")), received.outbound)
        assertEquals(1, ChatStateMachine.expire(received.messages, 59_999L).messages.size)
        assertTrue(ChatStateMachine.expire(received.messages, 60_000L).messages.isEmpty())

        // Opening it does not restart the clock or extend it.
        val viewed = ChatStateMachine.recipientViewing(received.messages, 50_000L)
        assertEquals(MessageDeliveryState.VIEWED_COUNTING_DOWN, viewed.messages.single().deliveryState)
        assertEquals(60_000L, viewed.messages.single().deadlineElapsedMillis)
        assertEquals(listOf(DecryptedChatPayload.ViewedAck("r-1", 60)), viewed.outbound)
        assertTrue(ChatStateMachine.recipientViewing(viewed.messages, 51_000L).outbound.isEmpty())
        val late = ChatStateMachine.recipientViewing(received.messages, 500_000L)
        assertTrue(late.outbound.isEmpty())
        assertTrue(ChatStateMachine.expire(late.messages, 500_000L).messages.isEmpty())
    }

    @Test
    fun aLegacyViewTimerIsNeverTreatedAsTheLifetime() {
        // The exact owner report, pinned: a payload whose old view-timer field says 5 minutes but
        // which states no lifetime must get the default lifetime, never five minutes.
        val legacy = DecryptedChatPayload.ChatMessagePayload("r-9", 300, text)
        val received = ChatStateMachine.receive(emptyList(), legacy, 0L, false)
        // Both sides plain Long: assertEquals(Long, Long?, String) has no matching overload.
        assertEquals(
            MessageLifetime.DEFAULT_LIFETIME_SECONDS * 1_000L,
            received.messages.single().deadlineElapsedMillis ?: -1L,
        )
    }

    @Test
    fun aMessageCarriesTheChosenLifetimeRatherThanASliderValue() {
        // There is no 60–300 second clamp any more: the lifetime is the timer. These two calls pass
        // no lifetime, so they get the default, not a slider value.
        val default = ChatStateMachine.send(emptyList(), "a", text, 0L).messages.single()
        assertEquals(MessageLifetime.DEFAULT_LIFETIME_SECONDS, default.configuredViewSeconds.toLong())

        // An incoming payload that claims a lifetime is honoured, not clamped into a slider range.
        val received = ChatStateMachine.receive(
            emptyList(),
            DecryptedChatPayload.ChatMessagePayload("c", 1, text, MessageLifetime.DEFAULT_LIFETIME_SECONDS),
            0L,
            true,
        )
        assertEquals(MessageLifetime.DEFAULT_LIFETIME_SECONDS,
            received.messages.single().configuredViewSeconds.toLong())
    }

    @Test
    fun aChosenLifetimeGovernsAndTheViewSliderDoesNotOverrideIt() {
        // The owner's report: "after end chat, come back, all messages gone — I think it's still
        // using 300 seconds but I clicked 7 days." A message sent with a seven-day lifetime was
        // being given a five-minute countdown as soon as it was viewed.
        val sevenDays = MessageLifetime.DAYS.last() * 86_400L
        val sent = ChatStateMachine.send(emptyList(), "m-1", text, 0L, lifetimeSeconds = sevenDays)
        val message = sent.messages.single()

        assertEquals(sevenDays, message.configuredViewSeconds.toLong())
        assertEquals(
            listOf(DecryptedChatPayload.ChatMessagePayload("m-1", sevenDays.toInt(), text, sevenDays)),
            sent.outbound,
        )

        // Delivered, then viewed much later: it must still have days left, not five minutes.
        val delivered = ChatStateMachine.receive(sent.messages, DecryptedChatPayload.DeliveryAck("m-1"), 1_000L, false)
        val viewed = ChatStateMachine.receive(delivered.messages, DecryptedChatPayload.ViewedAck("m-1", 300), 60_000L, false)
        val deadline = viewed.messages.single().deadlineElapsedMillis!!
        assertEquals(1_000L + sevenDays * 1_000L, deadline)

        // Five minutes after being viewed it is still there, which is the whole point.
        assertEquals(1, ChatStateMachine.expire(viewed.messages, 60_000L + 300_000L).messages.size)
        assertTrue(ChatStateMachine.expire(viewed.messages, deadline).messages.isEmpty())
    }

    @Test
    fun expiredDuplicateAndLateViewedAckCannotRestartLifetime() {
        val incoming = DecryptedChatPayload.ChatMessagePayload("r", 60, text, 60L)
        val received = ChatStateMachine.receive(emptyList(), incoming, 0L, false)
        assertTrue(ChatStateMachine.receive(received.messages, incoming, 60_000L, false).outbound.isEmpty())
        val sent = ChatStateMachine.send(emptyList(), "s", text, 0L, 60L, true)
        val delivered = ChatStateMachine.receive(sent.messages, DecryptedChatPayload.DeliveryAck("s"), 1_000L, false)
        val late = ChatStateMachine.receive(delivered.messages, DecryptedChatPayload.ViewedAck("s", 60), 61_000L, false)
        assertEquals(delivered.messages, late.messages)
        assertTrue(ChatStateMachine.expire(late.messages, 61_000L).messages.isEmpty())
    }

    @Test
    fun anUnopenedLongLivedMessageStillExpiresOnItsLifetime() {
        val sevenDays = MessageLifetime.DAYS.last() * 86_400L
        val payload = DecryptedChatPayload.ChatMessagePayload("r-1", 300, text, lifetimeSeconds = sevenDays)
        val received = ChatStateMachine.receive(emptyList(), payload, 0L, false)

        // Nobody opened it, but a seven-day message must not sit there forever.
        assertEquals(sevenDays * 1_000L, received.messages.single().deadlineElapsedMillis)
        assertEquals(1, ChatStateMachine.expire(received.messages, sevenDays * 1_000L - 1).messages.size)
        assertTrue(ChatStateMachine.expire(received.messages, sevenDays * 1_000L).messages.isEmpty())
    }

    @Test
    fun prematurePeerPurgeCannotEraseUnreadOrQueuedMessages() {
        val queued = ChatStateMachine.send(emptyList(), "m-1", text, 0L, 604_800L, true).messages
        val payload = DecryptedChatPayload.ChatMessagePayload("r-1", 60, text, 604_800L)
        val received = ChatStateMachine.receive(queued, payload, 1_000L, false).messages
        assertEquals(received, ChatStateMachine.receive(received, DecryptedChatPayload.PurgeNowSync("r-1"), 301_000L, false).messages)
        assertEquals(received, ChatStateMachine.receive(received, DecryptedChatPayload.PurgeNowSync("m-1"), 999_999_999L, false).messages)
        val due = ChatStateMachine.receive(received, DecryptedChatPayload.PurgeNowSync("r-1"), 604_801_000L, false)
        assertEquals(listOf("m-1"), due.messages.map { it.id })
        assertTrue(due.outbound.isEmpty())
    }

    @Test
    fun duplicateAndInvalidIncomingPayloadsAreIgnored() {
        val first = ChatStateMachine.receive(emptyList(), DecryptedChatPayload.ChatMessagePayload("r-1", 60, text), 0L, false)
        val duplicate = ChatStateMachine.receive(
            first.messages,
            DecryptedChatPayload.ChatMessagePayload("r-1", 300, picture),
            10L,
            true,
        )
        assertEquals(first.messages, duplicate.messages)
        assertTrue(duplicate.outbound.isEmpty())

        val invalidPayloads = listOf(
            DecryptedChatPayload.ChatMessagePayload("bad id!", 60, text),
            DecryptedChatPayload.ChatMessagePayload("r-2", 60, MessageContent(listOf(InlineSegment.EnglishText("\u202Eevil")))),
            DecryptedChatPayload.ChatMessagePayload(
                "r-3",
                60,
                MessageContent(fullPictureStrokes = listOf(VectorStroke(listOf(NormalizedPoint(1.5f, 0f)), 0.03f))),
            ),
            DecryptedChatPayload.ChatMessagePayload("r-4", 60, MessageContent()),
            DecryptedChatPayload.DeliveryAck(""),
        )
        invalidPayloads.forEach { payload ->
            val result = ChatStateMachine.receive(first.messages, payload, 20L, true)
            assertEquals(first.messages, result.messages)
            assertTrue(result.outbound.isEmpty())
        }
    }

    @Test
    fun acknowledgementsForRemoteOrUnknownMessagesAreIgnored() {
        val remote = ChatStateMachine.receive(emptyList(), DecryptedChatPayload.ChatMessagePayload("r-1", 60, text), 0L, false).messages

        val forgedDelivery = ChatStateMachine.receive(remote, DecryptedChatPayload.DeliveryAck("r-1"), 1L, false)
        assertEquals(remote, forgedDelivery.messages)
        val forgedView = ChatStateMachine.receive(remote, DecryptedChatPayload.ViewedAck("r-1", 60), 1L, false)
        assertEquals(remote, forgedView.messages)
        val unknown = ChatStateMachine.receive(remote, DecryptedChatPayload.ViewedAck("nope", 60), 1L, false)
        assertEquals(remote, unknown.messages)
    }

    @Test
    fun sendRejectsInvalidContentWithoutQueueing() {
        val empty = ChatStateMachine.send(emptyList(), "m-1", MessageContent(), 0L)
        assertTrue(empty.messages.isEmpty())
        assertTrue(empty.outbound.isEmpty())

        val both = MessageContent(text.inlineSegments, picture.fullPictureStrokes)
        assertTrue(ChatStateMachine.send(emptyList(), "m-2", both, 0L).outbound.isEmpty())

        val existing = ChatStateMachine.send(emptyList(), "m-3", text, 0L).messages
        val sameId = ChatStateMachine.send(existing, "m-3", picture, 1L)
        assertEquals(existing, sameId.messages)
        assertTrue(sameId.outbound.isEmpty())
    }

    @Test
    fun memoryIsBoundedToNewestMessages() {
        var messages = emptyList<EphemeralMessage>()
        repeat(MAX_MESSAGES_IN_MEMORY + 5) { index ->
            messages = ChatStateMachine.send(messages, "m-$index", text, index.toLong()).messages
        }
        assertEquals(MAX_MESSAGES_IN_MEMORY, messages.size)
        assertEquals("m-5", messages.first().id)
        assertEquals("m-${MAX_MESSAGES_IN_MEMORY + 4}", messages.last().id)
    }

    @Test
    fun incomingTrafficNeverEvictsQueuedMessagesAndWithholdsAckWhenFull() {
        val queued = (0 until MAX_MESSAGES_IN_MEMORY).map { index ->
            ChatStateMachine.send(emptyList(), "q-$index", text, 0, 86_400L, true).messages.single()
        }
        val incoming = DecryptedChatPayload.ChatMessagePayload("in-1", 86_400, text, 86_400L)
        val refused = ChatStateMachine.receive(queued, incoming, 1, false)
        assertEquals(queued, refused.messages)
        assertTrue(refused.outbound.isEmpty())
        val rejectedSend = ChatStateMachine.send(queued, "q-new", text, 1, 86_400L, true)
        assertEquals(queued, rejectedSend.messages)
        assertTrue(rejectedSend.outbound.isEmpty())
    }

    @Test
    fun incomingCanReplaceOldHistoryButNeverWaitingQueue() {
        val queued = ChatStateMachine.send(emptyList(), "q-1", text, 0, 86_400L, true).messages.single()
        val history = (0 until MAX_MESSAGES_IN_MEMORY - 1).map { index ->
            ChatStateMachine.send(emptyList(), "h-$index", text, 0).messages.single()
        }
        val incoming = DecryptedChatPayload.ChatMessagePayload("in-1", 86_400, text, 86_400L)
        val transition = ChatStateMachine.receive(listOf(queued) + history, incoming, 1, false)
        assertEquals(MAX_MESSAGES_IN_MEMORY, transition.messages.size)
        assertTrue(transition.messages.any { it.id == queued.id })
        assertFalse(transition.messages.any { it.id == "h-0" })
        assertTrue(transition.messages.any { it.id == "in-1" })
        assertEquals(listOf(DecryptedChatPayload.DeliveryAck("in-1")), transition.outbound)
    }

    @Test
    fun restoringAnOversizedQueueNeverDropsWaitingMessages() {
        val queued = (0 until MAX_MESSAGES_IN_MEMORY + 3).map { index ->
            ChatStateMachine.send(emptyList(), "q-$index", text, 0, 86_400L, true).messages.single()
        }
        val oldHistory = ChatStateMachine.send(emptyList(), "h-1", text, 0).messages.single()
        val restored = ChatStateMachine.boundRestored(listOf(oldHistory) + queued)
        assertEquals(queued, restored)
        assertTrue(ChatStateMachine.receive(restored,
            DecryptedChatPayload.ChatMessagePayload("new-1", 86_400, text, 86_400L), 1, false).outbound.isEmpty())
    }

    @Test
    fun remainingSecondsRoundsUpAndNeverGoesNegative() {
        assertEquals(30, ChatTimerPolicy.remainingSeconds(0L, 30_000L))
        assertEquals(1, ChatTimerPolicy.remainingSeconds(29_001L, 30_000L))
        assertEquals(0, ChatTimerPolicy.remainingSeconds(30_000L, 30_000L))
        assertEquals(0, ChatTimerPolicy.remainingSeconds(31_000L, 30_000L))
    }

    @Test
    fun theShortViewTimerIsGone() {
        // The 60–300 s slider was removed at the owner's request; only the undelivered grace and
        // the message lifetime remain as timers.
        assertEquals(30_000L, UNDELIVERED_TTL_MILLIS)
        assertEquals(31_000L, ChatTimerPolicy.undeliveredDeadline(1_000L))
    }
}
