package com.universalrp.smsguard

import com.universalrp.smsguard.engine.LinkScanCachePolicy
import com.universalrp.smsguard.engine.LinkSecurityScanner
import com.universalrp.smsguard.engine.LinkVerdict
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress

class LinkHardeningTest {
    private class Transport(
        private val reachable: Boolean = true,
        private val status: Int = 200,
        private val blocked: Boolean = false,
        private val browsing: Boolean? = false,
    ) : LinkSecurityScanner.NetworkTransport {
        var browsingUrl: String? = null
        override fun resolveRedirectsHeaderOnly(startUrl: String, maxHops: Int): LinkSecurityScanner.RedirectProbeResult =
            LinkSecurityScanner.RedirectProbeResult(
                reachable = reachable, finalUrl = startUrl, statusCode = status,
                contentType = "text/html", contentDisposition = null, blockedPrivateHost = blocked,
            )
        override fun queryDohThreatIntel(host: String): LinkSecurityScanner.ThreatDnsVerdict =
            LinkSecurityScanner.ThreatDnsVerdict.CLEAN
        override fun querySafeBrowsingOptional(url: String, apiKey: String): Boolean? {
            browsingUrl = url
            return browsing
        }
    }

    private fun scan(transport: Transport, url: String = "https://www.rbi.org.in/path", key: String? = null) =
        LinkSecurityScanner.scanSingleUrl(
            url, internetAllowed = true, hasValidatedNetwork = true,
            safeBrowsingApiKey = key, transport = transport,
        )

    @Test fun privateAndLocalAddressRangesAreBlocked() {
        val blocked = listOf(
            "10.0.0.1", "10.255.255.254",
            "172.16.0.1", "172.31.255.255",
            "192.168.0.1", "192.168.255.255",
            "127.0.0.1", "127.53.0.9",
            "169.254.1.1",
            "0.0.0.0",
            "224.0.0.1",
            "::1", "fd00::1", "fc12:3456::1", "fe80::1",
        )
        for (literal in blocked) {
            assertTrue(literal, LinkSecurityScanner.isBlockedAddress(InetAddress.getByName(literal)))
        }
    }

    @Test fun publicAddressesAreNotBlocked() {
        val allowed = listOf(
            "8.8.8.8", "1.1.1.1", "11.0.0.1",
            "172.15.0.1", "172.32.0.1",
            "192.169.0.1", "193.168.0.1",
            "126.0.0.1", "128.0.0.1",
            "2606:4700:4700::1111", "2001:4860:4860::8888",
        )
        for (literal in allowed) {
            assertFalse(literal, LinkSecurityScanner.isBlockedAddress(InetAddress.getByName(literal)))
        }
    }

    @Test fun blockedPrivateRedirectIsUnsafeNeverPending() {
        val result = scan(Transport(blocked = true, reachable = false, status = 0))
        assertEquals(LinkVerdict.UNSAFE, result.verdict)
        assertTrue(result.reasonEn.contains("private"))
    }

    @Test fun safeBrowsingNeverReceivesQueryOrFragmentSecrets() {
        val transport = Transport()
        val result = scan(
            transport,
            url = "https://www.rbi.org.in/pay?token=SECRETTOKEN&phone=9876543210#frag",
            key = "owner-key",
        )
        assertEquals(LinkVerdict.SAFE, result.verdict)
        assertEquals("https://www.rbi.org.in/pay", transport.browsingUrl)
        assertFalse(transport.browsingUrl!!.contains("SECRETTOKEN"))
        assertFalse(transport.browsingUrl!!.contains("9876543210"))
    }

    @Test fun sanitizerStripsQueryFragmentPortAndUserInfo() {
        assertEquals(
            "https://example.com/a/b",
            LinkSecurityScanner.sanitizeUrlForThreatLookup("https://user:pw@example.com:8443/a/b?x=1#y"),
        )
        assertEquals("/", LinkSecurityScanner.sanitizeUrlForThreatLookup("http://example.com")!!.substringAfter("example.com"))
        assertNull(LinkSecurityScanner.sanitizeUrlForThreatLookup("intent://example.com/#Intent;end"))
        assertNull(LinkSecurityScanner.sanitizeUrlForThreatLookup("not a url"))
    }

    @Test fun httpRefusalReasonNamesStatusAndIsRetained() {
        val result = scan(Transport(status = 405))
        assertEquals(LinkVerdict.PENDING_OFFLINE, result.verdict)
        assertTrue(result.reasonEn.contains("HTTP 405"))
        assertTrue(LinkScanCachePolicy.shouldRetainPending(result))
    }

    @Test fun timeoutReasonIsRetainedButGenericOfflineReasonIsNot() {
        val timedOut = scan(Transport(reachable = false, status = 0))
        assertEquals(LinkVerdict.PENDING_OFFLINE, timedOut.verdict)
        assertTrue(timedOut.reasonEn.contains("timed out"))
        assertTrue(LinkScanCachePolicy.shouldRetainPending(timedOut))

        assertFalse(
            LinkScanCachePolicy.isRetainedFailureReason(
                "No internet right now — cannot verify this link yet. Will auto-verify once internet returns."
            )
        )
        assertFalse(
            LinkScanCachePolicy.isRetainedFailureReason(
                "Queued for background verification. No completed online verdict yet; do not touch."
            )
        )
    }

    @Test fun retainedReasonFreshnessWindowIsFifteenMinutes() {
        val now = 1_000_000_000_000L
        assertTrue(LinkScanCachePolicy.pendingReasonFresh(now, now))
        assertTrue(LinkScanCachePolicy.pendingReasonFresh(now, now + LinkScanCachePolicy.PENDING_REASON_TTL_MS - 1))
        assertFalse(LinkScanCachePolicy.pendingReasonFresh(now, now + LinkScanCachePolicy.PENDING_REASON_TTL_MS))
        assertFalse(LinkScanCachePolicy.pendingReasonFresh(0L, now))
        assertFalse(LinkScanCachePolicy.pendingReasonFresh(now + 1000, now))
    }
}
