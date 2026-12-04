package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class NetworkHandoverTest {
    @Test fun detectsNewDefaultAndIgnoresStaleLoss() {
        val tracker = NetworkHandover<String>()
        assertFalse(tracker.available("mobile"))
        assertFalse(tracker.available("mobile"))
        assertTrue(tracker.available("wifi"))
        assertFalse(tracker.lost("mobile"))
        assertTrue(tracker.lost("wifi"))
        assertTrue(tracker.available("wifi-again"))
    }
    @Test fun detectsReplacedAddressOnSameNetworkButNotSecondaryAddition() {
        val tracker = NetworkHandover<String>()
        tracker.available("wifi")
        assertFalse(tracker.addresses("wifi", emptySet()))
        assertFalse(tracker.addresses("wifi", setOf("a")))
        assertFalse(tracker.addresses("wifi", setOf("a", "b")))
        assertTrue(tracker.addresses("wifi", setOf("b")))
        assertFalse(tracker.addresses("other", setOf("c")))
        assertFalse(tracker.addresses("wifi", setOf("b")))
    }
    @Test fun newNetworkGetsFreshAddressBaseline() {
        val tracker = NetworkHandover<Int>()
        tracker.available(1); tracker.addresses(1, setOf("a"))
        assertTrue(tracker.available(2))
        assertFalse(tracker.addresses(2, setOf("b")))
        assertTrue(tracker.addresses(2, setOf("c")))
    }
}
