package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest

class AttachmentReceiveGuardTest {
    private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
    private val sample = "hello encrypted transfer".toByteArray()

    @Test fun orderedChunksAndDigestMustMatchBeforeCommit() {
        val out = ByteArrayOutputStream()
        val guard = AttachmentReceiveGuard(sample.size.toLong(), hash(sample), out)
        assertTrue(guard.append(0, sample.copyOfRange(0, 6)))
        assertTrue(guard.append(6, sample.copyOfRange(6, sample.size)))
        assertTrue(guard.finish()); assertArrayEquals(sample, out.toByteArray())
        assertFalse(guard.finish()); assertFalse(guard.append(sample.size.toLong(), byteArrayOf(1)))
    }

    @Test fun rejectsReplayOutOfOrderOverflowAndWrongDigest() {
        for ((offset, bytes) in listOf(1L to sample, 0L to ByteArray(sample.size + 1), 0L to byteArrayOf())) {
            val out = ByteArrayOutputStream(); val guard = AttachmentReceiveGuard(sample.size.toLong(), hash(sample), out)
            assertFalse(guard.append(offset, bytes)); assertTrue(guard.failed); assertFalse(guard.finish())
            assertEquals(0, out.size())
        }
        val wrong = AttachmentReceiveGuard(sample.size.toLong(), ByteArray(32), ByteArrayOutputStream())
        assertTrue(wrong.append(0, sample)); assertFalse(wrong.finish()); assertTrue(wrong.failed)
        val partial = AttachmentReceiveGuard(sample.size.toLong(), hash(sample), ByteArrayOutputStream())
        assertTrue(partial.append(0, sample.copyOfRange(0, 2))); assertFalse(partial.finish())
        val replay = AttachmentReceiveGuard(sample.size.toLong(), hash(sample), ByteArrayOutputStream())
        assertTrue(replay.append(0, sample.copyOfRange(0, 2)))
        assertFalse(replay.append(0, sample.copyOfRange(0, 2)))
    }

    @Test fun cancellationAndIoFailureNeverCommit() {
        val cancelled = AttachmentReceiveGuard(sample.size.toLong(), hash(sample), ByteArrayOutputStream())
        cancelled.cancel(); assertFalse(cancelled.append(0, sample)); assertFalse(cancelled.finish())
        val broken = object : OutputStream() { override fun write(value: Int) { throw IOException() } }
        val failed = AttachmentReceiveGuard(sample.size.toLong(), hash(sample), broken)
        assertFalse(failed.append(0, sample)); assertFalse(failed.finish()); assertTrue(failed.failed)
    }

    @Test fun rejectsInvalidMetadataAndOversizedChunks() {
        assertThrows(IllegalArgumentException::class.java) { AttachmentReceiveGuard(0, ByteArray(32), ByteArrayOutputStream()) }
        assertThrows(IllegalArgumentException::class.java) { AttachmentReceiveGuard(AttachmentReceiveGuard.MAX_BYTES + 1, ByteArray(32), ByteArrayOutputStream()) }
        assertThrows(IllegalArgumentException::class.java) { AttachmentReceiveGuard(10, ByteArray(31), ByteArrayOutputStream()) }
        val guard = AttachmentReceiveGuard(AttachmentReceiveGuard.MAX_BYTES, ByteArray(32), ByteArrayOutputStream())
        assertFalse(guard.append(0, ByteArray(AttachmentReceiveGuard.MAX_CHUNK + 1)))
    }
}
