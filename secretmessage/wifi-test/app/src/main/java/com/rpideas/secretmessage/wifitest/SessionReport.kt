package com.rpideas.secretmessage.wifitest

import com.rpideas.secretmessage.preview.model.DecryptedChatPayload
import com.rpideas.secretmessage.preview.model.InlineSegment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Facts about the last chat for the copied test report: how it went, payload counts and sanitized
 * connection/call evidence. It never holds message text, drawings, room names or credentials, and
 * lives only in memory.
 */
internal class SessionReport {
    private val mutableRevision = MutableStateFlow(0L)
    val revision = mutableRevision.asStateFlow()
    private fun changed() { mutableRevision.value = mutableRevision.value + 1L }
    private var role = "none"
    private var connection = "Not reached"
    private var safety = "Not reached"
    private var peer = "Not reached"
    private var result = "No chat yet"
    private var chatSummary: String? = null
    private var reachedChat = false
    private val sentCounts = Counts()
    private val receivedCounts = Counts()
    private var refused = 0
    private var engineAcknowledgements = 0
    private var sendFailures = 0
    private var lastSendFailure: String? = null
    private var cardSent = false
    private var cardReceived = false
    private var ring = "none"

    @Synchronized
    fun start(role: String) {
        this.role = role
        connection = "Not reached"
        safety = "Not reached"
        peer = "Not reached"
        result = "Running"
        chatSummary = null
        reachedChat = false
        sentCounts.clear()
        receivedCounts.clear()
        refused = 0
        engineAcknowledgements = 0
        sendFailures = 0
        lastSendFailure = null
        cardSent = false
        cardReceived = false
        ring = "none"
        relayConnected = null
        relayPaired = null
        relayEnded = null
        tls = null
        voice = ConnectionFacts.MediaOutcome.NOT_TRIED
        video = ConnectionFacts.MediaOutcome.NOT_TRIED
        voiceDiagnostics = null
        videoDiagnostics = null
        changed()
    }

    /** This phone's doorbell went to the other phone inside the chat (from 1.1.0). */
    @Synchronized
    fun cardSent() {
        cardSent = true
    }

    @Synchronized
    fun cardReceived() {
        cardReceived = true
    }

    /** How ringing a remembered phone went (calls only). */
    @Synchronized
    fun rang(result: String) {
        ring = result
    }

    /** How the chat travelled: the relay's timings and how it ended, or the direct Wi-Fi link. */
    @Synchronized
    fun connection(text: String) {
        connection = text
    }

    private var relayConnected: Long? = null
    private var relayPaired: Long? = null
    private var relayEnded: String? = null
    private var voice: ConnectionFacts.MediaOutcome = ConnectionFacts.MediaOutcome.NOT_TRIED
    private var video: ConnectionFacts.MediaOutcome = ConnectionFacts.MediaOutcome.NOT_TRIED
    private var voiceDiagnostics: DirectMediaDiagnostics? = null
    private var videoDiagnostics: DirectMediaDiagnostics? = null

    /** Timings and coarse media evidence the connection-check screen reads; no room names or secrets. */
    @Synchronized fun relayConnectedMillis(): Long? = relayConnected
    @Synchronized fun relayPairedMillis(): Long? = relayPaired
    @Synchronized fun relayEndedNote(): String? = relayEnded
    @Synchronized fun voiceOutcome(): ConnectionFacts.MediaOutcome = voice
    @Synchronized fun videoOutcome(): ConnectionFacts.MediaOutcome = video
    @Synchronized fun voiceDiagnostics(): DirectMediaDiagnostics? = voiceDiagnostics
    @Synchronized fun videoDiagnostics(): DirectMediaDiagnostics? = videoDiagnostics

    @Synchronized
    fun callDiagnostics(kind: String, diagnostics: DirectMediaDiagnostics) {
        val previous = when (kind) {
            "voice" -> voiceDiagnostics
            "video" -> videoDiagnostics
            else -> return
        }
        // A late teardown callback can carry an empty placeholder. Do not erase the last observed
        // selected route and counters with it.
        if (!diagnostics.statsAvailable && previous?.statsAvailable == true) return
        when (kind) {
            "voice" -> voiceDiagnostics = diagnostics
            "video" -> videoDiagnostics = diagnostics
        }
        changed()
    }

    /** Called with the relay's own summary when a chat over the relay finishes. */
    @Synchronized
    fun relaySummary(connectedMillis: Long?, pairedMillis: Long?, ended: String?) {
        relayConnected = connectedMillis
        relayPaired = pairedMillis
        relayEnded = ended
        changed()
    }

    private var tls: ConnectionFacts.TlsHandshake? = null

    /**
     * What the relay's handshake stated. Held only in memory for the connection screen, like every
     * other fact here: closing the screen or the app drops it.
     */
    @Synchronized
    fun relayHandshake(handshake: ConnectionFacts.TlsHandshake?) {
        tls = handshake
        changed()
    }

    @Synchronized fun relayHandshake(): ConnectionFacts.TlsHandshake? = tls

    @Synchronized
    fun voiceOutcome(outcome: ConnectionFacts.MediaOutcome) {
        voice = outcome
        changed()
    }

    /**
     * Records a call's media outcome from the coordinator's own state, so the connection-check
     * screen reports what actually happened rather than a separate guess. Only the transitions that
     * mean something are recorded: permission refusal, timeout, other failure, and success.
     * An arbitrary failure is not proof that STUN or the media network was at fault.
     */
    @Synchronized
    fun noteCallState(kind: String, connected: Boolean, connecting: Boolean, error: String?) {
        val outcome = when {
            connected -> ConnectionFacts.MediaOutcome.CONNECTED
            error == null && connecting -> return // still trying; say nothing yet
            error == null -> return
            error.contains("permission", ignoreCase = true) -> ConnectionFacts.MediaOutcome.FAILED_PERMISSION
            error.contains("timeout", ignoreCase = true) || error.contains("timed out", ignoreCase = true) -> ConnectionFacts.MediaOutcome.FAILED_TIMEOUT
            error == "Chat ended" || error == "closed" -> return
            else -> ConnectionFacts.MediaOutcome.FAILED_OTHER
        }
        if (kind == "video") video = outcome else if (kind == "voice") voice = outcome else return
        changed()
    }

    @Synchronized
    fun videoOutcome(outcome: ConnectionFacts.MediaOutcome) {
        video = outcome
        changed()
    }

    @Synchronized
    fun prompted(prompt: SafetyPrompt) {
        safety = "Shown on this phone: ${prompt.code} (not answered)"
        peer = "${prompt.peerStatus} (device ${PeerPins.formatDeviceId(prompt.peerDevice)})"
    }

    @Synchronized
    fun answered(codesMatch: Boolean, code: String) {
        safety = (if (codesMatch) "Confirmed on this phone: " else "Reported different on this phone: ") + code
    }

    @Synchronized
    fun connected() {
        reachedChat = true
    }

    @Synchronized
    fun sent(payload: DecryptedChatPayload) = sentCounts.add(payload)

    @Synchronized
    fun received(payload: DecryptedChatPayload) = receivedCounts.add(payload)

    @Synchronized
    fun refused() {
        refused++
    }

    @Synchronized
    fun engineAcknowledged() {
        engineAcknowledgements++
    }

    @Synchronized
    fun sendFailed(reason: String) {
        sendFailures++
        lastSendFailure = reason
    }

    @Synchronized
    fun chatEnded(summary: String) {
        chatSummary = summary
    }

    @Synchronized
    fun chatSummary(): String? = chatSummary

    @Synchronized
    fun finished(result: String) {
        this.result = result
    }

    /** The report lines after the device lines; `open` describes a chat that is still running. */
    @Synchronized
    fun lines(open: Boolean): List<String> = listOf(
        "Role: $role",
        "Connection: $connection",
        "Last session: $result",
        "Safety code check: $safety",
        "Other phone: $peer",
        "Chat: " + when {
            chatSummary != null -> chatSummary
            open && reachedChat -> "Open"
            reachedChat -> "Ended without a summary"
            else -> "Not reached"
        },
        "Sent: ${sentCounts.describe()}",
        "Received: ${receivedCounts.describe()}",
        "Engine acknowledgements: $engineAcknowledgements; refused payloads: $refused; " +
            "send failures: $sendFailures" + (lastSendFailure?.let { " (last: $it)" } ?: ""),
        "Doorbell cards: sent ${if (cardSent) "yes" else "no"}, received ${if (cardReceived) "yes" else "no"}; " +
            "ring: $ring",
    )

    private class Counts {
        var messages = 0
        var withText = 0
        var withDrawnLetters = 0
        var pictures = 0
        var deliveryNotices = 0
        var viewNotices = 0
        var removals = 0

        fun clear() {
            messages = 0
            withText = 0
            withDrawnLetters = 0
            pictures = 0
            deliveryNotices = 0
            viewNotices = 0
            removals = 0
        }

        fun add(payload: DecryptedChatPayload) {
            when (payload) {
                is DecryptedChatPayload.ChatMessagePayload -> {
                    messages++
                    val segments = payload.content.inlineSegments
                    if (payload.content.fullPictureStrokes.isNotEmpty()) pictures++
                    if (segments.any { it is InlineSegment.EnglishText }) withText++
                    if (segments.any { it is InlineSegment.DrawnGlyph }) withDrawnLetters++
                }
                is DecryptedChatPayload.DeliveryAck -> deliveryNotices++
                is DecryptedChatPayload.ViewedAck -> viewNotices++
                is DecryptedChatPayload.PurgeNowSync -> removals++
                is DecryptedChatPayload.DeleteEverywhere -> removals++
            }
        }

        fun describe(): String =
            "$messages messages ($withText with text, $withDrawnLetters with drawn letters, $pictures pictures), " +
                "$deliveryNotices delivery notices, $viewNotices view notices, $removals removal notices"
    }
}
