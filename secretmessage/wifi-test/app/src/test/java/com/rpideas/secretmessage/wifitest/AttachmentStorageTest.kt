package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.MessageDigest

class AttachmentStorageTest {
    @get:Rule val root = TemporaryFolder()
    private val id = "0123456789abcdef0123456789abcdef"

    @Test fun snapshotsAreBoundedHashedPrivateAndCleaned() {
        val directory = root.newFolder("cache")
        val storage = AttachmentStorage(directory)
        val data = "hello".toByteArray()
        val prepared = storage.prepare(ByteArrayInputStream(data), id, "hello.txt", "text/plain", false)
        assertArrayEquals(data, prepared.file.readBytes())
        assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(data), prepared.offer.sha256)
        assertEquals(data.size.toLong(), prepared.offer.size)
        assertNotEquals("hello.txt", prepared.file.name)
        val incoming = storage.incoming(); incoming.output.use { it.write(data) }
        assertArrayEquals(data, incoming.file.readBytes())
        storage.close()
        assertFalse(prepared.file.exists()); assertFalse(incoming.file.exists()); assertFalse(storage.cleanupFailed)
    }

    @Test fun invalidAndOversizedSnapshotsLeaveNoFiles() {
        val directory = root.newFolder("invalid"); val storage = AttachmentStorage(directory)
        assertThrows(IllegalArgumentException::class.java) {
            storage.prepare(ByteArrayInputStream(byteArrayOf(1)), id, "../bad", "text/plain", false)
        }
        assertThrows(IllegalArgumentException::class.java) {
            storage.prepare(ByteArrayInputStream(ByteArray(AttachmentReceiveGuard.MAX_BYTES.toInt() + 1)), id, "large.bin", "application/octet-stream", false)
        }
        val badClose = object : ByteArrayInputStream(byteArrayOf(1)) { override fun close() { throw IOException() } }
        assertThrows(IOException::class.java) { storage.prepare(badClose, id, "f.txt", "text/plain", false) }
        assertTrue(directory.listFiles()!!.isEmpty())
        storage.close()
    }

    @Test fun staleCleanupIsFlatAndNeverTouchesUnownedFiles() {
        val directory = root.newFolder("stale")
        val stale = directory.resolve("attachment-old.tmp").apply { writeText("private") }
        val other = directory.resolve("other.tmp").apply { writeText("keep") }
        val folder = directory.resolve("attachment-folder.tmp").apply { mkdir() }
        assertTrue(AttachmentStorage.clearStale(directory))
        assertFalse(stale.exists()); assertTrue(other.exists()); assertTrue(folder.exists())
        val storage = AttachmentStorage(directory)
        assertThrows(IllegalArgumentException::class.java) { storage.remove(other) }
        assertTrue(other.exists()); storage.close()
    }
}
