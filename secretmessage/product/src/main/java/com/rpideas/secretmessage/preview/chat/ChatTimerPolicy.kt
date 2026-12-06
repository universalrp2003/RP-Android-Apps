package com.rpideas.secretmessage.preview.chat

import com.rpideas.secretmessage.preview.model.MessageDeliveryState

/** Legacy online unacknowledged copies expire after 30 seconds; queued offline copies do not. */
const val UNDELIVERED_TTL_MILLIS = 30_000L

/*
 * The 60–300 second "recipient view timer" is gone. It was the old Secret Message behaviour: a
 * countdown that started when the other person looked at a message. Phone to Phone keeps a message
 * for one lifetime the person chooses ([MessageLifetime]), and having two timers meant the shorter
 * one silently won. Removing the slider removed the conflict the owner reported.
 */

/**
 * Upper bound on messages on screen at once; the oldest are removed first.
 *
 * This was 40, which also capped what a saved conversation could ever be — a chat left for a week
 * quietly forgot everything before the last forty messages. A lifetime setting is a promise about
 * the conversation, not about the last forty lines of it. The store already caps a conversation at
 * `MessageStoreFormat.MAX_RECORD_BYTES` and refuses more, so this can be generous.
 */
const val MAX_MESSAGES_IN_MEMORY = 500

/** All times are Android elapsed-realtime milliseconds, never the wall clock. */
object ChatTimerPolicy {
    fun undeliveredDeadline(sentAtElapsedMillis: Long): Long = sentAtElapsedMillis + UNDELIVERED_TTL_MILLIS

    /*
     * There is deliberately no `viewDeadline` helper any more. It added the view countdown to the
     * moment of viewing, which looked harmless and was the whole bug: it clamped to 300 seconds, so
     * every long-lived message was cut down to five minutes as soon as anybody looked at it. A
     * deadline is now the message's own duration, added once, in ChatStateMachine.
     */

    fun isExpired(nowElapsedMillis: Long, deadlineElapsedMillis: Long?): Boolean =
        deadlineElapsedMillis != null && nowElapsedMillis >= deadlineElapsedMillis

    /**
     * Whether this message is waiting for a phone that is away. Such a message has no deadline and
     * must never be swept: it is the whole promise of the offline queue.
     */
    fun isQueued(isFromLocalUser: Boolean, deliveryState: MessageDeliveryState): Boolean =
        isFromLocalUser && deliveryState == MessageDeliveryState.QUEUED_FOR_PEER

    fun remainingSeconds(nowElapsedMillis: Long, deadlineElapsedMillis: Long): Int {
        val remainingMillis = (deadlineElapsedMillis - nowElapsedMillis).coerceAtLeast(0L)
        return ((remainingMillis + 999L) / 1_000L).toInt()
    }
}
