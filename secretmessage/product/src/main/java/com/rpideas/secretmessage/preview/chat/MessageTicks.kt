package com.rpideas.secretmessage.preview.chat

import com.rpideas.secretmessage.preview.model.EphemeralMessage
import com.rpideas.secretmessage.preview.model.MessageDeliveryState

/**
 * WhatsApp-style delivery ticks, derived from the delivery state the state machine already keeps.
 *
 * The mapping is deliberately conservative, because a tick is a promise to the sender:
 *
 *   - **one tick**  — the message left this phone but the other phone has not confirmed receipt;
 *   - **two ticks** — the other phone confirmed it received the message (an authenticated
 *     `DeliveryAck`, which cannot be forged by the relay);
 *   - **two blue ticks** — the other person actually opened the chat and the message counted as read
 *     (an authenticated `ViewedAck`).
 *
 * There is no "sent to the server" tick between them, because there is no server holding messages:
 * the relay forwards bytes and keeps nothing. One tick therefore means "not yet acknowledged by that
 * phone". Do not promote one tick to two on a local timer; only the ack may do that.
 *
 * A message from the other person never shows ticks on this phone; the ticks describe *your* copy.
 */
internal object MessageTicks {
    enum class Kind {
        /** The other phone has not confirmed receipt. */
        SENT,

        /** The other phone confirmed receipt. */
        DELIVERED,

        /** The other person opened the chat; this message counted as read. */
        READ,

        /** A message the other person sent; no ticks are drawn. */
        INCOMING,
    }

    fun kind(message: EphemeralMessage): Kind = when {
        !message.isFromLocalUser -> Kind.INCOMING
        // Queued and in-flight both show one tick: nothing has been acknowledged yet.
        message.deliveryState == MessageDeliveryState.SENDING_UNDELIVERED ||
            message.deliveryState == MessageDeliveryState.QUEUED_FOR_PEER -> Kind.SENT
        message.deliveryState == MessageDeliveryState.DELIVERED_WAITING_VIEW -> Kind.DELIVERED
        message.deliveryState == MessageDeliveryState.VIEWED_COUNTING_DOWN -> Kind.READ
        else -> Kind.SENT
    }

    /** Plain words for the same fact, for the accessibility label and the copied report. */
    fun describe(kind: Kind): String = when (kind) {
        Kind.SENT -> "Sent, not yet received by the other phone"
        Kind.DELIVERED -> "Received by the other phone"
        Kind.READ -> "Read by the other person"
        Kind.INCOMING -> "Received"
    }

    /** Short words for a status line, so text and ticks can never disagree. */
    fun shortLabel(kind: Kind): String = when (kind) {
        Kind.SENT -> "Sent"
        Kind.DELIVERED -> "Delivered"
        Kind.READ -> "Read"
        Kind.INCOMING -> ""
    }
}
