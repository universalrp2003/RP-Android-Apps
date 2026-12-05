package com.rpideas.secretmessage.preview.chat

/** An unacknowledged sender copy is removed 30 seconds after Send. There is no offline queue. */
const val UNDELIVERED_TTL_MILLIS = 30_000L

/** The recipient-view countdown is user-selected from 60 to 300 seconds and cannot be turned off. */
const val MIN_VIEW_SECONDS = 60
const val MAX_VIEW_SECONDS = 300
const val DEFAULT_VIEW_SECONDS = 60
const val VIEW_SECONDS_STEP = 30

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
    fun clampViewSeconds(seconds: Int): Int = seconds.coerceIn(MIN_VIEW_SECONDS, MAX_VIEW_SECONDS)

    /** Clamp, then snap to the 30-second steps offered by the settings slider. */
    fun snapViewSeconds(seconds: Int): Int {
        val clamped = clampViewSeconds(seconds)
        val steps = (clamped - MIN_VIEW_SECONDS + VIEW_SECONDS_STEP / 2) / VIEW_SECONDS_STEP
        return clampViewSeconds(MIN_VIEW_SECONDS + steps * VIEW_SECONDS_STEP)
    }

    fun undeliveredDeadline(sentAtElapsedMillis: Long): Long = sentAtElapsedMillis + UNDELIVERED_TTL_MILLIS

    /*
     * There is deliberately no `viewDeadline` helper any more. It added the view countdown to the
     * moment of viewing, which looked harmless and was the whole bug: it clamped to 300 seconds, so
     * every long-lived message was cut down to five minutes as soon as anybody looked at it. A
     * deadline is now the message's own duration, added once, in ChatStateMachine.
     */

    fun isExpired(nowElapsedMillis: Long, deadlineElapsedMillis: Long?): Boolean =
        deadlineElapsedMillis != null && nowElapsedMillis >= deadlineElapsedMillis

    fun remainingSeconds(nowElapsedMillis: Long, deadlineElapsedMillis: Long): Int {
        val remainingMillis = (deadlineElapsedMillis - nowElapsedMillis).coerceAtLeast(0L)
        return ((remainingMillis + 999L) / 1_000L).toInt()
    }
}
