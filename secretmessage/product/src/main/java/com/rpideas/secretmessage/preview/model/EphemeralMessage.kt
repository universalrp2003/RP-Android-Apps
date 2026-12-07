package com.rpideas.secretmessage.preview.model

/*
 * WhisperPad product data models adapted for the Secret Message preview.
 *
 * Coordinates are normalized to 0.0..1.0 so strokes render at any size. Nothing here is persisted:
 * messages exist only in memory and are removed by the timer rules in ChatStateMachine.
 */

/** A point on a drawing surface, normalized to 0.0..1.0 on both axes. */
data class NormalizedPoint(
    val x: Float,
    val y: Float,
)

/**
 * One continuous pen stroke. [widthFraction] is the line width relative to the height of the
 * surface it was drawn on, so a letter keeps its proportions when shown smaller or larger.
 */
data class VectorStroke(
    val points: List<NormalizedPoint>,
    val widthFraction: Float,
)

/** An item in a composed message: typed English text or a hand-drawn glyph in any script. */
sealed class InlineSegment {
    data class EnglishText(val text: String) : InlineSegment()

    /** Strokes drawn on the square letter pad and shown inline at [displayHeightDp]. */
    data class DrawnGlyph(
        val strokes: List<VectorStroke>,
        val displayHeightDp: Float,
    ) : InlineSegment()
}

/** A message is either inline text/glyph segments or one standalone picture, never both. */
data class MessageContent(
    val inlineSegments: List<InlineSegment> = emptyList(),
    val fullPictureStrokes: List<VectorStroke> = emptyList(),
)

/**
 * Application payloads that a future authenticated MLS transport would carry inside MLS
 * application messages. Timers use relative durations only: no wall-clock timestamps are sent.
 */
sealed class DecryptedChatPayload {
    abstract val messageId: String

    data class ChatMessagePayload(
        override val messageId: String,
        val viewDurationSeconds: Int,
        val content: MessageContent,
        /**
         * How long the message lives on both phones, in seconds, chosen by the sender.
         *
         * `0` means the sender stated no lifetime, and the default lifetime then applies. It is
         * deliberately *not* defaulted to [viewDurationSeconds]: that field is the old five-minute
         * view timer, and letting it stand in as the lifetime is exactly the bug the owner reported
         * — a message sent with 7 days was given a five-minute countdown. There is one lifetime in
         * this app, and an unstated lifetime is the default, never the slider's value.
         */
        val lifetimeSeconds: Long = 0L,
    ) : DecryptedChatPayload()

    data class DeliveryAck(
        override val messageId: String,
    ) : DecryptedChatPayload()

    data class ViewedAck(
        override val messageId: String,
        val enforcedDurationSeconds: Int,
    ) : DecryptedChatPayload()

    /**
     * "Remove this everywhere." Sent when either person deletes a message explicitly, as opposed to
     * [PurgeNowSync], which carries an expiry. They are separate payloads because they are separate
     * events: one happened because a clock ran out, the other because somebody chose it, and the
     * chat must be able to say which.
     */
    data class DeleteEverywhere(
        override val messageId: String,
        /**
         * Stored voice-note and file keys that arrived with this message, so the other phone
         * deletes those too. The owner's rule is that text, voice and file go together — deleting
         * only the text would leave a voice note with nothing to belong to.
         */
        val assetKeys: List<String> = emptyList(),
        /** True when this is the receiver confirming it has finished deleting. */
        val confirmed: Boolean = false,
    ) : DecryptedChatPayload()

    data class PurgeNowSync(
        override val messageId: String,
    ) : DecryptedChatPayload()
}

enum class MessageDeliveryState {
    /** Sender copy waiting for an authenticated delivery acknowledgement; removed after 30 seconds. */
    SENDING_UNDELIVERED,

    /** Delivered (or received) and waiting for the recipient to view it. */
    DELIVERED_WAITING_VIEW,

    /** Viewed by the recipient; the lifetime countdown is running on both phones. */
    VIEWED_COUNTING_DOWN,

    /**
     * Kept on this phone because the other phone is offline, and it will be sent by itself when
     * that phone comes back.
     *
     * There used to be no such state: an unacknowledged copy was deleted after 30 seconds, so a
     * message typed while the other phone was away simply disappeared. The owner asked for the
     * opposite — "offline user chat must open and send ... needs to be stored this device chat
     * then wait if another user came online to sync the message both chat and deliver".
     *
     * A queued message has **no deadline**: its lifetime starts when it is actually delivered,
     * because a lifetime that runs while nobody can read the message would be a lie. It is stored
     * encrypted on this phone like any other message. A full queue refuses new messages rather
     * than dropping a waiting one; only an explicit delete removes it before delivery.
     */
    QUEUED_FOR_PEER,
}

/** UI representation; Phone to Phone may persist it in an encrypted conversation record. */
data class EphemeralMessage(
    val id: String,
    val isFromLocalUser: Boolean,
    val content: MessageContent,
    val configuredViewSeconds: Int,
    val deliveryState: MessageDeliveryState,
    /** Elapsed-realtime deadline in milliseconds, or null while waiting to be viewed. */
    val deadlineElapsedMillis: Long?,
    /** Exact verified peer at creation; absent for history written by older formats. */
    val peerPin: String? = null,
    /** Local first-observed wall time; separate from the delivery/expiry clock. */
    val timelineMillis: Long? = null,
)
