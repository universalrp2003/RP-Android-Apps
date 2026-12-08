package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class PublicDnsTest {
    @Test
    fun iceUrlsYieldOnlyTheirHostname() {
        assertEquals("standard.relay.metered.ca", PublicDns.hostFromIceUrl("turn:standard.relay.metered.ca:80"))
        assertEquals("standard.relay.metered.ca", PublicDns.hostFromIceUrl("turns:standard.relay.metered.ca:443?transport=tcp"))
        assertNull(PublicDns.hostFromIceUrl("turn:user:password@example.com:80"))
        assertNull(PublicDns.hostFromIceUrl("candidate:raw string"))
    }

    @Test
    fun addressValidationRejectsImpossibleIpv4AndCredentialText() {
        assertTrue(PublicDns.isIpLiteral("104.16.0.1"))
        assertTrue(PublicDns.isIpLiteral("2001:db8::1"))
        assertFalse(PublicDns.isIpLiteral("999.1.1.1"))
        assertFalse(PublicDns.isIpLiteral("username"))
        assertFalse(PublicDns.isIpLiteral("104.16.0.1:50000"))
    }

    @Test
    fun hostnameValidationIsBoundedAndDoesNotAcceptUrls() {
        assertTrue(PublicDns.isHostname("secretmessage-relay.universalrp2003.workers.dev"))
        assertTrue(PublicDns.isHostname("stun.cloudflare.com"))
        assertFalse(PublicDns.isHostname("https://example.com"))
        assertFalse(PublicDns.isHostname("bad host"))
        assertFalse(PublicDns.isHostname(""))
    }
}
