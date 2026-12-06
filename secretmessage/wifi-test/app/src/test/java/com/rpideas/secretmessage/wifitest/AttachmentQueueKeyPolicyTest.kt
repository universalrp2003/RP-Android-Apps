package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class AttachmentQueueKeyPolicyTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun onlyAbsentOrEmptyStoreCanUseAFirstKey() {
        val root = temp.root.resolve("queue")
        assertFalse(AttachmentQueueKeyPolicy.hasQueueData(root))
        assertTrue(root.mkdir())
        assertFalse(AttachmentQueueKeyPolicy.hasQueueData(root))
        assertTrue(root.resolve("outbox").mkdir())
        assertTrue(root.resolve("checkpoints").mkdir())
        assertFalse(AttachmentQueueKeyPolicy.hasQueueData(root))
        // Even an incomplete staging folder must not be erased or silently re-keyed.
        val staging = root.resolve("outbox/.pending")
        assertTrue(staging.mkdir())
        assertTrue(AttachmentQueueKeyPolicy.hasQueueData(root))
        assertTrue(staging.exists())
    }

    @Test fun unknownFilesAndMalformedRootFailClosed() {
        val root = temp.newFolder("queue")
        val unknown = root.resolve("unexpected").apply { writeText("retain") }
        assertTrue(AttachmentQueueKeyPolicy.hasQueueData(root))
        assertEquals("retain", unknown.readText())
        val invalid = temp.newFile("not-a-directory")
        assertThrows(IOException::class.java) { AttachmentQueueKeyPolicy.hasQueueData(invalid) }
        assertTrue(invalid.exists())
    }
}
