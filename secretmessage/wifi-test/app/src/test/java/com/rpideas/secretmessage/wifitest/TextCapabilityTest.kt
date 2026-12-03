package com.rpideas.secretmessage.wifitest

import com.rpideas.secretmessage.preview.model.DecryptedChatPayload
import com.rpideas.secretmessage.preview.model.InlineSegment
import com.rpideas.secretmessage.preview.model.MessageContent
import com.rpideas.secretmessage.preview.model.PayloadValidator
import org.junit.Assert.*
import org.junit.Test

class TextCapabilityTest {
    @Test fun announcementCannotBeMistakenForChatOrOtherControlFrames() {
        val wire = TextCapability.announcement
        assertTrue(TextCapability.isAnnouncement(wire))
        assertFalse(TextCapability.isAnnouncement(wire + "A"))
        assertFalse(TextCapability.isAnnouncement(""))
        assertNull(PayloadCodec.decode(wire))
        assertNull(PayloadCodec.decodeCard(wire))
        assertNull(VoiceSignalCodec.decode(wire))
        assertNull(AttachmentSignalCodec.decode(wire))
    }
    @Test fun unicodeRoundTripsAndRequiresNewPeerButAsciiDoesNot() {
        val text = MessageContent(listOf(InlineSegment.EnglishText("வணக்கம் 😀")))
        val ascii = MessageContent(listOf(InlineSegment.EnglishText("Hello")))
        assertTrue(TextCapability.requiresUnicode(text)); assertFalse(TextCapability.requiresUnicode(ascii))
        assertTrue(PayloadValidator.isValidContent(text))
        val payload = DecryptedChatPayload.ChatMessagePayload("id", 60, text)
        assertEquals(payload, PayloadCodec.decode(PayloadCodec.encode(payload)))
        for (bad in listOf("a\u202Eb", "a\u200Db", "\u0000", "\uD83D", "\uFFFD")) {
            assertFalse(PayloadValidator.isValidContent(MessageContent(listOf(InlineSegment.EnglishText(bad)))))
        }
    }
}
