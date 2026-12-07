package com.rpideas.secretmessage.preview.chat

import com.rpideas.secretmessage.preview.model.DecryptedChatPayload
import com.rpideas.secretmessage.preview.model.EphemeralMessage
import com.rpideas.secretmessage.preview.model.MessageContent
import com.rpideas.secretmessage.preview.model.MessageDeliveryState
import com.rpideas.secretmessage.preview.model.PayloadValidator

/** Result of one state change: the new in-memory list and payloads to send once, best-effort. */
data class ChatTransition(
    val messages: List<EphemeralMessage>,
    val outbound: List<DecryptedChatPayload> = emptyList(),
    /**
     * One line per message that just disappeared, so the chat can explain the gap instead of
     * showing a message that silently vanishes. Never contains the removed text.
     */
    val notices: List<RemovalNotice> = emptyList(),
)

/** A removed message and the reason it went, for the placeholder line in the chat. */
data class RemovalNotice(val messageId: String, val text: String)

/**
 * Pure delivery/timer state machine adapted from the WhisperPad ChatViewModel.
 *
 * - A sent message starts a 30-second undelivered timer; only an authenticated DeliveryAck stops it.
 * - A delivered message uses the chosen lifetime from delivery/receipt; viewing never restarts it.
 * - Saved messages can be queued by the caller; expiry offers one best-effort purge request.
 *
 * Only payloads from an authenticated transport may be passed to [receive]. The preview has none.
 */
object ChatStateMachine {
    fun send(
        messages: List<EphemeralMessage>,
        messageId: String,
        content: MessageContent,
        nowElapsedMillis: Long,
        /**
         * The sender's chosen lifetime, or `0` when the caller has not chosen one. Zero means the
         * default lifetime, not "no lifetime": nothing in this app lives forever.
         */
        lifetimeSeconds: Long = 0L,
        /**
         * True when this message can be kept for a peer that is not reachable, because the chat has
         * a saved conversation to store it in. False keeps the old preview behaviour exactly.
         */
        queueWhenUndelivered: Boolean = false,
    ): ChatTransition {
        if (!PayloadValidator.isValidMessageId(messageId) || !PayloadValidator.isValidContent(content)) {
            return ChatTransition(messages)
        }
        if (messages.any { it.id == messageId }) return ChatTransition(messages)
        // One lifetime, and it is the one the person chose. There is no second shorter timer to
        // disagree with it any more.
        val lifetime = if (lifetimeSeconds > 0L) MessageLifetime.clampLifetime(lifetimeSeconds) else
            MessageLifetime.DEFAULT_LIFETIME_SECONDS
        val duration = MessageLifetime.onScreenSeconds(lifetime)
        val message = EphemeralMessage(
            id = messageId,
            isFromLocalUser = true,
            content = content,
            configuredViewSeconds = duration,
            deliveryState = if (queueWhenUndelivered) MessageDeliveryState.QUEUED_FOR_PEER
                else MessageDeliveryState.SENDING_UNDELIVERED,
            // A queued message has no clock yet: its lifetime starts when it reaches the other
            // phone. That is the point of queuing — the person is not charged for the wait.
            deadlineElapsedMillis = if (queueWhenUndelivered) null
                else ChatTimerPolicy.undeliveredDeadline(nowElapsedMillis),
        )
        val next = appendBounded(messages, message) ?: return ChatTransition(messages)
        val payload = DecryptedChatPayload.ChatMessagePayload(messageId, duration, content, lifetime)
        return ChatTransition(next, listOf(payload))
    }

    fun receive(
        messages: List<EphemeralMessage>,
        payload: DecryptedChatPayload,
        nowElapsedMillis: Long,
        recipientIsViewing: Boolean,
    ): ChatTransition {
        if (!PayloadValidator.isValidPayload(payload)) return ChatTransition(messages)
        return when (payload) {
            is DecryptedChatPayload.ChatMessagePayload ->
                receiveChat(messages, payload, nowElapsedMillis, recipientIsViewing)
            is DecryptedChatPayload.DeliveryAck ->
                ChatTransition(messages.map { markDelivered(it, payload.messageId, nowElapsedMillis) })
            is DecryptedChatPayload.ViewedAck ->
                ChatTransition(messages.map { startSenderCountdown(it, payload.messageId, nowElapsedMillis) })
            is DecryptedChatPayload.DeleteEverywhere -> {
                // The other person chose to remove it. Distinct from an expiry, and it carries no
                // confirmation request: once either side deletes, both sides drop it.
                val gone = messages.firstOrNull { it.id == payload.messageId }
                ChatTransition(
                    messages = messages.filterNot { it.id == payload.messageId },
                    notices = if (gone == null) emptyList() else listOf(
                        RemovalNotice(gone.id,
                            RemovedNotice.text(RemovedNotice.Reason.REMOVED_BY_OTHER, gone.isFromLocalUser))),
                )
            }
            is DecryptedChatPayload.PurgeNowSync -> {
                // An older peer may use a shorter timer. A purge is not a user deletion: never
                // let it override this copy's selected lifetime or delete an undelivered queue.
                val gone = messages.firstOrNull { it.id == payload.messageId &&
                    ChatTimerPolicy.isExpired(nowElapsedMillis, it.deadlineElapsedMillis) }
                ChatTransition(
                    messages = if (gone == null) messages else messages.filterNot { it.id == gone.id },
                    notices = if (gone == null) emptyList() else listOf(
                        RemovalNotice(gone.id,
                            RemovedNotice.text(RemovedNotice.Reason.REMOVED_BY_OTHER, gone.isFromLocalUser))),
                )
            }
        }
    }

    /** The recipient is looking at the chat: start countdowns for delivered messages and acknowledge views. */
    fun recipientViewing(messages: List<EphemeralMessage>, nowElapsedMillis: Long): ChatTransition {
        val outbound = mutableListOf<DecryptedChatPayload>()
        val updated = messages.map { message ->
            if (!message.isFromLocalUser && message.deliveryState == MessageDeliveryState.DELIVERED_WAITING_VIEW &&
                !ChatTimerPolicy.isExpired(nowElapsedMillis, message.deadlineElapsedMillis)) {
                // The ack's duration field is a 16-bit value on the wire, so it is clipped here
                // rather than wrapped. Sending the raw seconds for a seven-day message made the ack
                // claim 18 hours. The sender ignores this value — its own copy decides the deadline
                // — so clipping changes nothing but the honesty of the field.
                outbound.add(DecryptedChatPayload.ViewedAck(message.id, message.configuredViewSeconds.coerceIn(0, 0xFFFF)))
                message.copy(
                    deliveryState = MessageDeliveryState.VIEWED_COUNTING_DOWN,
                    // Viewing is not a new lifetime. Preserve the deadline from receipt; older
                    // history without one gets a bounded fallback rather than living forever.
                    deadlineElapsedMillis = message.deadlineElapsedMillis
                        ?: nowElapsedMillis + message.configuredViewSeconds * 1_000L,
                )
            } else {
                message
            }
        }
        return ChatTransition(updated, outbound)
    }

    /**
     * Remove expired messages. Each removal offers one purge request so a peer that holds a copy
     * can drop it too; if the transport is unavailable the request is simply lost, never queued.
     */
    fun expire(messages: List<EphemeralMessage>, nowElapsedMillis: Long): ChatTransition {
        val expired = messages.filter { ChatTimerPolicy.isExpired(nowElapsedMillis, it.deadlineElapsedMillis) }
        if (expired.isEmpty()) return ChatTransition(messages)
        val expiredIds = expired.map { it.id }.toSet()
        return ChatTransition(
            messages = messages.filterNot { it.id in expiredIds },
            outbound = expired.map { DecryptedChatPayload.PurgeNowSync(it.id) },
            // A sender whose unread message timed out is told why, and a recipient who came back
            // late is told why the message they were shown a moment ago is gone.
            notices = expired.map { message ->
                val wasRead = message.deliveryState == MessageDeliveryState.VIEWED_COUNTING_DOWN
                RemovalNotice(message.id,
                    RemovedNotice.text(RemovedNotice.reasonFor(message.isFromLocalUser, wasRead, false),
                        message.isFromLocalUser))
            },
        )
    }

    private fun receiveChat(
        messages: List<EphemeralMessage>,
        payload: DecryptedChatPayload.ChatMessagePayload,
        nowElapsedMillis: Long,
        recipientIsViewing: Boolean,
    ): ChatTransition {
        val existing = messages.firstOrNull { it.id == payload.messageId }
        if (existing != null) {
            // A lost acknowledgement can cause a retry. Re-ack the exact same incoming content
            // without adding a duplicate or restarting its lifetime. Never ack a conflicting ID.
            return if (!existing.isFromLocalUser && existing.content == payload.content &&
                !ChatTimerPolicy.isExpired(nowElapsedMillis, existing.deadlineElapsedMillis)) {
                ChatTransition(messages, listOf(DecryptedChatPayload.DeliveryAck(payload.messageId)))
            } else ChatTransition(messages)
        }
        // The sender's lifetime governs here too, so both phones count the same duration. A payload
        // that states none (0) gets the default; it must not fall back to the old view-timer field,
        // which is what used to shorten a seven-day message to five minutes.
        val lifetime = if (payload.lifetimeSeconds > 0L) MessageLifetime.clampLifetime(payload.lifetimeSeconds)
        else MessageLifetime.DEFAULT_LIFETIME_SECONDS
        val duration = MessageLifetime.onScreenSeconds(lifetime)
        // The clock starts when the message arrives, not when it is opened: with 7 days there may
        // never be a viewing at all, and "seven days" has to mean seven days.
        val armed = nowElapsedMillis + lifetime * 1_000L
        val message = EphemeralMessage(
            id = payload.messageId,
            isFromLocalUser = false,
            content = payload.content,
            configuredViewSeconds = duration,
            deliveryState = if (recipientIsViewing) {
                MessageDeliveryState.VIEWED_COUNTING_DOWN
            } else {
                MessageDeliveryState.DELIVERED_WAITING_VIEW
            },
            deadlineElapsedMillis = if (recipientIsViewing) {
                nowElapsedMillis + duration * 1_000L
            } else {
                armed
            },
        )
        // Never acknowledge a new message that cannot be retained. In particular, an incoming
        // burst must not displace a local message waiting for the other phone.
        val next = appendBounded(messages, message) ?: return ChatTransition(messages)
        val outbound = mutableListOf<DecryptedChatPayload>(DecryptedChatPayload.DeliveryAck(payload.messageId))
        if (recipientIsViewing) outbound.add(DecryptedChatPayload.ViewedAck(payload.messageId, duration))
        return ChatTransition(next, outbound)
    }

    private fun markDelivered(message: EphemeralMessage, messageId: String, nowElapsedMillis: Long): EphemeralMessage {
        val waitingQueued = message.deliveryState == MessageDeliveryState.QUEUED_FOR_PEER
        val stillWaiting = message.id == messageId &&
            message.isFromLocalUser &&
            (waitingQueued || message.deliveryState == MessageDeliveryState.SENDING_UNDELIVERED) &&
            (waitingQueued || !ChatTimerPolicy.isExpired(nowElapsedMillis, message.deadlineElapsedMillis))
        return if (stillWaiting) {
            // The lifetime clock runs from Send, so delivering the message must not clear it —
            // clearing it here is what made a long-lived message never expire at all.
            message.copy(
                deliveryState = MessageDeliveryState.DELIVERED_WAITING_VIEW,
                deadlineElapsedMillis = nowElapsedMillis + message.configuredViewSeconds * 1_000L,
            )
        } else {
            message
        }
    }

    private fun startSenderCountdown(message: EphemeralMessage, messageId: String, nowElapsedMillis: Long): EphemeralMessage {
        if (message.id != messageId || !message.isFromLocalUser) return message
        val awaitingView = (message.deliveryState == MessageDeliveryState.DELIVERED_WAITING_VIEW ||
            message.deliveryState == MessageDeliveryState.SENDING_UNDELIVERED) &&
            !ChatTimerPolicy.isExpired(nowElapsedMillis, message.deadlineElapsedMillis)
        if (!awaitingView) return message
        // The message's own duration governs; the peer's echo cannot extend or shorten it. That
        // duration is the chosen lifetime, which for a long-lived message is far past 300 seconds —
        // clamping it to the slider's range is what made a 7-day message die after five minutes.
        return message.copy(
            deliveryState = MessageDeliveryState.VIEWED_COUNTING_DOWN,
            // If delivery was already acknowledged, viewing must not restart its clock. A legacy
            // unacknowledged message gets its lifetime here because viewing proves receipt.
            deadlineElapsedMillis = if (message.deliveryState == MessageDeliveryState.DELIVERED_WAITING_VIEW)
                message.deadlineElapsedMillis ?: nowElapsedMillis + message.configuredViewSeconds * 1_000L
            else nowElapsedMillis + message.configuredViewSeconds * 1_000L,
        )
    }

    /** Restore all waiting local messages, even if an older version saved more than today's cap. */
    fun boundRestored(messages: List<EphemeralMessage>): List<EphemeralMessage> {
        val queuedCount = messages.count { ChatTimerPolicy.isQueued(it.isFromLocalUser, it.deliveryState) }
        val historySlots = (MAX_MESSAGES_IN_MEMORY - queuedCount).coerceAtLeast(0)
        val historyToKeep = messages.indices.filterNot { index ->
            val item = messages[index]
            ChatTimerPolicy.isQueued(item.isFromLocalUser, item.deliveryState)
        }.takeLast(historySlots).toSet()
        return messages.filterIndexed { index, item ->
            ChatTimerPolicy.isQueued(item.isFromLocalUser, item.deliveryState) || index in historyToKeep
        }
    }

    /** Make room using old nonqueued history only; refuse rather than lose a waiting message. */
    private fun appendBounded(messages: List<EphemeralMessage>, message: EphemeralMessage): List<EphemeralMessage>? {
        val result = boundRestored(messages + message)
        return if (result.any { it.id == message.id } && result.size <= MAX_MESSAGES_IN_MEMORY) result else null
    }
}
