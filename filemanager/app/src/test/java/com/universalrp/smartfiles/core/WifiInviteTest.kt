package com.universalrp.smartfiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiInviteTest {
    private val address = "http" + "://192.168.10.100:8080"

    @Test fun theAddressStandsAloneOnTheFirstLineSoThatItCanBePressed() {
        for (tamil in listOf(false, true)) for (code in listOf<String?>(null, "535900")) {
            val lines = WifiInvite.text(address, code, tamil).split("\n")
            assertEquals(3, lines.size)
            assertEquals(address, lines[0])
            assertFalse("no second address in the message", lines.drop(1).any { it.contains("://") })
        }
    }

    @Test fun theCodeIsSentOnlyWhenAskedFor() {
        val without = WifiInvite.text(address, null, tamil = false)
        assertFalse(without.contains("535"))
        assertTrue(without.endsWith("It asks for a six-digit code; ask me for it."))
        val with = WifiInvite.text(address, "535900", tamil = false)
        assertTrue(with.endsWith("Code: 535 900"))
        assertTrue(WifiInvite.text(address, "535900", tamil = true).endsWith("குறியீடு: 535 900"))
        assertTrue(WifiInvite.text(address, null, tamil = true).contains("குறியீட்டைக் கேட்கும்"))
    }

    @Test fun spacesAroundTheAddressAndInTheCodeDoNotBreakTheMessage() {
        val text = WifiInvite.text("  $address \n", "535 900", tamil = false)
        assertEquals(address, text.lineSequence().first())
        assertTrue(text.endsWith("Code: 535 900"))
        assertTrue("an empty code counts as none", WifiInvite.text(address, "", tamil = false).contains("ask me for it"))
    }
}
