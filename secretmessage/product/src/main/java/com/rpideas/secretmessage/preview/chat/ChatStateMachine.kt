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
 * - The 60–300 second countdown starts only when the recipient views a delivered message.
 * - Nothing is queued or retried; expired items are removed and a purge request is offered once.
 *
 * Only payloads from an authenticated transport may be passed to [receive]. The preview has none.
 */
object ChatStateMachine {
    fun send(
        messages: List<EphemeralMessage>,
        messageId: String,
        content: MessageContent,
        viewSeconds: Int,
        nowElapsedMillis: Long,
        /**
         * The sender's chosen lifetime. Defaulted to the short countdown so existing callers and
         * tests keep their exact behaviour; the app passes the person's real choice.
         */
        lifetimeSeconds: Long = viewSeconds.toLong(),
    ): ChatTransition {
        if (!PayloadValidator.isValidMessageId(messageId) || !PayloadValidator.isValidContent(content)) {
            return ChatTransition(messages)
        }
        if (messages.any { it.id == messageId }) return ChatTransition(messages)
        val duration = ChatTimerPolicy.clampViewSeconds(viewSeconds)
        val message = EphemeralMessage(
            id = messageId,
            isFromLocalUser = true,
            content = content,
            configuredViewSeconds = duration,
            deliveryState = MessageDeliveryState.SENDING_UNDELIVERED,
            deadlineElapsedMillis = ChatTimerPolicy.undeliveredDeadline(nowElapsedMillis),
        )
        val lifetime = MessageLifetime.clampLifetime(lifetimeSeconds)
        val payload = DecryptedChatPayload.ChatMessagePayload(messageId, duration, content, lifetime)
        return ChatTransition(bounded(messages + message), listOf(payload))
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
                // The time ran out. Say so, rather than leaving a silent gap.
                val gone = messages.firstOrNull { it.id == payload.messageId }
                ChatTransition(
                    messages = messages.filterNot { it.id == payload.messageId },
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
            if (!message.isFromLocalUser && message.deliveryState == MessageDeliveryState.DELIVERED_WAITING_VIEW) {
                outbound.add(DecryptedChatPayload.ViewedAck(message.id, message.configuredViewSeconds))
                message.copy(
                    deliveryState = MessageDeliveryState.VIEWED_COUNTING_DOWN,
                    deadlineElapsedMillis = ChatTimerPolicy.viewDeadline(nowElapsedMillis, message.configuredViewSeconds),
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
        if (messages.any { it.id == payload.messageId }) return ChatTransition(messages)
        val duration = ChatTimerPolicy.clampViewSeconds(payload.viewDurationSeconds)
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
                ChatTimerPolicy.viewDeadline(nowElapsedMillis, duration)
            } else {
                null
            },
        )
        val outbound = mutableListOf<DecryptedChatPayload>(DecryptedChatPayload.DeliveryAck(payload.messageId))
        if (recipientIsViewing) outbound.add(DecryptedChatPayload.ViewedAck(payload.messageId, duration))
        // Both phones must use the sender's lifetime, so it travels with the message. An unopened
        // message gets its deadline from the moment it arrives, not from when it is opened: with a
        // long lifetime the person may never open it, and "expires after 5 minutes" has to mean it.
        val deadline = if (recipientIsViewing) {
            ChatTimerPolicy.viewDeadline(nowElapsedMillis, duration)
        } else if (payload.lifetimeSeconds > ChatTimerPolicy.MAX_VIEW_SECONDS.toLong()) {
            nowElapsedMillis + payload.lifetimeSeconds * 1_000L
        } else {
            null
        }
        return ChatTransition(bounded(messages + message), outbound)
    }

    private fun markDelivered(message: EphemeralMessage, messageId: String, nowElapsedMillis: Long): EphemeralMessage {
        val stillWaiting = message.id == messageId &&
            message.isFromLocalUser &&
            message.deliveryState == MessageDeliveryState.SENDING_UNDELIVERED &&
            !ChatTimerPolicy.isExpired(nowElapsedMillis, message.deadlineElapsedMillis)
        return if (stillWaiting) {
            message.copy(deliveryState = MessageDeliveryState.DELIVERED_WAITING_VIEW, deadlineElapsedMillis = null)
        } else {
            message
        }
    }

    private fun startSenderCountdown(message: EphemeralMessage, messageId: String, nowElapsedMillis: Long): EphemeralMessage {
        if (message.id != messageId || !message.isFromLocalUser) return message
        val awaitingView = message.deliveryState == MessageDeliveryState.DELIVERED_WAITING_VIEW ||
            (
                message.deliveryState == MessageDeliveryState.SENDING_UNDELIVERED &&
                    !ChatTimerPolicy.isExpired(nowElapsedMillis, message.deadlineElapsedMillis)
                )
        if (!awaitingView) return message
        // The sender's own configured duration governs; the peer's echo cannot extend it.
        return message.copy(
            deliveryState = MessageDeliveryState.VIEWED_COUNTING_DOWN,
            deadlineElapsedMillis = ChatTimerPolicy.viewDeadline(nowElapsedMillis, message.configuredViewSeconds),
        )
    }

    private fun bounded(messages: List<EphemeralMessage>): List<EphemeralMessage> =
        if (messages.size <= MAX_MESSAGES_IN_MEMORY) messages else messages.takeLast(MAX_MESSAGES_IN_MEMORY)
}
