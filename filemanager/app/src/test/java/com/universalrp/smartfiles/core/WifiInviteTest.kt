package com.universalrp.smartfiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiInviteTest {
    private val site = "https" + "://universalrp2003.github.io/RP-Android-Apps/"
    private val address = "http" + "://192.168.10.100:8080"
    private val link = site + "wifi.html#192-168-10-100-8080"

    @Test fun theLinkOfTheWebsiteStandsAloneOnTheFirstLineSoThatItCanBePressed() {
        for (tamil in listOf(false, true)) for (code in listOf<String?>(null, "535900")) {
            val lines = WifiInvite.text(site, address, code, tamil).split("\n")
            assertEquals(4, lines.size)
            assertEquals(link, lines[0])
            assertTrue("the plain address is last, for a device without internet", lines[3].endsWith(": $address"))
            assertFalse("no address in the lines between", lines.subList(1, 3).any { it.contains("://") })
        }
    }

    @Test fun theLinkNamesTheAddressWithHyphensAfterTheHashSign() {
        assertEquals(link, WifiInvite.link(site, address))
        assertEquals(link, WifiInvite.link(site.trimEnd('/'), "  $address \n"))
        assertEquals(site + "wifi.html#10-0-0-7-8081", WifiInvite.link(site, "http" + "://10.0.0.7:8081"))
        assertEquals(site + "wifi.html#172-16-0-1-1024", WifiInvite.link(site, "http" + "://172.16.0.1:1024"))
        assertEquals(site + "wifi.html#172-31-255-254-65535", WifiInvite.link(site, "http" + "://172.31.255.254:65535"))
    }

    @Test fun anAddressThePageWouldRefuseGetsNoLink() {
        val refused = listOf(
            "8.8.8.8:8080", "192.168.10.100:80", "192.168.10.100:70000", "192.168.10.100", "172.15.0.1:8080", "172.32.0.1:8080",
            "192.169.1.1:8080", "127.0.0.1:8080", "169.254.1.1:8080", "256.168.1.1:8080", "192.168.01.1:8080", "192.168.1.1:08080",
            "example.com:8080", "192.168.10.100:8080/x", "[fe80::1]:8080",
        )
        for (rest in refused) assertNull(rest, WifiInvite.link(site, "http" + "://" + rest))
        assertNull("only the plain form", WifiInvite.link(site, "https" + "://192.168.10.100:8080"))
        assertNull(WifiInvite.link(site, ""))
    }

    @Test fun withoutALinkTheAddressItselfIsTheFirstLine() {
        val other = "http" + "://[fe80::1]:8080"
        val lines = WifiInvite.text(site, other, "535900", tamil = false).split("\n")
        assertEquals(3, lines.size)
        assertEquals(other, lines[0])
        assertEquals("Code: 535 900", lines[2])
    }

    @Test fun theCodeIsSentOnlyWhenAskedFor() {
        val without = WifiInvite.text(site, address, null, tamil = false)
        assertFalse(without.contains("535"))
        assertTrue(without.contains("\nIt asks for a six-digit code; ask me for it.\n"))
        assertTrue(WifiInvite.text(site, address, "535900", tamil = false).contains("\nCode: 535 900\n"))
        assertTrue(WifiInvite.text(site, address, "535900", tamil = true).contains("\nகுறியீடு: 535 900\n"))
        assertTrue(WifiInvite.text(site, address, null, tamil = true).contains("குறியீட்டைக் கேட்கும்"))
    }

    @Test fun spacesInTheCodeDoNotBreakTheMessage() {
        assertTrue(WifiInvite.text(site, address, "535 900", tamil = false).contains("\nCode: 535 900\n"))
        assertTrue("an empty code counts as none", WifiInvite.text(site, address, "", tamil = false).contains("ask me for it"))
    }
}
