package com.rpideas.secretmessage.preview.ui

import com.rpideas.secretmessage.preview.model.EphemeralMessage

/** Times are local first-observed times, not a claim about the other device's clock. */
internal data class ChatInlineTimelineItem(val key: String, val timelineMillis: Long)
internal data class ChatTimelineRow(val key: String, val time: Long, val message: EphemeralMessage? = null,
                                    val inline: ChatInlineTimelineItem? = null)

/** Stable for equal timestamps, and each attachment is its own lazy-list item. */
internal fun buildChatTimeline(messages: List<EphemeralMessage>, inline: List<ChatInlineTimelineItem>): List<ChatTimelineRow> =
    (messages.map { ChatTimelineRow("message:" + it.id, it.timelineMillis ?: 0L, message = it) } +
        inline.map { ChatTimelineRow("attachment:" + it.key, it.timelineMillis, inline = it) }).sortedBy { it.time }
