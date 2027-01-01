package com.universalrp.cleansweep.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * v3.23 — the autonomous-system number is stored as digits and labelled once.
 *
 * The Mobile screen renders `"• AS" + info.asn`. ipinfo reports its `org` field as `"AS4755 Airtel"` —
 * the prefix already inside it — so the first build printed `ASAS4755`, and the reviewer read that as a
 * plate number that begins with two AS prefixes. Folding every source through [MobileNet.normalizeAsn]
 * is what keeps the model and the label from both carrying "AS", and these cases pin the folding.
 */
class MobileAsnIdentityTest {
    @Test fun anIpinfoOrgTokenLosesItsPrefix() {
        assertEquals("4755", MobileNet.normalizeAsn("AS4755"))
        assertEquals("4755", MobileNet.normalizeAsn("as4755"))
        assertEquals("4755", MobileNet.normalizeAsn("AS 4755"))
        assertEquals("4755", MobileNet.normalizeAsn(" 4755 "))
        // ipwho.is reports the plain integer, which needs no prefix removed and must survive anyway.
        assertEquals("64512", MobileNet.normalizeAsn("64512"))
    }

    @Test fun theLabelIsAddedExactlyOnce() {
        listOf("AS4755", "as4755", "4755", " AS4755 ").forEach { raw ->
            val rendered = "AS" + MobileNet.normalizeAsn(raw)
            assertEquals("AS4755", rendered)
            assertEquals("a doubled prefix reached the screen", 1, Regex("AS").findAll(rendered).count())
        }
    }

    @Test fun anythingThatIsNotANumberIsNotShownAsOne() {
        // A stray org string inside the AS label is worse than no AS at all: it reads as a number the
        // owner cannot look up.
        assertNull(MobileNet.normalizeAsn(null))
        assertNull(MobileNet.normalizeAsn(""))
        assertNull(MobileNet.normalizeAsn("   "))
        assertNull(MobileNet.normalizeAsn("AS"))
        assertNull(MobileNet.normalizeAsn("AS-"))
        assertNull(MobileNet.normalizeAsn("Airtel"))
        assertNull(MobileNet.normalizeAsn("AS12345X"))
        assertNull(MobileNet.normalizeAsn("HTTP 403"))
    }

    @Test fun theWholeNumberSurvivesWhateverTheSourceSent() {
        // 4294967295 is the highest 32-bit ASN; an int-parsing shortcut would clip or throw on it.
        assertEquals("4294967295", MobileNet.normalizeAsn("AS4294967295"))
        assertEquals("1", MobileNet.normalizeAsn("AS1"))
        // Leading zeros are the source's formatting, not the owner's number, and are kept as given so
        // the label matches what the registry prints.
        assertEquals("0455", MobileNet.normalizeAsn("AS0455"))
    }
}
