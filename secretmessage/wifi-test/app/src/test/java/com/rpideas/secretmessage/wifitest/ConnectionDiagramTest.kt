package com.rpideas.secretmessage.wifitest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The connection diagram: what it draws, and what it refuses to invent.
 *
 * The owner asked to see "how both phone connected, drawing and IP and next relay IP and this
 * phone, full diagram, and used protocol, DNS etc, full real way". A diagram is only worth showing
 * if every box on it is true, so these tests are about honesty as much as layout.
 */
class ConnectionDiagramTest {

    private fun sameWifi(reach: Reach = Reach.ONLINE) =
        ConnectionDiagram.picture(
            sameWifi = true,
            thisAddresses = listOf("192.168.1.7"),
            peerAddress = "192.168.1.9",
            relayHost = null,
            relayResolved = emptyList(),
            reach = reach,
            onWifiNetwork = true,
        )

    private fun overInternet(
        reach: Reach = Reach.ONLINE,
        resolved: List<String> = listOf("104.16.0.1"),
    ) = ConnectionDiagram.picture(
        sameWifi = false,
        thisAddresses = listOf("10.0.5.22"),
        peerAddress = null,
        relayHost = "secretmessage-relay.universalrp2003.workers.dev",
        relayResolved = resolved,
        reach = reach,
        handshake = ConnectionFacts.TlsHandshake(tlsVersion = "TLSv1.3", remoteAddress = "104.16.0.1"),
        onWifiNetwork = true,
    )

    @Test
    fun theSameWifiRouteIsPhoneRouterPhoneWithNoServer() {
        val picture = sameWifi()
        // No relay and no DNS: on the same Wi-Fi there is nothing in the middle but the router.
        assertEquals(listOf("This phone", "Wi-Fi router", "Other phone"), picture.nodes.map { it.title })
        assertFalse(picture.nodes.any { it.kind == ConnectionDiagram.Node.Kind.RELAY })
        assertFalse(picture.nodes.any { it.kind == ConnectionDiagram.Node.Kind.DNS })
        // Both real addresses are shown, each labelled with the phone it belongs to. The owner
        // could not tell whose address was whose when they were bare numbers.
        assertEquals(listOf("Wi-Fi · this phone · 192.168.1.7"), picture.nodes.first().addresses)
        assertEquals(listOf("192.168.1.9"), picture.nodes.last().addresses)
        assertTrue(picture.secrecy.contains("No server"))
    }

    @Test
    fun theInternetRouteShowsRelayAndAddressesButNeverTheeOtherAddress() {
        val picture = overInternet()
        val titles = picture.nodes.map { it.title }
        assertTrue(titles.any { it.contains("Relay") })
        assertFalse(titles.any { it.contains("DNS") })
        assertEquals(1, picture.lookups.count { it.kind == ConnectionDiagram.Node.Kind.DNS })
        // The relay's own name and its resolved address are both visible, and labelled as the
        // relay's rather than left as bare numbers next to this phone's.
        assertTrue(picture.nodes.any { it.addresses.contains("relay · secretmessage-relay.universalrp2003.workers.dev") })
        // A fresh lookup is labelled as such; ownership evidence lives in the separate RDAP card.
        assertTrue(picture.nodes.any { it.addresses.contains("relay IP · fresh lookup · 104.16.0.1") })
        // The other phone's address is genuinely not known over the Internet, and must not appear.
        assertTrue(picture.nodes.last().addresses.isEmpty())
        assertNull(picture.nodes.last().addresses.firstOrNull())
    }

    @Test
    fun theInternetRouteIsOneRealPathFromThisPhoneToTheOther() {
        // The owner asked for one real map: "draw one real map diagram to show how each phone
        // connected". The order is the order on the wire: phone, its way out, the lookup, the
        // Cloudflare relay, the other phone.
        val picture = overInternet()
        assertEquals(
            listOf("This phone", "Wi-Fi router", "Relay", "Other phone"),
            picture.nodes.map { it.title },
        )
        // One arrow per real message hop. DNS is a side lookup, not a forwarding hop.
        assertEquals(picture.nodes.size - 1, picture.links.size)
        assertTrue(picture.links[1].protocol.contains("WebSocket"))
        assertFalse(picture.route().contains("DNS"))
    }

    @Test
    fun theWayOutIsNamedFromTheNetworkAndroidReports() {
        // A phone on mobile data goes out through its carrier, not through a Wi-Fi router that is
        // not in the path. Guessing from the address alone cannot tell these apart.
        val mobile = ConnectionDiagram.picture(
            sameWifi = false,
            thisAddresses = listOf("100.99.40.211"),
            peerAddress = null,
            relayHost = "secretmessage-relay.universalrp2003.workers.dev",
            relayResolved = listOf("104.16.0.1"),
            reach = Reach.ONLINE,
            gateway = "100.99.40.1",
            onWifiNetwork = false,
        )
        assertEquals("Mobile network", mobile.nodes[1].title)
        assertEquals("gateway · 100.99.40.1", mobile.nodes[1].addresses.first())
    }

    @Test
    fun theLookupIsDrawnOnceNotTwice() {
        // The second "DNS (other side)" box said nothing the first one did not: it is one question,
        // asked once, and a name with two answers.
        val picture = overInternet()
        assertEquals(1, picture.lookups.count { it.kind == ConnectionDiagram.Node.Kind.DNS })
    }

    @Test
    fun theRelayIsDescribedAsUnableToReadAnything() {
        val picture = overInternet()
        assertTrue(picture.secrecy.contains("cannot read"))
        assertTrue(picture.secrecy.contains("No file is stored"))
        val relay = picture.nodes.first { it.kind == ConnectionDiagram.Node.Kind.RELAY }
        assertTrue(relay.note.contains("cannot read"))
    }

    @Test
    fun everyLinkCarriesTheRealProtocolAndEncryptionIsStated() {
        listOf(sameWifi(), overInternet()).forEach { picture ->
            assertTrue(picture.links.isNotEmpty())
            picture.links.forEach { link -> assertTrue(link.protocol.isNotBlank()) }
        }
        // Every main message link is encrypted. DNS evidence is separate and explicitly a lookup.
        assertTrue(overInternet().links.all { it.encrypted })
        assertTrue(overInternet().lookups.single().note.contains("fresh lookup"))
        assertTrue(sameWifi().links.first().protocol.contains(ConnectionDiagram.MLS_SUITE))
        assertTrue(overInternet().links.first().protocol.contains("TLSv1.3"))
    }

    @Test
    fun anUnknownRelayAddressSaysSoInsteadOfGuessing() {
        val picture = overInternet(resolved = emptyList())
        val dns = picture.lookups.first { it.kind == ConnectionDiagram.Node.Kind.DNS }
        assertTrue(dns.addresses.isEmpty())
        // It must admit the gap rather than show a plausible number.
        assertTrue(dns.note.contains("does not report"))
    }

    @Test
    fun thisPhonesPublicAddressIsShownInFullAndLabelled() {
        val picture = ConnectionDiagram.picture(
            sameWifi = true,
            thisAddresses = listOf("192.168.1.7"),
            peerAddress = null,
            relayHost = null,
            relayResolved = emptyList(),
            reach = Reach.ONLINE,
            thisPublicAddress = "203.0.113.44:51234",
            publicAddressSource = "stun.cloudflare.com",
        )
        val own = picture.nodes.first().addresses
        assertTrue(own.contains("Internet · this phone · 203.0.113.44:51234 (observed by stun.cloudflare.com)"))
    }

    @Test
    fun noStunAnswerIsStatedRatherThanFaked() {
        val picture = ConnectionDiagram.picture(
            sameWifi = true,
            thisAddresses = listOf("192.168.1.7"),
            peerAddress = null,
            relayHost = null,
            relayResolved = emptyList(),
            reach = Reach.ONLINE,
            thisPublicAddress = null,
        )
        // No public address means the note says so; it must never fall back to the LAN address.
        assertTrue(picture.nodes.first().note.contains("Neither STUN probe returned a usable IPv4 endpoint"))
        assertFalse(picture.nodes.first().addresses.any { it.startsWith("Internet · ") })
    }

    @Test
    fun maskingRemainsOnlyAnOptionalHelper() {
        assertEquals("203.0.113.x", NetworkIdentity.maskAddress("203.0.113.44:51234"))
        assertEquals("203.0.113.x", NetworkIdentity.maskAddress("203.0.113.44"))
        assertEquals("x.x.x.x", NetworkIdentity.maskAddress("2001:db8::1"))
        assertEquals("x.x.x.x", NetworkIdentity.maskAddress("not an address"))
    }

    @Test
    fun anUnknownPeerAddressIsStatedRatherThanLeftBlank() {
        // The chat does not currently report the far end of the same-Wi-Fi socket, so the common
        // case on a real phone is "no address captured". That must read as a sentence, not a gap.
        val picture = ConnectionDiagram.picture(
            sameWifi = true,
            thisAddresses = listOf("192.168.1.7"),
            peerAddress = null,
            relayHost = null,
            relayResolved = emptyList(),
            reach = Reach.ONLINE,
        )
        val other = picture.nodes.last()
        assertTrue(other.addresses.isEmpty())
        // org.junit.Assert.assertFalse/assertTrue take no message argument; the reason is the name.
        assertTrue(other.note.contains("not reported to this app"))
    }

    @Test
    fun theRelayHandshakeIsShownFieldByField() {
        val handshake = ConnectionFacts.TlsHandshake(
            httpStatus = 101,
            httpProtocol = "HTTP_1_1",
            server = "cloudflare",
            tlsVersion = "TLSv1.3",
            cipherSuite = "TLS_AES_128_GCM_SHA256",
            certificateSubject = "CN=*.workers.dev",
            certificateIssuer = "CN=Cloudflare Inc ECC CA-3",
            remoteAddress = "104.16.0.1",
        )
        val lines = ConnectionDiagram.handshakeDetails(handshake)
        // Everything the live handshake stated is on the screen, labelled.
        assertTrue(lines.contains("connected to · 104.16.0.1"))
        assertTrue(lines.contains("TLS · TLSv1.3"))
        assertTrue(lines.contains("cipher · TLS_AES_128_GCM_SHA256"))
        assertTrue(lines.contains("HTTP · HTTP_1_1"))
        assertTrue(lines.contains("handshake · HTTP 101"))
        assertTrue(lines.contains("server · cloudflare"))
        assertTrue(lines.contains("certificate · CN=*.workers.dev"))
        assertTrue(lines.contains("issued by · CN=Cloudflare Inc ECC CA-3"))
    }

    @Test
    fun aSilentHandshakeShowsNothingRatherThanUnknowns() {
        // A server that sends no Server header must produce no line at all: a row of "unknown"
        // reads as a fault when it is only the server choosing to be quiet.
        val lines = ConnectionDiagram.handshakeDetails(ConnectionFacts.TlsHandshake(httpStatus = 101))
        assertEquals(listOf("handshake · HTTP 101"), lines)
        assertTrue(ConnectionDiagram.handshakeDetails(null).isEmpty())
    }

    @Test
    fun theRelayNodeCarriesTheHandshakeDetail() {
        val picture = ConnectionDiagram.picture(
            sameWifi = false,
            thisAddresses = listOf("192.168.1.7"),
            peerAddress = null,
            relayHost = "secretmessage-relay.universalrp2003.workers.dev",
            relayResolved = listOf("104.16.0.1"),
            reach = Reach.ONLINE,
            handshake = ConnectionFacts.TlsHandshake(tlsVersion = "TLSv1.3", remoteAddress = "104.16.0.1"),
        )
        val relay = picture.nodes.first { it.kind == ConnectionDiagram.Node.Kind.RELAY }
        assertTrue(relay.addresses.contains("TLS · TLSv1.3"))
        assertTrue(relay.addresses.contains("connected to · 104.16.0.1"))
    }

    @Test
    fun theOfflinePhoneIsNotDrawnAsConnected() {
        val picture = sameWifi(Reach.OFFLINE)
        assertTrue(picture.secrecy.contains("not answering"))
        val off = ConnectionDiagram.picture(
            sameWifi = false,
            thisAddresses = emptyList(),
            peerAddress = null,
            relayHost = "secretmessage-relay.universalrp2003.workers.dev",
            relayResolved = emptyList(),
            reach = Reach.OFFLINE,
        )
        assertTrue(off.nodes.first().note.contains("offline"))
    }

    @Test
    fun theRouterAddressComesFromAndroidRatherThanAOneGuess() {
        val picture = ConnectionDiagram.picture(
            sameWifi = true,
            thisAddresses = listOf("192.168.10.100"),
            peerAddress = null,
            relayHost = null,
            relayResolved = emptyList(),
            reach = Reach.ONLINE,
            gateway = "192.168.10.254",
        )
        assertEquals(listOf("gateway · 192.168.10.254"), picture.nodes[1].addresses)
        val unknown = ConnectionDiagram.picture(
            sameWifi = true,
            thisAddresses = listOf("192.168.10.100"),
            peerAddress = null,
            relayHost = null,
            relayResolved = emptyList(),
            reach = Reach.ONLINE,
        )
        assertTrue(unknown.nodes[1].addresses.isEmpty())
        assertTrue(unknown.nodes[1].note.contains("No .1 address is guessed"))
    }

    @Test
    fun theProtocolListNamesWhatIsReallyUsed() {
        val protocols = ConnectionDiagram.protocols().associate { it.first to it.second }
        assertTrue(protocols.getValue("Handshake").contains(ConnectionDiagram.MLS_SUITE))
        assertTrue(protocols.getValue("Call media").contains("stun:stun.cloudflare.com:3478"))
        assertTrue(protocols.getValue("Call media").contains("TURN"))
        assertTrue(protocols.getValue("Stored on the relay").startsWith("Nothing"))
        // A message is never stored on a server; the phones are the only place it exists.
        assertTrue(protocols.getValue("Stored on the phones").contains("Encrypted"))
    }

    @Test
    fun theRouteLineAndDetailLinesReadInOrder() {
        val picture = sameWifi()
        assertEquals("This phone → Wi-Fi router → Other phone", picture.route())
        val lines = ConnectionDiagram.lines(picture, ConnectionFacts(sameWifi = true))
        assertEquals(picture.path, lines.first())
        assertTrue(lines.any { it.contains("192.168.1.7") })
        assertTrue(lines.any { it.contains("192.168.1.9") })
    }

    @Test
    fun theRelayHostIsShownWithoutTheUrlScheme() {
        assertEquals("secretmessage-relay.universalrp2003.workers.dev",
            NetworkIdentity.relayHost("wss://secretmessage-relay.universalrp2003.workers.dev"))
        assertEquals("secretmessage-relay.universalrp2003.workers.dev",
            NetworkIdentity.relayHost("wss://secretmessage-relay.universalrp2003.workers.dev/v1/rooms/abc"))
    }
}
