package com.rpideas.secretmessage.wifitest

import com.rpideas.secretmessage.preview.model.InlineSegment
import com.rpideas.secretmessage.preview.model.MessageContent
import com.rpideas.secretmessage.preview.model.PayloadValidator
import java.util.Base64

/** A deliberately tiny MLS-only feature announcement; old clients ignore this unknown kind. */
internal object TextCapability {
    // Format 1, kind 8 (1–5 chat/card, 6 voice, 7 attachments), version 1, Unicode support 1.
    val announcement: String = Base64.getEncoder().encodeToString(byteArrayOf(1, 8, 1, 1))
    fun isAnnouncement(wire: String): Boolean = wire == announcement
    fun requiresUnicode(content: MessageContent): Boolean = content.inlineSegments.any {
        it is InlineSegment.EnglishText && !PayloadValidator.isPrintableAscii(it.text)
    }
}
