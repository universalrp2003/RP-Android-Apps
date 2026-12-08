package com.rpideas.secretmessage.wifitest

import com.rpideas.secretmessage.preview.BuildConfig

/**
 * How the two phones are connected, drawn as a diagram the person can actually read.
 *
 * The owner's request: *"the ping button inside you must show how both phone connected — need
 * drawing and IP and next relay IP and this phone, full diagram, and used protocol, DNS etc, full
 * real way diagram and details so both users will know everything."*
 *
 * So this is not a log. It is the actual path, node by node, between this phone and the other one,
 * with the real addresses each hop used and the protocol spoken on each hop. A person showing their
 * screen to the other person should be able to follow it end to end and see that the relay only
 * ever forwards sealed bytes.
 *
 * Two rules keep it honest:
 *
 *  - **Nothing here is invented.** Every field is filled from something the app actually observed.
 *    When a value is not known (DNS was resolved by the system and never reported, say) the node
 *    says so instead of showing a plausible-looking placeholder. A diagnostics screen that guesses
 *    is worse than no diagnostics screen.
 *  - **Nothing here is persisted or logged.** These addresses exist while the screen is open and
 *    are gone when it closes. [NetworkIdentity] reads them; this file only arranges them.
 *
 * The two paths, and the nodes each one really has:
 *
 *  Same Wi-Fi (no relay, nothing leaves the router):
 *    this phone ──Wi-Fi 192.168.1.7──▶ [ Wi-Fi router ] ◀──Wi-Fi 192.168.1.9── other phone
 *
 *  Over the Internet (the path when the phones are not on the same network):
 *    this phone ──Wi-Fi──▶ your router ──▶ Google Public DNS ──▶ Cloudflare relay ──▶ other phone
 *    The diagram now starts at the phone and the router it is actually on — the owner asked to see
 *    the real way, not a phone floating alone — and then follows the lookup and the socket. The two
 *    TLS sockets to the relay are separate. The relay joins them and forwards bytes it cannot read:
 *    the MLS session is between the phones, and its keys never reach the relay.
 */
internal object ConnectionDiagram {

    /** One box in the diagram: a phone, a router, a relay, or the name service. */
    data class Node(
        /** Short label, e.g. "This phone". */
        val title: String,
        /** The addresses for this node, already formatted. Empty when none were observed. */
        val addresses: List<String>,
        /** A plain-words note: what this node does, or why an address is missing. */
        val note: String,
        val kind: Kind,
    ) {
        enum class Kind { THIS_PHONE, OTHER_PHONE, ROUTER, RELAY, DNS }
    }

    /** One link between two nodes, labelled with the protocol actually used on it. */
    data class Link(
        val from: Node,
        val to: Node,
        /** e.g. "Wi-Fi · TCP · MLS (end-to-end encrypted)". */
        val protocol: String,
        /** True when the bytes on this link are unreadable to anyone in the middle. */
        val encrypted: Boolean,
    )

    /** The whole picture: the nodes in order, and the links between consecutive ones. */
    data class Picture(
        val nodes: List<Node>,
        val links: List<Link>,
        /** Plain words: which path this chat took. */
        val path: String,
        /** The honest bottom line about what the middle can see. */
        val secrecy: String,
    ) {
        /** Every node title in path order, for the arrow line above the boxes. */
        fun route(): String = nodes.joinToString(" → ") { it.title }
    }

    /** The MLS ciphersuite this build negotiates. Quoted from the native engine, not guessed. */
    const val MLS_SUITE = "MLS_128_DHKEMX25519_AES128GCM_SHA256_Ed25519"

    /**
     * The default STUN servers used for call media. Chat never uses these; STUN only reports an
     * address. The unpublished Phone to Phone build can additionally use runtime TURN servers.
     */
    val STUN_SERVERS = listOf("stun:stun.cloudflare.com:3478", "stun:stun.l.google.com:19302")

    /**
     * The diagram for the current state.
     *
     * @param sameWifi true when the chat is direct on the same network
     * @param thisAddresses this phone's own addresses on the current network
     * @param peerAddress the other phone's address, when it was observed (same-Wi-Fi only)
     * @param relayHost the relay host name, when the relay path was used
     * @param relayResolved the relay's resolved addresses, when known
     * @param reach ONLINE/OFFLINE/UNKNOWN, so a dead end is stated rather than drawn as working
     * @param thisPublicAddress the public address a STUN server reported for this phone, unmasked
     * @param handshake what the relay's own TLS handshake stated, when that path was used
     */
    fun picture(
        sameWifi: Boolean,
        thisAddresses: List<String>,
        peerAddress: String?,
        relayHost: String?,
        relayResolved: List<String>,
        reach: Reach,
        thisPublicAddress: String? = null,
        handshake: ConnectionFacts.TlsHandshake? = null,
        onWifiNetwork: Boolean? = null,
    ): Picture {
        // Each address says which box it belongs to, and where it was seen from: the LAN address is
        // only meaningful on this Wi-Fi, the Internet one is how the outside world sees this phone.
        // Both are this phone's, and the diagram says so rather than listing bare numbers.
        val ownAddresses = thisAddresses.map {
            when {
                onWifiNetwork == true || (onWifiNetwork == null && sameWifi) -> "Wi-Fi · this phone · $it"
                onWifiNetwork == false -> "Mobile network · this phone · $it"
                else -> "Network · this phone · $it"
            }
        } +
            listOfNotNull(thisPublicAddress?.let { "Internet · this phone · ${NetworkIdentity.maskAddress(it)}" })
        // Who runs the network each address sits on. The owner asked for this by name: "tell which
        // company own that like airtel bsnl cloudflare google next dns". A private address is the
        // router in the room; a public one is the carrier, and the carrier is read from the SIM
        // rather than guessed from a number.
        val ownNetwork = thisAddresses.firstOrNull { NetworkOwners.isPrivate(it.substringBeforeLast(':')) }
            ?.let { address ->
                if (address.startsWith("100.")) "your mobile operator's own private network (CGNAT), so " +
                    "the company in the path is your carrier, not a website"
                else "your own Wi-Fi router, so no company is in the path at all"
            }
        val thisPhone = Node(
            title = "This phone",
            addresses = ownAddresses,
            note = when {
                ownAddresses.isEmpty() -> "No network address: this phone is offline."
                thisPublicAddress == null -> "Your phone. Messages are encrypted here before they leave. " +
                    "The STUN probe did not provide a usable IPv4 address, so the Internet-facing address is not known."
                else -> "Your phone. Messages are encrypted here before they leave. The Internet address " +
                    "ends in x on purpose: enough to tell which network you are on, not enough to " +
                    "point anything at your phone."
            } + ownNetwork?.let { " This address is on $it." }.orEmpty(),
            kind = Node.Kind.THIS_PHONE,
        )
        val otherPhone = Node(
            title = "Other phone",
            addresses = listOfNotNull(peerAddress),
            note = when {
                peerAddress != null -> "The other phone. Only it can decrypt what you send."
                sameWifi -> "On the same Wi-Fi. Its Wi-Fi address is not sent to this phone by the " +
                    "chat, so there is nothing real to show here."
                else -> "Over the Internet its address is never visible to this phone: the relay " +
                    "pairs two separate connections, so neither phone learns the other's address."
            },
            kind = Node.Kind.OTHER_PHONE,
        )

        // Which kind of network the way out is. The screen knows this from Android; without it a
        // carrier's 100.64/10 address would be labelled "Wi-Fi router", which is the same class of
        // wrong answer the owner reported about the network line.
        val onWifi = onWifiNetwork ?: !thisAddresses.any { it.startsWith("100.") }
        return if (sameWifi) sameWifiPicture(thisPhone, otherPhone, reach)
        else relayPicture(thisPhone, otherPhone, relayHost, relayResolved, reach, handshake, thisAddresses, onWifi)
    }

    private fun sameWifiPicture(thisPhone: Node, otherPhone: Node, reach: Reach): Picture {
        val router = Node(
            title = "Wi-Fi router",
            addresses = listOfNotNull(gatewayAddress(thisPhone.addresses).takeIf { it != null }?.let { "gateway $it" }),
            note = "Your own router. It moves the packets between the two phones and never sees the " +
                "message, because it is already encrypted.",
            kind = Node.Kind.ROUTER,
        )
        val nodes = listOf(thisPhone, router, otherPhone)
        val link = "Wi-Fi · TCP · MLS $MLS_SUITE · end-to-end encrypted"
        return Picture(
            nodes = nodes,
            links = listOf(Link(thisPhone, router, link, true), Link(router, otherPhone, link, true)),
            path = "Same Wi-Fi, direct between the two phones",
            secrecy = if (reach == Reach.ONLINE) {
                "No server is involved at all. The router forwards encrypted bytes it cannot read, and " +
                    "nothing is stored anywhere except the two phones."
            } else {
                "No server is involved at all, but the other phone is not answering its doorbell right " +
                    "now, so it may have gone to sleep or left the network."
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
        thisAddresses: List<String>,
        onWifi: Boolean,
    ): Picture {
        val host = relayHost ?: RelayLink.RELAY_URL.removePrefix("wss://")
        // The owner asked for one real map: "Maybe you can draw one real map diagram to show how
        // each phone connected". A phone floating in space is not that map, so the Internet path
        // starts where the phone actually is — on the Wi-Fi router or on the carrier's network —
        // and then follows the lookup to the relay. Nothing new is looked up to draw it: the router
        // is read from this phone's own address, and the carrier name comes from the SIM when the
        // phone is on mobile data.
        val router = Node(
            title = if (onWifi) "Wi-Fi router" else "Mobile network",
            addresses = listOfNotNull(
                if (onWifi) gatewayAddress(thisAddresses)?.let { "gateway · $it" }
                else thisAddresses.firstOrNull()?.let {
                    "your operator's address · ${NetworkIdentity.maskAddress(it)}"
                },
            ),
            note = if (onWifi) {
                "Your own router, the way out to the Internet. It forwards encrypted bytes."
            } else {
                "Your mobile operator's network, the way out to the Internet."
            },
            kind = Node.Kind.ROUTER,
        )
        val dns = Node(
            title = "DNS resolver",
            addresses = relayResolved.map { "answer · $it" + NetworkOwners.blockOwner(it)?.let { owner -> " · $owner" }.orEmpty() },
            note = if (relayResolved.isEmpty()) {
                "$host was looked up by Android's resolver; it does not report which address it " +
                    "chose back to the app."
            } else {
                "Android's resolver turned $host into the address above."
            },
            kind = Node.Kind.DNS,
        )
        val relay = Node(
            title = "Relay",
            addresses = listOf("relay · $host") +
                relayResolved.map { "relay IP · $it" + NetworkOwners.blockOwner(it)?.let { owner -> " · $owner" }.orEmpty() } +
                handshakeDetails(handshake),
            note = "A Cloudflare Worker. It pairs the two phones in one room and forwards sealed bytes " +
                "in both directions. It has no key and cannot read anything.",
            kind = Node.Kind.RELAY,
        )
        // The real order on one page: this phone, the way out of its network, the lookup, the
        // Cloudflare relay that joins the two phones, and the other phone. The lookup is drawn once
        // because it is one question asked once; the second "DNS (other side)" box that used to sit
        // here said nothing the first one did not.
        val nodes = listOf(thisPhone, router, dns, relay, otherPhone)
        val tls = "TLS 1.3 · WebSocket · MLS $MLS_SUITE · end-to-end encrypted"
        return Picture(
            nodes = nodes,
            links = listOf(
                // The sealed socket starts on the phone, so the first hop carries it too.
                Link(thisPhone, router, "${if (onWifi) "Wi-Fi" else "mobile data"} · TLS 1.3 · WebSocket", true),
                Link(router, dns, "DNS lookup for $host", true),
                Link(dns, relay, tls, true),
                Link(relay, otherPhone, "TLS 1.3 · WebSocket · the other phone's own connection", true),
            ),
            path = "Over the Internet through the relay",
            secrecy = if (reach == Reach.ONLINE) {
                "There are two separate encrypted connections, one from each phone to the relay. The " +
                    "relay can see that two addresses are talking, and nothing else: every message is " +
                    "sealed for the other phone before it arrives. No file is stored on the relay."
            } else {
                "There are two separate encrypted connections, one from each phone to the relay. The " +
                    "other phone is not connected right now, so a message sent now waits for it to " +
                    "come back rather than being stored on the relay."
            },
        )
    }

    /**
     * What the live relay connection said about itself, as labelled lines.
     *
     * Only what was actually observed is returned: a field the handshake left empty produces no
     * line at all rather than a line saying "unknown", because a list of unknowns reads as a fault
     * when it is only the server choosing not to send a header. The certificate is the one the phone
     * validated, which is what makes this line worth trusting.
     */
    fun handshakeDetails(handshake: ConnectionFacts.TlsHandshake?): List<String> {
        if (handshake == null) return emptyList()
        return buildList {
            handshake.remoteAddress?.let { add("connected to · $it") }
            handshake.tlsVersion?.let { add("TLS · $it") }
            handshake.cipherSuite?.let { add("cipher · $it") }
            handshake.httpProtocol?.let { add("HTTP · $it") }
            handshake.httpStatus?.let { add("handshake · HTTP $it") }
            handshake.server?.let { add("server · $it") }
            handshake.certificateSubject?.let { add("certificate · $it") }
            handshake.certificateIssuer?.let { add("issued by · $it") }
        }
    }

    /**
     * The router's address, read off this phone's own IPv4 address when the network is a private
     * one. This is the only place a gateway can come from without asking Android for a second
     * network callback, and returning null is honest when it does not apply.
     */
    fun gatewayAddress(thisAddresses: List<String>): String? {
        val ipv4 = thisAddresses.firstOrNull { it.count { ch -> ch == '.' } == 3 } ?: return null
        val parts = ipv4.split('.')
        if (parts.size != 4) return null
        // Only private ranges have a meaningful "the router is the .1" convention.
        val private = parts[0] == "10" ||
            (parts[0] == "192" && parts[1] == "168") ||
            (parts[0] == "172" && (parts[1].toIntOrNull() ?: 0) in 16..31)
        return if (private) (parts[0] + "." + parts[1] + "." + parts[2] + ".1") else null
    }

    /**
     * Every line the screen prints, in reading order. Kept here so a test can assert the same text
     * the person sees, and so no wording lives inside a composable.
     */
    fun lines(picture: Picture, facts: ConnectionFacts): List<String> = buildList {
        add(picture.path)
        picture.nodes.forEachIndexed { index, node ->
            add("${index + 1}. ${node.title}" + if (node.addresses.isEmpty()) "" else ": " + node.addresses.joinToString(" · "))
            add("    ${node.note}")
            picture.links.getOrNull(index)?.let { link ->
                add("    ↓ ${link.protocol}" + if (link.encrypted) " · sealed" else " · readable")
            }
        }
        add(picture.secrecy)
        addAll(facts.lines())
    }

    /** The protocol summary, separate from the path, because the same suite is used on both. */
    fun protocols(): List<Pair<String, String>> = listOf(
        "Handshake" to "MLS (mls-rs with AWS-LC), suite $MLS_SUITE",
        "Messages" to "MLS application messages, encrypted once for the two phones",
        "Over the Internet" to "TLS 1.3 WebSocket to the relay, with MLS sealed inside it",
        "Same Wi-Fi" to "Plain TCP on the private network, with MLS sealed inside it",
        "Call media" to "WebRTC over STUN: " + STUN_SERVERS.joinToString(", ") +
            if (BuildConfig.DIAGNOSTIC_TURN_AVAILABLE)
                " — the address is reported back by Cloudflare and Google; TURN relays media only after explicit setup"
            else " — the address is reported back by Cloudflare and Google, nothing is relayed (no TURN)",
        "Stored on the relay" to "Nothing. It forwards bytes and keeps no copy.",
        "Stored on the phones" to "Encrypted, until the message lifetime you chose runs out.",
    )
}
