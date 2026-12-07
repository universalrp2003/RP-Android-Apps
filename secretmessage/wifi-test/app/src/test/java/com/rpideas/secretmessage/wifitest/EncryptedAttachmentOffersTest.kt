package com.rpideas.secretmessage.wifitest

import java.io.IOException
import java.security.MessageDigest
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EncryptedAttachmentOffersTest {
    @get:Rule val temp = TemporaryFolder()
    private val key = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
    private val a = "aaaaaaaaaaaaaaaa " + "a".repeat(64)
    private val b = "bbbbbbbbbbbbbbbb " + "b".repeat(64)
    private fun offer(id: String) = AttachmentSignalCodec.Frame.Offer(id, "private.jpg", "image/jpeg", 3,
        MessageDigest.getInstance("SHA-256").digest(byteArrayOf(1, 2, 3)), false, durable = true)

    @Test fun offerAndRequestSurviveReopeningAndStayPeerBoundAndEncrypted() {
        val id = "1".repeat(32)
        val store = EncryptedAttachmentOffers(temp.root, { key })
        store.remember(a, offer(id))
        assertFalse(store.list(a).single().requested)
        assertTrue(store.list(b).isEmpty())
        assertFalse(temp.root.resolve(id).readBytes().toString(Charsets.ISO_8859_1).contains("private.jpg"))
        assertThrows(IllegalArgumentException::class.java) { store.request(b, id) }
        assertTrue(store.request(a, id))
        val reopened = EncryptedAttachmentOffers(temp.root, { key })
        assertTrue(reopened.list(a).single().requested)
        reopened.remember(a, offer(id))
        assertTrue(reopened.list(a).single().requested)
        assertThrows(IOException::class.java) { reopened.remember(b, offer(id)) }
        assertThrows(IOException::class.java) { reopened.remember(a, offer(id).copy(name = "other.jpg")) }
        assertTrue(reopened.remove(a, id)); assertTrue(reopened.list(a).isEmpty())
    }
    @Test fun firstSeenTimeSurvivesRequestAndReopening() {
        var now = 100L
        val store = EncryptedAttachmentOffers(temp.root, { key }, now = { now })
        val id = "9".repeat(32)
        assertEquals(100L, store.remember(a, offer(id)).createdAt)
        now = 900L
        assertTrue(store.request(a, id))
        assertEquals(100L, EncryptedAttachmentOffers(temp.root, { key }).list(a).single().createdAt)
    }
    @Test fun quotaAndAuthenticationFailClosedWithoutDiscardingRecords() {
        val id = "2".repeat(32)
        val store = EncryptedAttachmentOffers(temp.root, { key }, maxItems = 1)
        store.remember(a, offer(id))
        assertThrows(IOException::class.java) { store.remember(a, offer("3".repeat(32))) }
        val file = temp.root.resolve(id); val bytes = file.readBytes()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte(); file.writeBytes(bytes)
        assertThrows(IOException::class.java) { store.list(a) }
        assertThrows(IOException::class.java) { store.request(a, id) }
        assertTrue(file.exists())
    }
    @Test fun announcementAndRequestUseDistinctValidatedWireKinds() {
        val value = offer("a".repeat(32))
        val announcement = AttachmentSignalCodec.decode(AttachmentSignalCodec.encode(value.copy(manifest = true))) as AttachmentSignalCodec.Frame.Offer
        assertTrue(announcement.manifest); assertTrue(announcement.durable)
        assertArrayEquals(value.sha256, announcement.sha256)
        val request = AttachmentSignalCodec.Frame.Control(value.id, AttachmentSignalCodec.ControlKind.REQUEST)
        assertEquals(request, AttachmentSignalCodec.decode(AttachmentSignalCodec.encode(request)))
        assertThrows(IllegalArgumentException::class.java) { AttachmentSignalCodec.encode(value.copy(durable = false, manifest = true)) }
    }
}
