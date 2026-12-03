package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class VoiceSpeakerRouteTest {
    private class Fake : VoiceSpeakerRoute.Backend {
        var available = true
        var enables = 0
        var releases = 0
        override fun enable(): Boolean { enables++; return available }
        override fun release() { releases++ }
    }

    @Test fun routeChangesOnlyOnExplicitRequestAndReleasesOnce() {
        val fake = Fake(); val route = VoiceSpeakerRoute(fake)
        assertFalse(route.requested)
        assertTrue(route.setSpeaker(false)); assertEquals(0, fake.enables)
        assertTrue(route.setSpeaker(true)); assertTrue(route.setSpeaker(true))
        assertTrue(route.requested); assertEquals(1, fake.enables)
        assertTrue(route.setSpeaker(false)); assertFalse(route.requested); assertEquals(1, fake.releases)
        assertTrue(route.setSpeaker(true)); route.close(); route.close()
        assertFalse(route.requested); assertEquals(2, fake.enables); assertEquals(2, fake.releases)
    }

    @Test fun failedRouteDoesNotClaimSpeakerIsEnabled() {
        val fake = Fake().apply { available = false }; val route = VoiceSpeakerRoute(fake)
        assertFalse(route.setSpeaker(true)); assertFalse(route.requested)
        route.close(); assertEquals(0, fake.releases)
    }
}
