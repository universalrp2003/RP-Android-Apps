package com.rpideas.secretmessage.wifitest

/**
 * Local-only WebRTC evidence for a direct call. Values are copied out of getStats into fixed
 * categories, counters and the selected pair's endpoint fields. Candidate IDs, raw candidate
 * strings, SDP, username fragments, authentication secrets, native errors and media are never
 * retained. Nothing here is logged, persisted or sent to the other phone.
 */
internal data class DirectMediaStat(val id: String, val type: String, val values: Map<String, Any>)

internal data class DirectMediaDiagnostics(
    val iceState: DirectIceState = DirectIceState.NEW,
    val connectionState: DirectConnectionState = DirectConnectionState.NEW,
    val iceGatheringState: DirectIceGatheringState = DirectIceGatheringState.NEW,
    val iceReceiving: Boolean? = null,
    /** Fixed local fact only: whether this call was offered a TURN relay. Never includes secrets. */
    val turnConfigured: Boolean = false,
    val dtlsState: DirectDtlsState = DirectDtlsState.UNKNOWN,
    val selectedPair: DirectSelectedCandidatePair? = null,
    val pairsTotal: Int = 0,
    val pairsSucceeded: Int = 0,
    val pairsFailed: Int = 0,
    val pairsInProgress: Int = 0,
    val pairsWaiting: Int = 0,
    val pairsFrozen: Int = 0,
    val localCandidates: DirectCandidateCounts = DirectCandidateCounts(),
    val remoteCandidates: DirectCandidateCounts = DirectCandidateCounts(),
    val audio: DirectMediaCounters = DirectMediaCounters(),
    val video: DirectMediaCounters = DirectMediaCounters(),
    val statsAvailable: Boolean = false,
) {
    /** Keep observer state while replacing only the fields that come from a stats sample. */
    fun withStats(sample: DirectMediaDiagnostics): DirectMediaDiagnostics = copy(
        dtlsState = sample.dtlsState,
        selectedPair = sample.selectedPair,
        pairsTotal = sample.pairsTotal,
        pairsSucceeded = sample.pairsSucceeded,
        pairsFailed = sample.pairsFailed,
        pairsInProgress = sample.pairsInProgress,
        pairsWaiting = sample.pairsWaiting,
        pairsFrozen = sample.pairsFrozen,
        localCandidates = sample.localCandidates,
        remoteCandidates = sample.remoteCandidates,
        audio = sample.audio,
        video = sample.video,
        statsAvailable = true,
    )

    companion object {
        /**
         * Parse only the fixed getStats fields below. The report's IDs are used transiently to join
         * a selected transport pair to its local/remote candidate categories, then discarded.
         */
        fun fromStats(stats: Iterable<DirectMediaStat>): DirectMediaDiagnostics {
            val entries = stats.toList()
            val byId = entries.associateBy { it.id }
            val transports = entries.filter { it.type == "transport" }
            val selectedId = transports.firstNotNullOfOrNull { it.values["selectedCandidatePairId"] as? String }
            val dtlsTransport = transports.firstOrNull { it.values["selectedCandidatePairId"] == selectedId }
                ?: transports.firstOrNull()
            val dtls = DirectDtlsState.from(dtlsTransport?.values?.get("dtlsState") as? String)

            val pairs = entries.filter { it.type == "candidate-pair" }
            // Only the transport's selectedCandidatePairId proves the active media route. A
            // nominated or writable pair can still be unused, so those are not promoted to it.
            val selected = selectedId?.let { id -> pairs.firstOrNull { it.id == id } }
            val localId = selected?.values?.get("localCandidateId") as? String
            val remoteId = selected?.values?.get("remoteCandidateId") as? String
            val local = localId?.let { byId[it] }
            val remote = remoteId?.let { byId[it] }
            val selectedPair = selected?.let { pair ->
                val values = pair.values
                DirectSelectedCandidatePair(
                    localType = DirectCandidateType.from(local?.values?.get("candidateType") as? String),
                    remoteType = DirectCandidateType.from(remote?.values?.get("candidateType") as? String),
                    local = endpoint(local),
                    remote = endpoint(remote),
                    protocol = DirectCandidateProtocol.from(
                        (local?.values?.get("protocol") ?: remote?.values?.get("protocol")) as? String,
                    ),
                    state = DirectCandidatePairState.from(values["state"] as? String),
                    nominated = values["nominated"] as? Boolean,
                    writable = values["writable"] as? Boolean,
                    bytesSent = nonNegativeLong(values["bytesSent"]),
                    bytesReceived = nonNegativeLong(values["bytesReceived"]),
                )
            }

            var localCandidates = DirectCandidateCounts()
            var remoteCandidates = DirectCandidateCounts()
            for (stat in entries) {
                when (stat.type) {
                    "local-candidate" -> localCandidates = localCandidates.count(DirectCandidateType.from(stat.values["candidateType"] as? String))
                    "remote-candidate" -> remoteCandidates = remoteCandidates.count(DirectCandidateType.from(stat.values["candidateType"] as? String))
                }
            }

            var audio = DirectMediaCounters()
            var video = DirectMediaCounters()
            for (stat in entries) {
                val type = stat.type
                val values = stat.values
                val media = when (values["kind"] ?: values["mediaType"]) {
                    "audio" -> MediaKind.AUDIO
                    "video" -> MediaKind.VIDEO
                    else -> null
                } ?: continue
                val counters = DirectMediaCounters(
                    bytesSent = nonNegativeLong(values["bytesSent"]),
                    bytesReceived = nonNegativeLong(values["bytesReceived"]),
                    packetsSent = nonNegativeLong(values["packetsSent"]),
                    packetsReceived = nonNegativeLong(values["packetsReceived"]),
                    framesEncoded = when (type) {
                        "outbound-rtp" -> nonNegativeLong(values["framesEncoded"] ?: values["framesSent"])
                        else -> null
                    },
                    framesDecoded = when (type) {
                        "inbound-rtp" -> nonNegativeLong(values["framesDecoded"])
                        else -> null
                    },
                )
                when (media) {
                    MediaKind.AUDIO -> audio = audio.add(counters)
                    MediaKind.VIDEO -> video = video.add(counters)
                }
            }

            return DirectMediaDiagnostics(
                dtlsState = dtls,
                selectedPair = selectedPair,
                pairsTotal = pairs.size,
                pairsSucceeded = pairs.count { DirectCandidatePairState.from(it.values["state"] as? String) == DirectCandidatePairState.SUCCEEDED },
                pairsFailed = pairs.count { DirectCandidatePairState.from(it.values["state"] as? String) == DirectCandidatePairState.FAILED },
                pairsInProgress = pairs.count { DirectCandidatePairState.from(it.values["state"] as? String) == DirectCandidatePairState.IN_PROGRESS },
                pairsWaiting = pairs.count { DirectCandidatePairState.from(it.values["state"] as? String) == DirectCandidatePairState.WAITING },
                pairsFrozen = pairs.count { DirectCandidatePairState.from(it.values["state"] as? String) == DirectCandidatePairState.FROZEN },
                localCandidates = localCandidates,
                remoteCandidates = remoteCandidates,
                audio = audio,
                video = video,
                statsAvailable = true,
            )
        }

        /** Copy only endpoint fields, never a raw candidate string or username fragment. */
        private fun endpoint(stat: DirectMediaStat?): DirectCandidateEndpoint? {
            val values = stat?.values ?: return null
            val address = endpointText(values["address"] as? String) ?: return null
            return DirectCandidateEndpoint(
                address = address,
                port = nonNegativeLong(values["port"])?.takeIf { it <= 65_535 }?.toInt(),
                relatedAddress = endpointText(values["relatedAddress"] as? String),
                relatedPort = nonNegativeLong(values["relatedPort"])?.takeIf { it <= 65_535 }?.toInt(),
                serverUrl = (values["url"] as? String)?.takeIf { PublicDns.hostFromIceUrl(it) != null },
                relayProtocol = endpointText(values["relayProtocol"] as? String)?.uppercase(),
            )
        }

        private fun endpointText(value: String?): String? = value
            ?.trim()
            ?.takeIf { it.length in 1..255 && it.all { char -> char.isLetterOrDigit() || char in ".:%_-" } }

        private fun nonNegativeLong(value: Any?): Long? = when (value) {
            is Byte, is Short, is Int, is Long -> (value as Number).toLong().takeIf { it >= 0 }
            is Float -> value.toDouble().takeIf { it.isFinite() && it >= 0 && it <= Long.MAX_VALUE.toDouble() }?.toLong()
            is Double -> value.takeIf { it.isFinite() && it >= 0 && it <= Long.MAX_VALUE.toDouble() }?.toLong()
            else -> null
        }

        private enum class MediaKind { AUDIO, VIDEO }
    }
}

internal enum class DirectIceState {
    NEW, CHECKING, CONNECTED, COMPLETED, FAILED, DISCONNECTED, CLOSED, COUNTING, UNKNOWN;
    companion object { fun from(value: String?): DirectIceState = entries.firstOrNull { it.name == value?.uppercase() } ?: UNKNOWN }
}

internal enum class DirectConnectionState {
    NEW, CONNECTING, CONNECTED, DISCONNECTED, FAILED, CLOSED, UNKNOWN;
    companion object { fun from(value: String?): DirectConnectionState = entries.firstOrNull { it.name == value?.uppercase() } ?: UNKNOWN }
}

internal enum class DirectIceGatheringState {
    NEW, GATHERING, COMPLETE, UNKNOWN;
    companion object { fun from(value: String?): DirectIceGatheringState = entries.firstOrNull { it.name == value?.uppercase() } ?: UNKNOWN }
}

internal enum class DirectDtlsState {
    NEW, CONNECTING, CONNECTED, CONNECTFAILED, CLOSED, UNKNOWN;
    companion object { fun from(value: String?): DirectDtlsState = entries.firstOrNull { it.name == value?.uppercase() } ?: UNKNOWN }
}

internal enum class DirectCandidateType {
    HOST, SRFLX, PRFLX, RELAY, UNKNOWN;
    companion object { fun from(value: String?): DirectCandidateType = entries.firstOrNull { it.name == value?.uppercase() } ?: UNKNOWN }
}

internal enum class DirectCandidateProtocol {
    UDP, TCP, TLS, UNKNOWN;
    companion object {
        fun from(value: String?): DirectCandidateProtocol {
            val normalized = value?.uppercase() ?: return UNKNOWN
            return when {
                normalized.contains("TLS") -> TLS
                normalized == "UDP" -> UDP
                normalized == "TCP" -> TCP
                else -> UNKNOWN
            }
        }
    }
}

internal enum class DirectCandidatePairState {
    SUCCEEDED, IN_PROGRESS, FAILED, FROZEN, WAITING, UNKNOWN;
    companion object {
        fun from(value: String?): DirectCandidatePairState = when (value?.uppercase()) {
            "SUCCEEDED" -> SUCCEEDED
            "IN-PROGRESS", "IN_PROGRESS" -> IN_PROGRESS
            "FAILED" -> FAILED
            "FROZEN" -> FROZEN
            "WAITING" -> WAITING
            else -> UNKNOWN
        }
    }
}

internal data class DirectCandidateCounts(
    val host: Int = 0,
    val serverReflexive: Int = 0,
    val peerReflexive: Int = 0,
    val relay: Int = 0,
    val unknown: Int = 0,
) {
    val total: Int get() = host + serverReflexive + peerReflexive + relay + unknown
    fun count(type: DirectCandidateType): DirectCandidateCounts = when (type) {
        DirectCandidateType.HOST -> copy(host = host + 1)
        DirectCandidateType.SRFLX -> copy(serverReflexive = serverReflexive + 1)
        DirectCandidateType.PRFLX -> copy(peerReflexive = peerReflexive + 1)
        DirectCandidateType.RELAY -> copy(relay = relay + 1)
        DirectCandidateType.UNKNOWN -> copy(unknown = unknown + 1)
    }
}

internal data class DirectCandidateEndpoint(
    val address: String,
    val port: Int? = null,
    val relatedAddress: String? = null,
    val relatedPort: Int? = null,
    /** Sanitized ICE server URL from getStats; contains no credentials. */
    val serverUrl: String? = null,
    val relayProtocol: String? = null,
) {
    fun describe(): String = buildString {
        append(formatEndpoint(address, port))
        relatedAddress?.let {
            append(" (related ").append(formatEndpoint(it, relatedPort)).append(')')
        }
        serverUrl?.let { append(" via ").append(it) }
        relayProtocol?.let { append("; relay protocol ").append(it) }
    }

    private fun formatEndpoint(address: String, port: Int?): String =
        if (port == null) address
        else if (address.contains(':') && !address.startsWith('[')) "[$address]:$port"
        else "$address:$port"
}

internal data class DirectSelectedCandidatePair(
    val localType: DirectCandidateType,
    val remoteType: DirectCandidateType,
    val local: DirectCandidateEndpoint? = null,
    val remote: DirectCandidateEndpoint? = null,
    val protocol: DirectCandidateProtocol,
    val state: DirectCandidatePairState,
    val nominated: Boolean?,
    val writable: Boolean?,
    val bytesSent: Long?,
    val bytesReceived: Long?,
)

internal data class DirectMediaCounters(
    val bytesSent: Long? = null,
    val bytesReceived: Long? = null,
    val packetsSent: Long? = null,
    val packetsReceived: Long? = null,
    val framesEncoded: Long? = null,
    val framesDecoded: Long? = null,
) {
    fun add(other: DirectMediaCounters): DirectMediaCounters = DirectMediaCounters(
        bytesSent = add(bytesSent, other.bytesSent),
        bytesReceived = add(bytesReceived, other.bytesReceived),
        packetsSent = add(packetsSent, other.packetsSent),
        packetsReceived = add(packetsReceived, other.packetsReceived),
        framesEncoded = add(framesEncoded, other.framesEncoded),
        framesDecoded = add(framesDecoded, other.framesDecoded),
    )

    private fun add(left: Long?, right: Long?): Long? = when {
        left == null -> right
        right == null -> left
        else -> left.saturatingAdd(right)
    }

    private fun Long.saturatingAdd(value: Long): Long =
        if (this > Long.MAX_VALUE - value) Long.MAX_VALUE else this + value
}
