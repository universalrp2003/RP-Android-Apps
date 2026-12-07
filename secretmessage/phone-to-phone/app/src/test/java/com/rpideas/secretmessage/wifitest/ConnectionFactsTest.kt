package com.rpideas.secretmessage.wifitest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The diagnostics screen tells the owner how the phones are connected. Its whole reason to exist is
 * that "messages arrive" does not mean "calls will connect", so the verdict must never imply that.
 */
class ConnectionFactsTest {
    private fun facts(
        sameWifi: Boolean = false,
        connectedMs: Long? = null,
        pairedMs: Long? = null,
        ended: String? = null,
        doorbell: Doorbell.Presence = Doorbell.Presence.UNKNOWN,
        voice: ConnectionFacts.MediaOutcome = ConnectionFacts.MediaOutcome.NOT_TRIED,
        video: ConnectionFacts.MediaOutcome = ConnectionFacts.MediaOutcome.NOT_TRIED,
    ) = ConnectionFacts(sameWifi = sameWifi, relayConnectedMillis = connectedMs,
        relayPairedMillis = pairedMs, relayEnded = ended, doorbell = doorbell,
        voiceMedia = voice, videoMedia = video)

    @Test fun chatReachingTheOtherPhoneNeverClaimsCallsWork() {
        for (f in listOf(
            facts(sameWifi = true),
            facts(connectedMs = 900, pairedMs = 1_800),
        )) {
            val verdict = f.verdict()
            assertTrue(verdict, verdict.contains("separate test"))
            assertFalse("must not claim calls work: $verdict", verdict.contains("voice worked"))
        }
    }

    @Test fun onlyAConnectedMediaPathLetsItSayVoiceWorked() {
        assertTrue(facts(pairedMs = 1, voice = ConnectionFacts.MediaOutcome.CONNECTED).verdict()
            .contains("voice worked"))
        assertTrue(facts(pairedMs = 1,
            voice = ConnectionFacts.MediaOutcome.CONNECTED,
            video = ConnectionFacts.MediaOutcome.CONNECTED).verdict().contains("video"))
    }

    @Test fun aBlockedMediaPathGetsTheStunOnlyExplanation() {
        val blocked = facts(sameWifi = true, voice = ConnectionFacts.MediaOutcome.FAILED_NO_PATH)
        val advice = blocked.advice().joinToString(" ")
        assertTrue("voice failure must mention STUN and TURN", advice.contains("STUN"))
        assertTrue(advice.contains("TURN"))
        assertTrue("must suggest the same-Wi-Fi comparison", advice.contains("same Wi-Fi"))
    }

    @Test fun offlineAndUnknownReachabilityAreDifferentMessages() {
        val offline = facts(doorbell = Doorbell.Presence.OFFLINE).advice().joinToString(" ")
        val unknown = facts(doorbell = Doorbell.Presence.UNKNOWN).advice().joinToString(" ")
        assertTrue(offline.contains("offline"))
        assertTrue(unknown.contains("could not be checked"))
        assertFalse("unknown must not be reported as offline", unknown.contains("doorbell is offline"))
    }

    @Test fun pathLabelPrefersDirectThenRelayAndSaysWhenItFailed() {
        assertTrue(facts(sameWifi = true).lines().first().contains("same Wi-Fi"))
        assertTrue(facts(pairedMs = 2_000).lines().first().contains("Internet relay"))
        assertTrue(facts(connectedMs = 100).lines().first().contains("waiting"))
        assertTrue(facts(ended = "the other phone left").lines().first().contains("did not connect"))
        assertTrue(facts().lines().first().contains("not confirmed"))
    }

    @Test fun everyLineIsFreeOfAddresses() {
        val text = facts(sameWifi = true, connectedMs = 1_234, pairedMs = 5_678,
            ended = "closed", doorbell = Doorbell.Presence.ONLINE).lines().joinToString(" ")
        // The screen is meant to be photographed and sent; it must never contain an address.
        for (forbidden in listOf("192.", "10.", "172.", "http://", "wss://", "127.0.0.1", "::")) {
            assertFalse("diagnostics must not contain $forbidden", text.contains(forbidden))
        }
    }

    @Test fun durationsAreReadableRatherThanRawMilliseconds() {
        val line = facts(connectedMs = 1_500).lines().first { it.startsWith("Relay accepted") }
        assertTrue(line, line.contains("1.5 s"))
    }
}
