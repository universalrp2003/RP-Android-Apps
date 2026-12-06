package com.rpideas.secretmessage.preview.chat

/**
 * The line shown where a message used to be, so a disappearance is explained instead of looking
 * like a bug.
 *
 * The owner asked for "your unread message removed" text. Without it, a sender watching the chat
 * sees their own message vanish with no reason, and a recipient opening the chat late sees a gap.
 * The text never contains the removed content: it says what happened and why, and nothing else.
 *
 * Reasons are fixed strings rather than free text so the same event always reads the same way in
 * English and in Tamil, and so nothing from a message can be echoed back by accident.
 */
internal object RemovedNotice {
    enum class Reason {
        /** Nobody opened it within the 300 second window, on either phone. */
        UNREAD_EXPIRED,

        /** It was read, and the sender's view timer ran out. */
        VIEWED_EXPIRED,

        /** The other phone ended the chat while it was unread. */
        CHAT_ENDED_UNREAD,

        /** The other person removed it explicitly. */
        REMOVED_BY_OTHER,
    }

    /**
     * @param mine true when the notice refers to a message this person sent
     */
    /**
     * Short by request. The owner asked for symbols over sentences inside the chat, so each notice
     * is a glyph and one or two words. The full sentence is still available through [spoken] for a
     * screen reader: shortening what is written must not shorten what is conveyed.
     */
    fun text(reason: Reason, mine: Boolean): String = when (reason) {
        Reason.UNREAD_EXPIRED -> if (mine) "⌛ your unread message removed" else "⌛ unread message removed"
        Reason.VIEWED_EXPIRED -> if (mine) "⌛ viewed and removed" else "⌛ viewed, removed"
        Reason.CHAT_ENDED_UNREAD -> "⌛ removed when chat ended"
        Reason.REMOVED_BY_OTHER -> if (mine) "🗑 removed by them" else "🗑 you removed this"
    }

    /** The long form, for accessibility only. Never drawn in the chat. */
    fun spoken(reason: Reason, mine: Boolean): String = when (reason) {
        Reason.UNREAD_EXPIRED -> if (mine) {
            "Your unread message was removed after its time ran out"
        } else {
            "An unread message was removed after its time ran out"
        }
        Reason.VIEWED_EXPIRED -> if (mine) {
            "Your message was removed after it was viewed"
        } else {
            "A viewed message was removed"
        }
        Reason.CHAT_ENDED_UNREAD -> "An unread message was removed when the chat ended"
        Reason.REMOVED_BY_OTHER -> if (mine) "Removed by the other person" else "You removed this message"
    }

    /**
     * Which reason applies when a sender copy disappears because the recipient never opened it.
     * Kept as a function so the rule is testable and cannot drift between the two phones.
     */
    fun reasonFor(localCopy: Boolean, wasRead: Boolean, chatEnded: Boolean): Reason = when {
        chatEnded && !wasRead -> Reason.CHAT_ENDED_UNREAD
        wasRead -> Reason.VIEWED_EXPIRED
        else -> Reason.UNREAD_EXPIRED
    }
}
