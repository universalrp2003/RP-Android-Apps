package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class AttachmentDownloadNameTest {
    @Test fun peerNamesCannotBecomePathsOrHiddenControlFiles() {
        for (bad in listOf("../../x", ".nomedia", "/secret", "\\evil", "bad\u0000name", "a\u202Eb")) {
            val name = AttachmentDownloads.downloadName(bad)
            assertFalse(name.startsWith('.'))
            assertFalse(name.contains('/')); assertFalse(name.contains('\\'))
            assertFalse(name.any { Character.isISOControl(it) || Character.getType(it) == Character.FORMAT.toInt() })
        }
        assertEquals("attachment.nomedia", AttachmentDownloads.downloadName(".nomedia"))
    }
    @Test fun legacyCollisionsPreserveExtensionWithoutOverwriting() {
        assertEquals("photo (1).jpg", AttachmentDownloads.uniqueName("photo.jpg", 1))
        assertEquals("file (999)", AttachmentDownloads.uniqueName("file", 999))
        assertThrows(IllegalArgumentException::class.java) { AttachmentDownloads.uniqueName("file", 0) }
    }
}
