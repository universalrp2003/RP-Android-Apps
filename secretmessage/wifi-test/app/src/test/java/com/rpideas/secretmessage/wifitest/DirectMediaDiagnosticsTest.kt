package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class DirectMediaDiagnosticsTest {
    @Test fun selectedPairDtlsCandidateCountsAndMediaCountersAreCoarseAndJoined() {
        val stats = listOf(
            DirectMediaStat("transport", "transport", mapOf(
                "selectedCandidatePairId" to "selected", "dtlsState" to "connected",
                "address" to "2001:db8::1",
            )),
            DirectMediaStat("selected", "candidate-pair", mapOf(
                "localCandidateId" to "local", "remoteCandidateId" to "remote",
                "state" to "succeeded", "nominated" to true, "writable" to true,
                "bytesSent" to 100, "bytesReceived" to 200,
            )),
            DirectMediaStat("failed", "candidate-pair", mapOf("state" to "failed")),
            DirectMediaStat("checking", "candidate-pair", mapOf("state" to "in-progress")),
            DirectMediaStat("local", "local-candidate", mapOf(
                "candidateType" to "srflx", "protocol" to "udp", "address" to "192.0.2.1",
            )),
            DirectMediaStat("host", "local-candidate", mapOf("candidateType" to "host", "protocol" to "udp")),
            DirectMediaStat("remote", "remote-candidate", mapOf("candidateType" to "host", "protocol" to "udp")),
            DirectMediaStat("audio-out", "outbound-rtp", mapOf(
                "kind" to "audio", "bytesSent" to 40, "packetsSent" to 4,
            )),
            DirectMediaStat("audio-in", "inbound-rtp", mapOf(
                "mediaType" to "audio", "bytesReceived" to 30, "packetsReceived" to 3,
            )),
            DirectMediaStat("video-out", "outbound-rtp", mapOf(
                "kind" to "video", "bytesSent" to 400, "packetsSent" to 8,
                "framesEncoded" to 2,
            )),
            DirectMediaStat("video-in", "inbound-rtp", mapOf(
                "kind" to "video", "bytesReceived" to 300, "packetsReceived" to 7,
                "framesDecoded" to 5,
            )),
        )
        val result = DirectMediaDiagnostics.fromStats(stats)
        assertEquals(DirectDtlsState.CONNECTED, result.dtlsState)
        assertEquals(DirectCandidateType.SRFLX, result.selectedPair?.localType)
        assertEquals(DirectCandidateType.HOST, result.selectedPair?.remoteType)
        assertEquals(DirectCandidateProtocol.UDP, result.selectedPair?.protocol)
        assertEquals(DirectCandidatePairState.SUCCEEDED, result.selectedPair?.state)
        assertEquals(true, result.selectedPair?.nominated)
        assertEquals(100L, result.selectedPair?.bytesSent)
        assertEquals(3, result.pairsTotal)
        assertEquals(1, result.pairsSucceeded)
        assertEquals(1, result.pairsFailed)
        assertEquals(1, result.pairsInProgress)
        assertEquals(1, result.localCandidates.host)
        assertEquals(1, result.localCandidates.serverReflexive)
        assertEquals(1, result.remoteCandidates.host)
        assertEquals(40L, result.audio.bytesSent)
        assertEquals(30L, result.audio.bytesReceived)
        assertEquals(400L, result.video.bytesSent)
        assertEquals(300L, result.video.bytesReceived)
        assertEquals(2L, result.video.framesEncoded)
        assertEquals(5L, result.video.framesDecoded)
        assertTrue(result.statsAvailable)
    }

    @Test fun unknownAndInvalidValuesStayUnknownOrAbsentAndObserverStateSurvivesStats() {
        val result = DirectMediaDiagnostics.fromStats(listOf(
            DirectMediaStat("transport", "transport", mapOf("selectedCandidatePairId" to "pair")),
            DirectMediaStat("pair", "candidate-pair", mapOf(
                "state" to "new-native-state", "nominated" to true, "bytesSent" to -1,
            )),
            DirectMediaStat("candidate", "local-candidate", mapOf(
                "candidateType" to "private-carrier-type", "protocol" to "sctp",
                "address" to "203.0.113.8",
            )),
            DirectMediaStat("audio", "outbound-rtp", mapOf(
                "kind" to "audio", "bytesSent" to Double.NaN, "packetsSent" to -4,
            )),
        ))
        assertEquals(DirectCandidatePairState.UNKNOWN, result.selectedPair?.state)
        assertEquals(DirectCandidateType.UNKNOWN, result.selectedPair?.localType)
        assertEquals(DirectCandidateProtocol.UNKNOWN, result.selectedPair?.protocol)
        assertNull(result.selectedPair?.bytesSent)
        assertNull(result.audio.bytesSent)
        assertNull(result.audio.packetsSent)
        val observed = DirectMediaDiagnostics(
            iceState = DirectIceState.CHECKING,
            connectionState = DirectConnectionState.CONNECTING,
            iceGatheringState = DirectIceGatheringState.COMPLETE,
            iceReceiving = true,
        ).withStats(result)
        assertEquals(DirectIceState.CHECKING, observed.iceState)
        assertEquals(DirectConnectionState.CONNECTING, observed.connectionState)
        assertEquals(DirectIceGatheringState.COMPLETE, observed.iceGatheringState)
        assertEquals(true, observed.iceReceiving)
        assertTrue(observed.statsAvailable)
    }

    @Test fun turnConfiguredIsAFixedLocalFactAndSurvivesStatsSamples() {
        val configured = DirectMediaDiagnostics(turnConfigured = true)
        val sampled = configured.withStats(DirectMediaDiagnostics.fromStats(emptyList()))
        assertTrue(sampled.turnConfigured)
        assertFalse(DirectMediaDiagnostics.fromStats(emptyList()).turnConfigured)
    }

    @Test fun selectedRelayEndpointKeepsAddressPortAndSanitizedServerButNoRawCandidate() {
        val result = DirectMediaDiagnostics.fromStats(listOf(
            DirectMediaStat("transport", "transport", mapOf("selectedCandidatePairId" to "pair")),
            DirectMediaStat("pair", "candidate-pair", mapOf(
                "localCandidateId" to "relay", "remoteCandidateId" to "remote", "state" to "succeeded",
            )),
            DirectMediaStat("relay", "local-candidate", mapOf(
                "candidateType" to "relay", "protocol" to "udp", "address" to "104.16.0.1", "port" to 50000,
                "relatedAddress" to "192.168.1.7", "relatedPort" to 40000,
                "url" to "turn:standard.relay.metered.ca:80?transport=udp", "relayProtocol" to "udp",
                "candidate" to "raw candidate must not be retained", "usernameFragment" to "secret",
            )),
            DirectMediaStat("remote", "remote-candidate", mapOf(
                "candidateType" to "relay", "protocol" to "udp", "address" to "104.16.0.2", "port" to 50001,
            )),
        ))
        val local = result.selectedPair?.local
        assertEquals("104.16.0.1", local?.address)
        assertEquals(50000, local?.port)
        assertEquals("192.168.1.7", local?.relatedAddress)
        assertEquals("turn:standard.relay.metered.ca:80?transport=udp", local?.serverUrl)
        assertEquals("UDP", local?.relayProtocol)
        assertFalse(local?.describe().orEmpty().contains("secret"))
        assertFalse(local?.describe().orEmpty().contains("raw candidate"))
    }

    @Test fun aNominatedButUnselectedPairIsNotCalledTheActiveRoute() {
        val result = DirectMediaDiagnostics.fromStats(listOf(
            DirectMediaStat("transport", "transport", mapOf("dtlsState" to "connected")),
            DirectMediaStat("pair", "candidate-pair", mapOf(
                "state" to "succeeded", "nominated" to true, "writable" to true,
            )),
        ))
        assertNull(result.selectedPair)
        assertEquals(DirectDtlsState.CONNECTED, result.dtlsState)
    }

    @Test fun countersAggregateWithoutOverflow() {
        val result = DirectMediaDiagnostics.fromStats(listOf(
            DirectMediaStat("a", "outbound-rtp", mapOf("kind" to "audio", "bytesSent" to Long.MAX_VALUE)),
            DirectMediaStat("b", "outbound-rtp", mapOf("kind" to "audio", "bytesSent" to 1)),
        ))
        assertEquals(Long.MAX_VALUE, result.audio.bytesSent)
    }
}
