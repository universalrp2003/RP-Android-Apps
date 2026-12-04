package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class VideoInvitationTest {
    private val id = "0123456789abcdef0123456789abcdef"
    private val other = "1123456789abcdef0123456789abcdef"

    @Test fun videoInvitationRequiresProbeAndExplicitLocalAcceptance() {
        val empty = VideoInvitation.State()
        val start = VideoInvitation.start(empty, id, 100)
        val await = VideoInvitation.receive(empty, start.send.single(), 101)
        assertEquals(VideoInvitation.Phase.AWAITING_INVITE, await.state.phase)
        assertEquals(empty, VideoInvitation.accept(empty, 101).state)
        assertEquals(await.state, VideoInvitation.accept(await.state, 101).state)
        val outgoing = VideoInvitation.receive(start.state, await.send.single(), 102)
        val incoming = VideoInvitation.receive(await.state, outgoing.send.single(), 103)
        assertEquals(VideoInvitation.Phase.RINGING_IN, incoming.state.phase)
        assertEquals(VideoInvitation.Phase.RINGING_OUT, outgoing.state.phase)
        val accepted = VideoInvitation.accept(incoming.state, 104)
        val caller = VideoInvitation.receive(outgoing.state, accepted.send.single(), 105)
        assertEquals(VideoInvitation.Phase.ACCEPTED, accepted.state.phase)
        assertEquals(VideoInvitation.Phase.ACCEPTED, caller.state.phase)
        val end = VideoInvitation.hangup(accepted.state)
        assertEquals(VideoInvitation.Phase.ENDED, VideoInvitation.receive(caller.state, end.send.single(), 106).state.phase)
    }

    @Test fun staleIdsWrongOrderAndDeclineCannotStartVideo() {
        val idle = VideoInvitation.State()
        val fakeInvite = VideoInvitationCodec.Signal(VideoInvitationCodec.Kind.INVITE, id)
        assertEquals(idle, VideoInvitation.receive(idle, fakeInvite, 1).state)
        val probing = VideoInvitation.start(idle, id, 1).state
        val fakeAccept = VideoInvitationCodec.Signal(VideoInvitationCodec.Kind.ACCEPT, id)
        assertEquals(probing, VideoInvitation.receive(probing, fakeAccept, 2).state)
        val ready = VideoInvitationCodec.Signal(VideoInvitationCodec.Kind.READY, other)
        assertEquals(probing, VideoInvitation.receive(probing, ready, 2).state)
        val incoming = VideoInvitation.State(VideoInvitation.Phase.RINGING_IN, id, 100)
        val refused = VideoInvitation.decline(incoming)
        assertEquals(VideoInvitation.Failure.DECLINED, refused.state.failure)
        assertEquals(VideoInvitationCodec.Kind.DECLINE, refused.send.single().kind)
        assertEquals(refused.state, VideoInvitation.accept(refused.state, 3).state)
    }

    @Test fun simultaneousCallsChooseLowerIdAndExpiredProbeEnds() {
        val a = VideoInvitation.start(VideoInvitation.State(), id, 1)
        val b = VideoInvitation.start(VideoInvitation.State(), other, 1)
        assertEquals(a.state, VideoInvitation.receive(a.state, b.send.single(), 2).state)
        val loser = VideoInvitation.receive(b.state, a.send.single(), 2)
        assertEquals(VideoInvitation.Phase.AWAITING_INVITE, loser.state.phase)
        assertEquals(id, loser.state.id)
        assertEquals(VideoInvitation.Failure.TIMEOUT, VideoInvitation.expire(a.state, 15_001).state.failure)
        assertEquals(a.state, VideoInvitation.expire(a.state, 15_000).state)
    }

    @Test fun codecIsBoundedStrictAndDifferentFromExistingVoiceAndAttachments() {
        for (kind in VideoInvitationCodec.Kind.entries) {
            val signal = when (kind) {
                VideoInvitationCodec.Kind.OFFER, VideoInvitationCodec.Kind.ANSWER -> VideoInvitationCodec.Signal(kind, id, text = "v=0\r\n")
                VideoInvitationCodec.Kind.ICE -> VideoInvitationCodec.Signal(kind, id, text = "candidate:1 1 udp 1 192.0.2.1 9 typ host", mid = "audio", line = 1)
                else -> VideoInvitationCodec.Signal(kind, id)
            }
            val encoded = VideoInvitationCodec.encode(signal)
            assertEquals(signal, VideoInvitationCodec.decode(encoded))
            assertNull(VoiceSignalCodec.decode(encoded))
            assertNull(AttachmentSignalCodec.decode(encoded))
        }
        val bytes = Base64.getDecoder().decode(VideoInvitationCodec.encode(VideoInvitationCodec.Signal(VideoInvitationCodec.Kind.PROBE, id)))
        fun bad(offset: Int, value: Byte) = Base64.getEncoder().encodeToString(bytes.copyOf().also { it[offset] = value })
        assertNull(VideoInvitationCodec.decode(bad(1, 6)))
        assertNull(VideoInvitationCodec.decode(bad(2, 2)))
        assertNull(VideoInvitationCodec.decode(bad(3, 127)))
        assertNull(VideoInvitationCodec.decode(bad(4, 0xff.toByte())))
        assertNull(VideoInvitationCodec.decode(bad(4, 'G'.code.toByte())))
        assertNull(VideoInvitationCodec.decode(Base64.getEncoder().encodeToString(bytes + byteArrayOf(0))))
        assertNull(VideoInvitationCodec.decode("not base64"))
        assertThrows(IllegalArgumentException::class.java) {
            VideoInvitationCodec.encode(VideoInvitationCodec.Signal(VideoInvitationCodec.Kind.PROBE, "wrong"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            VideoInvitationCodec.encode(VideoInvitationCodec.Signal(VideoInvitationCodec.Kind.PROBE, id, text = "unexpected"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            VideoInvitationCodec.encode(VideoInvitationCodec.Signal(VideoInvitationCodec.Kind.ICE, id, text = "candidate\nmalformed", mid = "0"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            VideoInvitationCodec.encode(VideoInvitationCodec.Signal(VideoInvitationCodec.Kind.OFFER, id, text = "x".repeat(24 * 1024 + 1)))
        }
    }
}
