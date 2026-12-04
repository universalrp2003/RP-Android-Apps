package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class PendingVoiceStartTest {
    @Test fun recentTapOnlyAuthorizesSameVerifiedForegroundPeer() {
        val request = PendingVoiceStart("expected", 1_000)
        assertTrue(request.permits("expected", 1_001, verified = true, foreground = true))
        assertFalse(request.permits("other", 1_001, verified = true, foreground = true))
        assertFalse(request.permits("expected", 1_001, verified = false, foreground = true))
        assertFalse(request.permits("expected", 1_001, verified = true, foreground = false))
        assertFalse(request.permits("expected", 999, verified = true, foreground = true))
        assertFalse(request.permits("expected", 121_000, verified = true, foreground = true))
        assertTrue(request.expired(121_000))
        assertFalse(PendingVoiceStart("", 1_000).permits("", 1_001, true, true))
    }
}
