package com.rpideas.secretmessage.wifitest

import java.security.MessageDigest
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ClearAttachmentCheckpointTest {
    @get:Rule val temp = TemporaryFolder()
    private val key = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
    private val a = VerifiedAttachmentChannel.Handle(1, "aaaaaaaaaaaaaaaa", "a".repeat(64))
    private val b = VerifiedAttachmentChannel.Handle(1, "bbbbbbbbbbbbbbbb", "b".repeat(64))
    private fun pin(peer: VerifiedAttachmentChannel.Handle) = "${peer.peerId} ${peer.peerKey}"
    private fun offer(id: String): AttachmentSignalCodec.Frame.Offer {
        val bytes = byteArrayOf(1, 2, 3)
        return AttachmentSignalCodec.Frame.Offer(id.repeat(32), "file.bin", "application/octet-stream", 3,
            MessageDigest.getInstance("SHA-256").digest(bytes), false, durable = true)
    }

    @Test fun clearRemovesOnlyMatchingPartialAndCompletedCheckpoints() {
        val root = temp.newFolder("checkpoints")
        val completed = EncryptedAttachmentCheckpoint(root, { key }, a, offer("1"), timelineMillis = 123L)
        completed.openAppender().use { it.write(byteArrayOf(1, 2, 3)) }
        assertTrue(completed.markComplete())
        assertEquals(123L, EncryptedAttachmentCheckpoint.completedTimed(root, { key }, pin(a)).single().timelineMillis)
        EncryptedAttachmentCheckpoint(root, { key }, a, offer("2"))
        EncryptedAttachmentCheckpoint(root, { key }, b, offer("3"))
        assertTrue(EncryptedAttachmentCheckpoint.deletePeer(root, { key }, pin(a)))
        assertFalse(root.resolve("1".repeat(32)).exists())
        assertFalse(root.resolve("2".repeat(32)).exists())
        assertTrue(root.resolve("3".repeat(32)).exists())
    }

    @Test fun deletingOneRequiresTheExactPeerAndACompletedReceipt() {
        val root = temp.newFolder("one")
        val checkpoint = EncryptedAttachmentCheckpoint(root, { key }, a, offer("7"))
        checkpoint.openAppender().use { it.write(byteArrayOf(1, 2, 3)) }
        assertFalse(EncryptedAttachmentCheckpoint.deleteCompleted(root, { key }, pin(a), "7".repeat(32)))
        assertTrue(checkpoint.markComplete())
        assertFalse(EncryptedAttachmentCheckpoint.deleteCompleted(root, { key }, pin(b), "7".repeat(32)))
        assertTrue(root.resolve("7".repeat(32)).exists())
        assertTrue(EncryptedAttachmentCheckpoint.deleteCompleted(root, { key }, pin(a), "7".repeat(32)))
        assertFalse(root.resolve("7".repeat(32)).exists())
    }

    @Test fun activeAppenderPreventsDeletion() {
        val root = temp.newFolder("active")
        val checkpoint = EncryptedAttachmentCheckpoint(root, { key }, a, offer("4"))
        val writer = checkpoint.openAppender()
        assertFalse(EncryptedAttachmentCheckpoint.deletePeer(root, { key }, pin(a)))
        assertTrue(root.resolve("4".repeat(32)).exists())
        writer.close()
        assertTrue(EncryptedAttachmentCheckpoint.deletePeer(root, { key }, pin(a)))
    }

    @Test fun corruptOtherPeerMetadataFailsClosedRatherThanDeletingIt() {
        val root = temp.newFolder("corrupt")
        EncryptedAttachmentCheckpoint(root, { key }, a, offer("5"))
        EncryptedAttachmentCheckpoint(root, { key }, b, offer("6"))
        val meta = root.resolve("6".repeat(32)).resolve("meta")
        val bytes = meta.readBytes(); bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte(); meta.writeBytes(bytes)
        assertThrows(java.io.IOException::class.java) { EncryptedAttachmentCheckpoint.deletePeer(root, { key }, pin(a)) }
        assertTrue(root.resolve("5".repeat(32)).exists())
        assertTrue(root.resolve("6".repeat(32)).exists())
    }
}
