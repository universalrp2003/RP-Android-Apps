package com.rpideas.secretmessage.wifitest

import com.rpideas.secretmessage.preview.BuildConfig

/**
 * A readable map of the observed chat path.
 *
 * Every address is labelled with its source. Android link properties, fresh DNS answers, the live
 * relay socket and WebRTC's selected media pair are different observations and are never silently
 * presented as the same thing. Unknown values stay unknown; no router address or company owner is
 * inferred from the shape of an IP address.
 */
internal object ConnectionDiagram {
    data class Node(
        val title: String,
        val addresses: List<String>,
        val note: String,
        val kind: Kind,
    ) {
        enum class Kind { THIS_PHONE, OTHER_PHONE, ROUTER, RELAY, DNS }
    }

    data class Link(
        val from: Node,
        val to: Node,
        val protocol: String,
        val encrypted: Boolean,
    )

    data class Picture(
        val nodes: List<Node>,
        val links: List<Link>,
        val path: String,
        val secrecy: String,
        /** DNS is a side lookup, not a hop that forwards the chat bytes. */
        val lookups: List<Node> = emptyList(),
    ) {
        fun route(): String = nodes.joinToString(" → ") { it.title }
    }

    const val MLS_SUITE = "MLS_128_DHKEMX25519_AES128GCM_SHA256_Ed25519"
    val STUN_SERVERS = listOf("stun:stun.cloudflare.com:3478", "stun:stun.l.google.com:19302")

    fun picture(
        sameWifi: Boolean,
        thisAddresses: List<String>,
        peerAddress: String?,
        relayHost: String?,
        relayResolved: List<String>,
        reach: Reach,
        thisPublicAddress: String? = null,
        publicAddressSource: String? = null,
        gateway: String? = null,
        dnsServers: List<String> = emptyList(),
        handshake: ConnectionFacts.TlsHandshake? = null,
        onWifiNetwork: Boolean? = null,
    ): Picture {
        val ownAddresses = thisAddresses.map {
            val network = when (onWifiNetwork) {
                true -> "Wi-Fi"
                false -> "Mobile network"
                null -> "Network"
            }
            "$network · this phone · $it"
        } + listOfNotNull(thisPublicAddress?.let {
            "Internet · this phone · $it" + publicAddressSource?.let { source -> " (observed by $source)" }.orEmpty()
        })
        val privateAddress = thisAddresses.firstOrNull { NetworkOwners.isPrivate(NetworkOwners.bareAddress(it)) }
        val ownNetwork = privateAddress?.let { address ->
            if (address.startsWith("100.")) "a carrier-grade NAT private address; the carrier is not identified by the address alone"
            else "a private local-network address; it does not identify a public owner"
        }
        val thisPhone = Node(
            title = "This phone",
            addresses = ownAddresses,
            note = when {
                ownAddresses.isEmpty() -> "No network address was reported: this phone may be offline."
                thisPublicAddress == null -> "Messages are encrypted here before they leave. Neither STUN probe returned a usable IPv4 endpoint."
                else -> "Messages are encrypted here before they leave. The full Internet endpoint above is what a STUN server observed; VPN, CGNAT or multiple routes can affect it."
            } + ownNetwork?.let { " This phone has $it." }.orEmpty(),
            kind = Node.Kind.THIS_PHONE,
        )
        val otherPhone = Node(
            title = "Other phone",
            addresses = listOfNotNull(peerAddress),
            note = when {
                peerAddress != null -> "The other phone. Only it can decrypt what you send."
                sameWifi -> "On the same Wi-Fi. Its address was not reported to this app, so none is invented here."
                else -> "Over the Internet its address is not given to this app: the relay pairs two separate connections."
            },
            kind = Node.Kind.OTHER_PHONE,
        )
        return if (sameWifi) sameWifiPicture(thisPhone, otherPhone, reach, gateway)
        else relayPicture(thisPhone, otherPhone, relayHost, relayResolved, reach, handshake, gateway, dnsServers, onWifiNetwork)
    }

    private fun sameWifiPicture(thisPhone: Node, otherPhone: Node, reach: Reach, gateway: String?): Picture {
        val router = Node(
            title = "Wi-Fi router",
            addresses = listOfNotNull(gateway?.let { "gateway · $it" }),
            note = if (gateway == null) "Android did not report a gateway. No .1 address is guessed."
                else "The gateway reported by Android for the active Wi-Fi network. It forwards encrypted bytes.",
            kind = Node.Kind.ROUTER,
        )
        val nodes = listOf(thisPhone, router, otherPhone)
        val link = "Wi-Fi · TCP · MLS $MLS_SUITE · end-to-end encrypted"
        return Picture(
            nodes,
            listOf(Link(thisPhone, router, link, true), Link(router, otherPhone, link, true)),
            "Same Wi-Fi, direct between the two phones",
            if (reach == Reach.ONLINE) {
                "No server is involved in this chat path. The router forwards encrypted bytes it cannot read."
            } else {
                "No server is involved in this chat path, but the other phone is not answering its doorbell right now."
            },
        )
    }

    private fun relayPicture(
        thisPhone: Node,
        otherPhone: Node,
        relayHost: String?,
        relayResolved: List<String>,
        reach: Reach,
        handshake: ConnectionFacts.TlsHandshake?,
        gateway: String?,
        dnsServers: List<String>,
        onWifiNetwork: Boolean?,
    ): Picture {
        val host = relayHost ?: NetworkIdentity.relayHost()
        val onWifi = onWifiNetwork == true
        val router = Node(
            title = when (onWifiNetwork) {
                true -> "Wi-Fi router"
                false -> "Mobile network"
                null -> "Network gateway"
            },
            addresses = listOfNotNull(gateway?.let { "gateway · $it" }),
            note = when {
                gateway != null -> "The gateway reported by Android for the active network."
                onWifiNetwork == false -> "Android did not report a gateway for the mobile network."
                else -> "Android did not report a gateway. No address is guessed."
            },
            kind = Node.Kind.ROUTER,
        )
        val dns = Node(
            title = "DNS resolver",
            addresses = dnsServers.map { "configured DNS · $it" } + relayResolved.map { "fresh lookup · $it" },
            note = when {
                relayResolved.isEmpty() -> "$host was looked up, but no fresh answer was available. Android does not report which answer an existing socket selected."
                else -> "Configured DNS servers and a fresh lookup of $host are shown separately. The live socket peer is printed in the Relay box."
            },
            kind = Node.Kind.DNS,
        )
        val relay = Node(
            title = "Relay",
            addresses = listOf("relay · $host") + relayResolved.map { "relay IP · fresh lookup · $it" } + handshakeDetails(handshake),
            note = "The configured Cloudflare Worker hostname. It pairs two connections and forwards MLS-sealed bytes; it cannot read message content, but can observe IP addresses, timing and traffic metadata.",
            kind = Node.Kind.RELAY,
        )
        val nodes = listOf(thisPhone, router, relay, otherPhone)
        val tlsVersion = handshake?.tlsVersion ?: "TLS version not reported"
        val tls = "$tlsVersion · WebSocket · MLS $MLS_SUITE · end-to-end encrypted"
        return Picture(
            nodes,
            listOf(
                Link(thisPhone, router, "${if (onWifi) "Wi-Fi" else if (onWifiNetwork == false) "mobile data" else "network"} · $tlsVersion · WebSocket", true),
                Link(router, relay, tls, true),
                Link(relay, otherPhone, "$tlsVersion · WebSocket · the other phone's own connection", true),
            ),
            "Over the Internet through the relay",
            if (reach == Reach.ONLINE) {
                "There are two separate encrypted connections, one from each phone to the relay. The relay can observe connection metadata such as IP addresses, timing and traffic volume, but cannot read MLS message content. No file is stored on the relay."
            } else {
                "There are two separate encrypted connections, one from each phone to the relay. The other phone is not connected right now, so a message waits for it rather than being stored on the relay."
            },
            lookups = listOf(dns),
        )
    }

    /** Only fields observed on the live relay handshake are printed. */
    fun handshakeDetails(handshake: ConnectionFacts.TlsHandshake?): List<String> {
        if (handshake == null) return emptyList()
        return buildList {
            handshake.remoteAddress?.let { address ->
                val port = handshake.remotePort
                add("connected to · " + formatEndpoint(address, port))
            }
            handshake.localAddress?.let { address ->
                val port = handshake.localPort
                add("local socket · " + formatEndpoint(address, port))
            }
            handshake.tlsVersion?.let { add("TLS · $it") }
            handshake.cipherSuite?.let { add("cipher · $it") }
            handshake.httpProtocol?.let { add("HTTP · $it") }
            handshake.httpStatus?.let { add("handshake · HTTP $it") }
            handshake.server?.let { add("server · $it") }
            handshake.certificateSubject?.let { add("certificate · $it") }
            handshake.certificateIssuer?.let { add("issued by · $it") }
        }
    }

    private fun formatEndpoint(address: String, port: Int?): String =
        if (port == null) address
        else if (address.contains(':') && !address.startsWith('[')) "[$address]:$port"
        else "$address:$port"

    fun lines(picture: Picture, facts: ConnectionFacts): List<String> = buildList {
        add(picture.path)
        picture.nodes.forEachIndexed { index, node ->
            add("${index + 1}. ${node.title}" + if (node.addresses.isEmpty()) "" else ": " + node.addresses.joinToString(" · "))
            add("    ${node.note}")
            picture.links.getOrNull(index)?.let { link ->
                add("    ↓ ${link.protocol}" + if (link.encrypted) " · encrypted" else " · resolver-dependent")
            }
        }
        picture.lookups.forEach { lookup ->
            add("Lookup only — not a message hop: ${lookup.title}" +
                if (lookup.addresses.isEmpty()) "" else ": " + lookup.addresses.joinToString(" · "))
            add("    ${lookup.note}")
        }
        add(picture.secrecy)
        addAll(facts.lines())
    }

    fun protocols(): List<Pair<String, String>> = listOf(
        "Handshake" to "MLS (mls-rs with AWS-LC), suite $MLS_SUITE",
        "Messages" to "MLS application messages, encrypted once for the two phones",
        "Over the Internet" to "TLS WebSocket to the relay, with MLS sealed inside it; the negotiated TLS version is printed from the live handshake",
        "Same Wi-Fi" to "TCP on the private network, with MLS sealed inside it",
        "Call media" to "WebRTC over STUN: " + STUN_SERVERS.joinToString(", ") +
            if (BuildConfig.DIAGNOSTIC_TURN_AVAILABLE)
                " — TURN is used only when the persisted Settings switch is on; the selected pair proves actual relay use"
            else " — no TURN in Secret Message",
        "Stored on the relay" to "Nothing. It forwards bytes and keeps no copy.",
        "Stored on the phones" to "Encrypted, until the message lifetime you chose runs out.",
    )
}
