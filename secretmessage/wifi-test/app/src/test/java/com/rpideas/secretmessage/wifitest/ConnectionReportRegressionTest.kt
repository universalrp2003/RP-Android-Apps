package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class ConnectionReportRegressionTest {
    @Test fun verifiedLiveRelayReportsPeersWithoutInventingTimings() {
        val facts = ConnectionFacts(verifiedRelayChat = true)
        assertTrue(facts.hasChat())
        assertTrue(facts.lines().contains("Chat path: Internet relay, other phone joined"))
        assertTrue(facts.lines().contains("Relay accepted the connection: yes"))
        assertTrue(facts.lines().contains("Other phone joined the room: yes"))
        assertNull(facts.relayConnectedMillis)
        assertNull(facts.relayPairedMillis)
        val waiting = ConnectionFacts()
        assertFalse(waiting.hasChat())
        assertTrue(waiting.lines().contains("Chat path: not confirmed"))
        assertTrue(waiting.lines().contains("Relay accepted the connection: not confirmed"))
    }

    @Test fun errorIsNotMisreportedAsProvenStunFailureAndReportUpdates() {
        val report = SessionReport()
        val previous = report.revision.value
        report.noteCallState("voice", false, false, "Could not send call control")
        assertEquals(ConnectionFacts.MediaOutcome.FAILED_OTHER, report.voiceOutcome())
        assertTrue(report.revision.value > previous)
        report.noteCallState("voice", false, false, "Connection timed out")
        assertEquals(ConnectionFacts.MediaOutcome.FAILED_TIMEOUT, report.voiceOutcome())
        report.noteCallState("video", false, false, "permission")
        assertEquals(ConnectionFacts.MediaOutcome.FAILED_PERMISSION, report.videoOutcome())
        report.noteCallState("voice", false, false, "Chat ended")
        assertEquals(ConnectionFacts.MediaOutcome.FAILED_TIMEOUT, report.voiceOutcome())
        assertTrue(ConnectionFacts(voiceMedia = ConnectionFacts.MediaOutcome.FAILED_OTHER).advice().none { it.contains("could not find a media path") })
    }

    @Test fun emptyTeardownSampleDoesNotEraseObservedMediaEvidence() {
        val report = SessionReport()
        val observed = DirectMediaDiagnostics(statsAvailable = true, dtlsState = DirectDtlsState.CONNECTED)
        report.callDiagnostics("voice", observed)
        report.callDiagnostics("voice", DirectMediaDiagnostics())
        assertSame(observed, report.voiceDiagnostics())
    }

    @Test fun mobileInterfaceIsNotLabelledWifi() {
        val picture = ConnectionDiagram.picture(sameWifi = false, thisAddresses = listOf("100.64.0.1"),
            peerAddress = null, relayHost = null, relayResolved = emptyList(), reach = Reach.UNKNOWN,
            onWifiNetwork = false)
        assertTrue(picture.nodes.first().addresses.contains("Mobile network · this phone · 100.64.0.1"))
    }
}
