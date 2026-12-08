package com.rpideas.secretmessage.wifitest

import com.rpideas.secretmessage.preview.BuildConfig

/**
 * Plain facts about how the two phones are connected, for a diagnostics screen the owner can read
 * out or photograph. It contains counts, durations, fixed labels and sanitized network/call
 * observations, but no room names, message text, credentials or keys. It is a pure function of
 * inputs so the wording can be unit-tested without Android.
 *
 * The three paths a chat can take, in the order the app prefers them:
 *  1. **Same Wi-Fi** — direct TCP between private IPv4 addresses, no relay at all.
 *  2. **Internet relay** — both phones hold a TLS WebSocket to the owner's relay, which forwards
 *     bytes without being able to read them (the MLS session runs end to end).
 *  3. **Voice media** — WebRTC over STUN, plus optional diagnostic TURN. This is separate from the chat path: chat working tells
 *     you nothing about whether a voice call will connect, which is exactly what the owner got
 *     wrong on the first real test.
 *
 * @param sameWifi true when the direct private-address path was used
 * @param relayConnectedMillis how long the relay took to accept the socket, null if never
 * @param relayPairedMillis how long until the other phone joined the room, null if never
 * @param relayEnded the plain-words reason the relay path ended, null while running
 * @param doorbell when this phone's "ready for chats" socket is online, it proves reachability
 * @param voiceMedia outcome of the last voice call's media path
 * @param videoMedia outcome of the last video call's media path
 * @param voiceDiagnostics sanitized selected endpoints and counters from the last voice call
 * @param videoDiagnostics sanitized selected endpoints and counters from the last video call
 */
internal data class ConnectionFacts(
    val sameWifi: Boolean = false,
    val relayConnectedMillis: Long? = null,
    val relayPairedMillis: Long? = null,
    val relayEnded: String? = null,
    /** A currently verified MLS chat over the relay proves both relay peers joined. */
    val verifiedRelayChat: Boolean = false,
    val doorbell: Doorbell.Presence = Doorbell.Presence.UNKNOWN,
    val voiceMedia: MediaOutcome = MediaOutcome.NOT_TRIED,
    val videoMedia: MediaOutcome = MediaOutcome.NOT_TRIED,
    val voiceDiagnostics: DirectMediaDiagnostics? = null,
    val videoDiagnostics: DirectMediaDiagnostics? = null,
    /** What the relay's TLS handshake stated, when the relay path was used. */
    val tls: TlsHandshake? = null,
) {
    /**
     * What the relay connection stated about the far end, taken from the live handshake.
     *
     * Every field is nullable on purpose: Android and OkHttp do not populate all of them on all
     * versions, and the screen prints "the server did not report it" instead of a blank or a guess.
     */
    data class TlsHandshake(
        val httpStatus: Int? = null,
        val httpProtocol: String? = null,
        val server: String? = null,
        val tlsVersion: String? = null,
        val cipherSuite: String? = null,
        val certificateSubject: String? = null,
        val certificateIssuer: String? = null,
        /** The actual peer address of the live relay socket, not a later DNS lookup. */
        val remoteAddress: String? = null,
        val remotePort: Int? = null,
        /** The actual local address/port of the relay socket. */
        val localAddress: String? = null,
        val localPort: Int? = null,
    )

    enum class MediaOutcome { NOT_TRIED, CONNECTED, FAILED_NO_PATH, FAILED_TIMEOUT, FAILED_PERMISSION, FAILED_OTHER }

    /** True when a chat has actually moved bytes: the only case where a path exists to describe. */
    fun hasChat(): Boolean = sameWifi || verifiedRelayChat || relayConnectedMillis != null || relayPairedMillis != null

    /** One line per fact, each labelled so it is readable aloud over a phone. */
    fun lines(): List<String> = buildList {
        add("Chat path: " + when {
            sameWifi -> "same Wi-Fi, direct between the two phones"
            verifiedRelayChat || relayPairedMillis != null -> "Internet relay, other phone joined"
            relayConnectedMillis != null -> "Internet relay, still waiting for the other phone"
            relayEnded != null -> "Internet relay, did not connect"
            else -> "not confirmed"
        })
        add("Relay accepted the connection: " + (relayConnectedMillis?.let { seconds(it) } ?: if (verifiedRelayChat) "yes" else "not confirmed"))
        add("Other phone joined the room: " + (relayPairedMillis?.let { seconds(it) } ?: if (verifiedRelayChat) "yes" else "not confirmed"))
        add("The other phone's doorbell: " + when (doorbell) {
            Doorbell.Presence.ONLINE -> "reachable now"
            Doorbell.Presence.OFFLINE -> "not reachable now"
            Doorbell.Presence.UNKNOWN -> "unknown (this phone or the relay is offline)"
        })
        add("Voice call media: " + describe(voiceMedia, "STUN needs a usable path through both networks"))
        add("Video call media: " + describe(videoMedia, "video adds bandwidth on the same path"))
        relayEnded?.let { add("Relay ended: $it") }
    }

    /**
     * What the owner most needs to know in one sentence. The point is to stop the wrong conclusion
     * "messages arrive, so calls must work": they are different paths.
     */
    fun verdict(): String = when {
        voiceMedia == MediaOutcome.CONNECTED && videoMedia == MediaOutcome.CONNECTED ->
            "Messages, voice and video all reached the other phone."
        voiceMedia == MediaOutcome.CONNECTED ->
            "Messages and voice worked. Video has not been confirmed."
        sameWifi || verifiedRelayChat || relayPairedMillis != null ->
            "The chat reached the other phone. A voice or video call is a separate test: messages " +
                "arriving does not prove calls will connect."
        relayEnded != null -> "The chat did not reach the other phone: $relayEnded"
        else -> "No completed chat on this phone yet."
    }

    /** Which specific path failed, so the owner does not have to guess. */
    fun advice(): List<String> = buildList {
        if (voiceMedia == MediaOutcome.FAILED_NO_PATH || videoMedia == MediaOutcome.FAILED_NO_PATH) {
            if (BuildConfig.DIAGNOSTIC_TURN_AVAILABLE) {
                add("A call could not find a media path. Voice and video use STUN and, only when explicitly " +
                    "enabled on this phone, a TURN relay. A strict carrier or office firewall can still " +
                    "block them even when messages work. Testing both phones on the same Wi-Fi may help " +
                    "narrow down the cause.")
            } else {
                add("A call could not find a media path. Voice and video use STUN only, with no paid " +
                    "TURN relay, so a strict carrier or office firewall can block them even when " +
                    "messages work. Testing both phones on the same Wi-Fi may help narrow down the cause.")
            }
        }
        if (voiceMedia == MediaOutcome.FAILED_PERMISSION || videoMedia == MediaOutcome.FAILED_PERMISSION) {
            add("A call stopped because Android did not grant the microphone or camera. Allow it " +
                "in Android Settings, then try again.")
        }
        if (doorbell == Doorbell.Presence.OFFLINE) {
            add("The other phone's doorbell is offline, so a new chat request will not reach it " +
                "until that phone opens the app or reconnects to the Internet.")
        }
        if (doorbell == Doorbell.Presence.UNKNOWN) {
            add("Reachability could not be checked. Open the other phone's app, or check that this " +
                "phone is online, then check again.")
        }
    }

    private fun describe(outcome: MediaOutcome, failedHint: String): String = when (outcome) {
        MediaOutcome.NOT_TRIED -> "not tried"
        MediaOutcome.CONNECTED -> "connected"
        MediaOutcome.FAILED_NO_PATH -> "failed to find a path ($failedHint)"
        MediaOutcome.FAILED_TIMEOUT -> "failed, timed out"
        MediaOutcome.FAILED_PERMISSION -> "failed, Android permission refused"
        MediaOutcome.FAILED_OTHER -> "failed, cause not confirmed"
    }

    private fun seconds(millis: Long): String = String.format(java.util.Locale.ROOT, "%.1f s", millis / 1000.0)
}
