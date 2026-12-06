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
        assertTrue(titles.any { it.contains("DNS") })
        // The relay's own name and its resolved address are both visible, and labelled as the
        // relay's rather than left as bare numbers next to this phone's.
        assertTrue(picture.nodes.any { it.addresses.contains("relay · secretmessage-relay.universalrp2003.workers.dev") })
        // The company that owns the address is now named on the same line, because the owner asked
        // to be told who owns each address (report 12).
        assertTrue(picture.nodes.any { it.addresses.contains("relay IP · 104.16.0.1 · Cloudflare") })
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
            listOf("This phone", "Wi-Fi router", "DNS resolver", "Relay", "Other phone"),
            picture.nodes.map { it.title },
        )
        // One arrow per hop, so every step has its own protocol line.
        assertEquals(picture.nodes.size - 1, picture.links.size)
        assertEquals("DNS lookup for secretmessage-relay.universalrp2003.workers.dev", picture.links[1].protocol)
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
            onWifiNetwork = false,
        )
        assertEquals("Mobile network", mobile.nodes[1].title)
        // The carrier address is masked the same way the public address is: three groups, last one
        // replaced by x, so the box names the network without pointing at the phone.
        assertEquals("your operator's address · 100.99.40.x", mobile.nodes[1].addresses.first())
    }

    @Test
    fun theLookupIsDrawnOnceNotTwice() {
        // The second "DNS (other side)" box said nothing the first one did not: it is one question,
        // asked once, and a name with two answers.
        val picture = overInternet()
        assertEquals(1, picture.nodes.count { it.kind == ConnectionDiagram.Node.Kind.DNS })
    }

    @Test
    fun theRelayIsDescribedAsUnableToReadAnything() {
        val picture = overInternet()
        assertTrue(picture.secrecy.contains("sealed"))
        assertTrue(picture.secrecy.contains("No file is stored"))
        val relay = picture.nodes.first { it.kind == ConnectionDiagram.Node.Kind.RELAY }
        assertTrue(relay.note.contains("cannot read"))
    }

    @Test
    fun everyLinkCarriesTheRealProtocolAndIsMarkedSealed() {
        listOf(sameWifi(), overInternet()).forEach { picture ->
            assertTrue(picture.links.isNotEmpty())
            picture.links.forEach { link ->
                assertTrue("a link must name its protocol", link.protocol.isNotBlank())
                assertTrue("every link is end-to-end encrypted", link.encrypted)
            }
        }
        // The MLS suite this build actually negotiates, not a generic word.
        assertTrue(sameWifi().links.first().protocol.contains(ConnectionDiagram.MLS_SUITE))
        assertTrue(overInternet().links.first().protocol.contains("TLS 1.3"))
    }

    @Test
    fun anUnknownRelayAddressSaysSoInsteadOfGuessing() {
        val picture = overInternet(resolved = emptyList())
        val dns = picture.nodes.first { it.kind == ConnectionDiagram.Node.Kind.DNS }
        assertTrue(dns.addresses.isEmpty())
        // It must admit the gap rather than show a plausible number.
        assertTrue(dns.note.contains("does not report"))
    }

    @Test
    fun thisPhonesPublicAddressIsShownMaskedAndLabelled() {
        val picture = ConnectionDiagram.picture(
            sameWifi = true,
            thisAddresses = listOf("192.168.1.7"),
            peerAddress = null,
            relayHost = null,
            relayResolved = emptyList(),
            reach = Reach.ONLINE,
            thisPublicAddress = "203.0.113.44:51234",
        )
        val own = picture.nodes.first().addresses
        // The real address is still there — the owner asked for the real IP — but the last group is
        // x, as they also asked, so a screenshot cannot be used to reach the phone.
        assertTrue(own.contains("Internet · this phone · 203.0.113.x"))
        assertFalse(own.any { it.contains("203.0.113.44") })
        // org.junit.Assert.assertFalse takes no message: the reason goes in the test name.
        assertFalse(own.any { it.contains(":51234") })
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
        assertTrue(picture.nodes.first().note.contains("STUN probe did not provide a usable IPv4 address"))
        assertFalse(picture.nodes.first().addresses.any { it.startsWith("Internet · ") })
    }

    @Test
    fun aPublicAddressKeepsItsNetworkAndLosesItsLastGroup() {
        // The owner asked for the real IP and then for it to be hidden: enough to tell which
        // network, not enough to reach the phone. The port goes with it.
        assertEquals("203.0.113.x", NetworkIdentity.maskAddress("203.0.113.44:51234"))
        assertEquals("203.0.113.x", NetworkIdentity.maskAddress("203.0.113.44"))
        // Anything that is not a plain IPv4 literal is hidden completely rather than half-shown.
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
        assertTrue(other.note.contains("not sent to this phone"))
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
    fun theRouterAddressIsReadFromThePrivateRangeOrLeftOut() {
        assertEquals("192.168.1.1", ConnectionDiagram.gatewayAddress(listOf("192.168.1.7")))
        assertEquals("10.4.9.1", ConnectionDiagram.gatewayAddress(listOf("10.4.9.33")))
        assertEquals("172.16.3.1", ConnectionDiagram.gatewayAddress(listOf("172.16.3.5")))
        // A public address has no router convention worth inventing.
        assertNull(ConnectionDiagram.gatewayAddress(listOf("203.0.113.9")))
        assertNull(ConnectionDiagram.gatewayAddress(emptyList()))
    }

    @Test
    fun theProtocolListNamesWhatIsReallyUsed() {
        val protocols = ConnectionDiagram.protocols().associate { it.first to it.second }
        assertTrue(protocols.getValue("Handshake").contains(ConnectionDiagram.MLS_SUITE))
        assertTrue(protocols.getValue("Call media").contains("stun:stun.cloudflare.com:3478"))
        assertTrue(protocols.getValue("Call media").contains("no TURN"))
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
