package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class AttachmentSignalCodecTest {
    private val id = "0123456789abcdef0123456789abcdef"
    private val digest = ByteArray(32) { it.toByte() }
    private fun offer(name: String = "குறிப்பு.pdf", mime: String = "application/pdf", voice: Boolean = false) =
        AttachmentSignalCodec.Frame.Offer(id, name, mime, 1234, digest, voice)

    @Test fun offerAndChunkRoundTripAndRemainSeparateFromChatOrCallFrames() {
        val original = offer()
        val wire = AttachmentSignalCodec.encode(original)
        val decoded = AttachmentSignalCodec.decode(wire) as AttachmentSignalCodec.Frame.Offer
        assertEquals(original.id, decoded.id); assertEquals(original.name, decoded.name)
        assertEquals(original.mime, decoded.mime); assertEquals(original.size, decoded.size)
        assertArrayEquals(original.sha256, decoded.sha256); assertFalse(decoded.voice)
        assertNull(PayloadCodec.decode(wire)); assertNull(VoiceSignalCodec.decode(wire))
        val chunk = AttachmentSignalCodec.Frame.Chunk(id, 100, ByteArray(AttachmentReceiveGuard.MAX_CHUNK) { it.toByte() })
        val result = AttachmentSignalCodec.decode(AttachmentSignalCodec.encode(chunk)) as AttachmentSignalCodec.Frame.Chunk
        assertEquals(chunk.offset, result.offset); assertArrayEquals(chunk.data, result.data)
        val progress = AttachmentSignalCodec.Frame.Progress(id, 123)
        assertEquals(progress, AttachmentSignalCodec.decode(AttachmentSignalCodec.encode(progress)))
        val voice = offer("voice.m4a", "audio/mp4", true)
        assertTrue((AttachmentSignalCodec.decode(AttachmentSignalCodec.encode(voice)) as AttachmentSignalCodec.Frame.Offer).voice)
        for (kind in AttachmentSignalCodec.ControlKind.entries) {
            val control = AttachmentSignalCodec.Frame.Control(id, kind)
            assertEquals(control, AttachmentSignalCodec.decode(AttachmentSignalCodec.encode(control)))
        }
    }

    @Test fun durableOfferHasDistinctWireKindWithoutChangingLegacyOffers() {
        val legacy = offer()
        val durable = legacy.copy(durable = true)
        val oldWire = Base64.getDecoder().decode(AttachmentSignalCodec.encode(legacy))
        val newWire = Base64.getDecoder().decode(AttachmentSignalCodec.encode(durable))
        assertEquals(1, oldWire[3].toInt())
        assertEquals(10, newWire[3].toInt())
        assertFalse((AttachmentSignalCodec.decode(AttachmentSignalCodec.encode(legacy)) as AttachmentSignalCodec.Frame.Offer).durable)
        val decoded = AttachmentSignalCodec.decode(AttachmentSignalCodec.encode(durable)) as AttachmentSignalCodec.Frame.Offer
        assertTrue(decoded.durable)
        assertEquals(legacy.id, decoded.id)
        assertArrayEquals(legacy.sha256, decoded.sha256)
    }

    @Test fun durableLifetimeUsesOnlyPresetsAndMigratesEarlyWireOffers() {
        for (seconds in listOf(10_080L, 86_400L, 604_800L)) {
            val wire = AttachmentSignalCodec.encode(offer().copy(durable = true, lifetimeSeconds = seconds))
            assertEquals(seconds, (AttachmentSignalCodec.decode(wire) as AttachmentSignalCodec.Frame.Offer).lifetimeSeconds)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttachmentSignalCodec.encode(offer().copy(durable = true, lifetimeSeconds = 60))
        }
        val raw = Base64.getDecoder().decode(AttachmentSignalCodec.encode(offer().copy(durable = true)))
        val early = Base64.getEncoder().encodeToString(raw.copyOf(raw.size - 8))
        assertEquals(10_080L, (AttachmentSignalCodec.decode(early) as AttachmentSignalCodec.Frame.Offer).lifetimeSeconds)
        assertNull(AttachmentSignalCodec.decode(Base64.getEncoder().encodeToString(raw.copyOf(raw.size - 1))))
    }

    @Test fun rejectsInvalidOfferAndChunkWithoutSending() {
        val invalid = listOf(
            offer("../file"), offer("\\bad"), offer("bad\u0000name"), offer(" "), offer(".."),
            offer("file", "audio/mp4\n"), offer("file", "application/pdf", true),
            offer().copy(size = AttachmentReceiveGuard.MAX_BYTES + 1), offer().copy(size = 0),
            offer().copy(sha256 = ByteArray(31)), offer().copy(id = "invalid"),
            AttachmentSignalCodec.Frame.Chunk(id, -1, byteArrayOf(1)),
            AttachmentSignalCodec.Frame.Chunk(id, AttachmentReceiveGuard.MAX_BYTES, byteArrayOf(1)),
            AttachmentSignalCodec.Frame.Chunk(id, 0, ByteArray(AttachmentReceiveGuard.MAX_CHUNK + 1)),
            AttachmentSignalCodec.Frame.Chunk(id, 0, byteArrayOf()),
            AttachmentSignalCodec.Frame.Progress(id, 0),
            AttachmentSignalCodec.Frame.Progress(id, AttachmentReceiveGuard.MAX_BYTES + 1),
        )
        invalid.forEach { frame -> assertThrows(IllegalArgumentException::class.java) { AttachmentSignalCodec.encode(frame) } }
    }

    @Test fun rejectsTruncatedUnknownOrTrailingFrames() {
        val raw = Base64.getDecoder().decode(AttachmentSignalCodec.encode(offer()))
        for (length in 0 until raw.size) assertNull(AttachmentSignalCodec.decode(Base64.getEncoder().encodeToString(raw.copyOf(length))))
        assertNull(AttachmentSignalCodec.decode(Base64.getEncoder().encodeToString(raw + byteArrayOf(0))))
        val badVersion = raw.copyOf().apply { this[2] = 2 }
        assertNull(AttachmentSignalCodec.decode(Base64.getEncoder().encodeToString(badVersion)))
        val badKind = raw.copyOf().apply { this[3] = 99 }
        assertNull(AttachmentSignalCodec.decode(Base64.getEncoder().encodeToString(badKind)))
        assertNull(AttachmentSignalCodec.decode("not base64!"))
        assertNull(AttachmentSignalCodec.decode("A".repeat(100_000)))
    }
    @Test fun resumeOffsetSupportsZeroAndRejectsInvalidBounds() {
        for (offset in listOf(0L, 1L, AttachmentReceiveGuard.MAX_BYTES)) {
            val frame = AttachmentSignalCodec.Frame.Resume(id, offset)
            assertEquals(frame, AttachmentSignalCodec.decode(AttachmentSignalCodec.encode(frame)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttachmentSignalCodec.encode(AttachmentSignalCodec.Frame.Resume(id, -1))
        }
    }
}
