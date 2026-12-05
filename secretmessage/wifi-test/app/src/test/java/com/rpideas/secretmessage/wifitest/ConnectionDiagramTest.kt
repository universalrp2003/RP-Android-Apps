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
        // Both real addresses are shown, which is the point of the screen.
        assertEquals(listOf("192.168.1.7"), picture.nodes.first().addresses)
        assertEquals(listOf("192.168.1.9"), picture.nodes.last().addresses)
        assertTrue(picture.secrecy.contains("No server"))
    }

    @Test
    fun theInternetRouteShowsRelayAndAddressesButNeverTheeOtherAddress() {
        val picture = overInternet()
        val titles = picture.nodes.map { it.title }
        assertTrue(titles.any { it.contains("Relay") })
        assertTrue(titles.any { it.contains("DNS") })
        // The relay's own name and its resolved address are both visible.
        assertTrue(picture.nodes.any { it.addresses.contains("secretmessage-relay.universalrp2003.workers.dev") })
        assertTrue(picture.nodes.any { it.addresses.contains("104.16.0.1") })
        // The other phone's address is genuinely not known over the Internet, and must not appear.
        assertTrue(picture.nodes.last().addresses.isEmpty())
        assertNull(picture.nodes.last().addresses.firstOrNull())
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
