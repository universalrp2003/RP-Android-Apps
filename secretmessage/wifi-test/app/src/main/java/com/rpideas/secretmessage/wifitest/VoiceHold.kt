package com.rpideas.secretmessage.wifitest

/**
 * Hold-to-record, release-to-send: the WhatsApp gesture, as a rule with no Android in it.
 *
 * The old flow needed four taps and a wall of explanation — Record, Stop, Send, then Done — and the
 * owner asked for the gesture everyone already knows: hold the microphone, speak, let go, and it
 * sends. This class holds only the arithmetic that decides what a press, a release and a slide mean,
 * so it can be tested without a device.
 *
 * Nothing here records or sends anything. It answers one question: given where the finger is, should
 * this end as a sent message, a discarded one, or a locked hands-free recording?
 */
internal object VoiceHold {
    /** Never send anything shorter than this; it is a slip of the thumb, not a message. */
    const val MIN_SEND_MILLIS = 1_000L

    /**
     * Stop a little before the recorder's own 5-minute ceiling, which discards incomplete output.
     * The ceiling is [VoiceNoteCapture.MAX_DURATION_MS]; this used to be 58 s, which silently cut a
     * long note far shorter than the 5 minutes the app promises.
     */
    const val MAX_RECORD_MILLIS = 295_000L

    /** Slide this far away from where the gesture started and releasing discards. */
    const val CANCEL_DISTANCE_PX = 120f

    /** Slide this far *up* and the recording locks, so the finger can be lifted and it keeps going. */
    const val LOCK_DISTANCE_PX = 90f

    /** What releasing the microphone button now would do. */
    enum class Outcome { SEND, DISCARD, KEEP_RECORDING, LOCKED }

    /**
     * Decide on release.
     *
     * Vertical movement is interpreted before horizontal so that sliding up to lock is not caught by
     * a small sideways drift — locking is the gesture people perform with a deliberate upward move,
     * and cancelling is a sideways swipe away from the button.
     */
    fun release(elapsedMillis: Long, dx: Float, dy: Float, locked: Boolean): Outcome = when {
        locked -> Outcome.KEEP_RECORDING
        // Up means "keep this recording going without my finger".
        dy <= -LOCK_DISTANCE_PX -> Outcome.LOCKED
        // Sideways or well down means "I did not mean to record this".
        dx <= -CANCEL_DISTANCE_PX || dy >= CANCEL_DISTANCE_PX -> Outcome.DISCARD
        // Too short to be anything but a tap or a slip.
        elapsedMillis < MIN_SEND_MILLIS -> Outcome.DISCARD
        else -> Outcome.SEND
    }

    /** What a tap (press and immediate release in place) does: nothing worth sending. */
    fun tapped(elapsedMillis: Long): Outcome =
        if (elapsedMillis < MIN_SEND_MILLIS) Outcome.DISCARD else Outcome.SEND

    /** Whether the recorder should stop itself at this elapsed time. */
    fun reachedLimit(elapsedMillis: Long): Boolean = elapsedMillis >= MAX_RECORD_MILLIS
}

/**
 * The words a voice message needs, kept to symbols and one short line (owner rule: the chat must not
 * be full of explanation).
 *
 * The old panel said "Voice message ready. Both phones must stay online.", "Saving creates a copy
 * outside this app; it will remain after the chat ends." and "One voice message at a time. Tap Done
 * to remove it and receive another." inside the conversation itself. None of that belongs in a chat
 * bubble.
 */
internal object VoiceLabels {
    /** Holding, no problem so far. */
    const val RECORDING = "●"

    /** The finger has slid away: releasing now discards. Symbols only, per the owner. */
    const val CANCELLED = "✕"

    /** The gesture is locked; the finger may be lifted. */
    const val LOCKED = "🔒"

    /** A finished recording waiting to be sent — but it now sends itself, so this is rare. */
    const val READY = "▸"

    /** In the bubble of a received note. */
    const val PLAY = "▶"
    const val STOP = "■"
    const val UNAVAILABLE = "▶ ✕"

    /** The running clock inside the recording row. */
    fun clock(elapsedMillis: Long): String {
        val seconds = (elapsedMillis / 1_000L).coerceIn(0L, VoiceHold.MAX_RECORD_MILLIS / 1_000L)
        // Minutes and seconds: a 5-minute note spends four of them past "0:59".
        return (seconds / 60L).toString() + ":" + (seconds % 60L).toString().padStart(2, '0')
    }
}
