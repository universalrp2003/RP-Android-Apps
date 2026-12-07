package com.rpideas.secretmessage.preview.ui

import com.rpideas.secretmessage.preview.model.EphemeralMessage
import com.rpideas.secretmessage.preview.model.MessageContent
import com.rpideas.secretmessage.preview.model.MessageDeliveryState
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatTimelineTest {
    private fun message(id: String, time: Long) = EphemeralMessage(id, true, MessageContent(), 60,
        MessageDeliveryState.QUEUED_FOR_PEER, null, timelineMillis = time)

    @Test fun textAndFilesInterleaveWithNewestAtBottom() {
        val rows = buildChatTimeline(listOf(message("before", 10), message("after", 30)),
            listOf(ChatInlineTimelineItem("out:file", 20), ChatInlineTimelineItem("in:file", 40)))
        assertEquals(listOf("message:before", "attachment:out:file", "message:after", "attachment:in:file"), rows.map { it.key })
    }

    @Test fun equalTimesKeepStableInputOrderAndNamespacedKeys() {
        val rows = buildChatTimeline(listOf(message("same", 10), message("second", 10)),
            listOf(ChatInlineTimelineItem("same", 10)))
        assertEquals(listOf("message:same", "message:second", "attachment:same"), rows.map { it.key })
    }
}
