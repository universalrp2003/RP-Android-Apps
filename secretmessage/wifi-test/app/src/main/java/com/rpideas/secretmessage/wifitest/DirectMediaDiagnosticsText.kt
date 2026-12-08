package com.rpideas.secretmessage.wifitest

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.rpideas.secretmessage.preview.BuildConfig

/** Fixed labels, counters and sanitized selected endpoints; never a raw stats report or candidate string. */
@Composable
internal fun DirectMediaDiagnosticsText(diagnostics: DirectMediaDiagnostics) {
    fun count(value: Long?): String = value?.toString() ?: "—"
    fun flag(value: Boolean?): String = when (value) { true -> tr("yes"); false -> tr("no"); null -> tr("unknown") }
    val pair = diagnostics.selectedPair
    Column {
        if (BuildConfig.DIAGNOSTIC_TURN_AVAILABLE) {
            Text(tr("TURN configured for this call: {0}.", flag(diagnostics.turnConfigured)))
        }
        Text(tr("ICE: {0}; connection: {1}; DTLS: {2}; gathering: {3}; receiving: {4}.",
            diagnostics.iceState.name, diagnostics.connectionState.name, diagnostics.dtlsState.name,
            diagnostics.iceGatheringState.name, flag(diagnostics.iceReceiving)))
        Text(if (pair == null) tr("Selected candidate pair: not reported.") else tr(
            "Selected candidate pair: local {0}, remote {1}, {2}, {3}; nominated {4}; writable {5}; bytes sent/received {6}/{7}.",
            pair.localType.name, pair.remoteType.name, pair.protocol.name, pair.state.name,
            flag(pair.nominated), flag(pair.writable), count(pair.bytesSent), count(pair.bytesReceived)))
        pair?.local?.let { Text(tr("Selected local endpoint: {0}.", it.describe())) }
        pair?.remote?.let { Text(tr("Selected remote endpoint: {0}. A relay endpoint is not the other phone's private address.", it.describe())) }
        if (pair != null && (pair.localType == DirectCandidateType.RELAY || pair.remoteType == DirectCandidateType.RELAY)) {
            Text(tr("A relay candidate was selected for this call. This is observed media evidence, not just TURN configuration."))
        } else if (pair != null) {
            Text(tr("No relay candidate was selected in this sample. Configured TURN alone does not prove relay use."))
        }
        Text(tr("Candidate pairs: {0} total, {1} succeeded, {2} failed, {3} in progress, {4} waiting, {5} frozen.",
            diagnostics.pairsTotal, diagnostics.pairsSucceeded, diagnostics.pairsFailed,
            diagnostics.pairsInProgress, diagnostics.pairsWaiting, diagnostics.pairsFrozen))
        Text(tr("Candidates: local host {0}, STUN/srflx {1}, peer/prflx {2}, relay {3}, unknown {4}; remote host {5}, STUN/srflx {6}, peer/prflx {7}, relay {8}, unknown {9}.",
            diagnostics.localCandidates.host, diagnostics.localCandidates.serverReflexive,
            diagnostics.localCandidates.peerReflexive, diagnostics.localCandidates.relay, diagnostics.localCandidates.unknown,
            diagnostics.remoteCandidates.host, diagnostics.remoteCandidates.serverReflexive,
            diagnostics.remoteCandidates.peerReflexive, diagnostics.remoteCandidates.relay, diagnostics.remoteCandidates.unknown))
        Text(tr("Audio bytes sent/received: {0}/{1}; packets: {2}/{3}.",
            count(diagnostics.audio.bytesSent), count(diagnostics.audio.bytesReceived),
            count(diagnostics.audio.packetsSent), count(diagnostics.audio.packetsReceived)))
        Text(tr("Video bytes sent/received: {0}/{1}; packets: {2}/{3}; frames encoded/decoded: {4}/{5}.",
            count(diagnostics.video.bytesSent), count(diagnostics.video.bytesReceived),
            count(diagnostics.video.packetsSent), count(diagnostics.video.packetsReceived),
            count(diagnostics.video.framesEncoded), count(diagnostics.video.framesDecoded)))
        Text(tr("WebRTC stats sampled: {0}. A dash means the field was not reported; it does not mean zero.",
            if (diagnostics.statsAvailable) tr("yes") else tr("not yet")))
    }
}
