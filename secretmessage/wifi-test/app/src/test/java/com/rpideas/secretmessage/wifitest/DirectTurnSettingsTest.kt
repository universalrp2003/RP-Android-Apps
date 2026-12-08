package com.rpideas.secretmessage.wifitest

import com.rpideas.secretmessage.preview.BuildConfig
import org.junit.Assert.*
import org.junit.Test

class DirectTurnSettingsTest {
    @Test fun startsOffAndRuntimeOptInIsBuildGated() {
        DirectTurnSettings.disable()
        assertNull(DirectTurnSettings.configuration())
        assertFalse(DirectTurnSettings.active.value)
        val parsed = DirectTurnConfiguration.parse("turn:standard.relay.metered.ca:80", "user", "secret")
        val config = (parsed as DirectTurnParseResult.Valid).configuration
        DirectTurnSettings.enable(config)
        if (BuildConfig.DIAGNOSTIC_TURN_AVAILABLE) {
            assertSame(config, DirectTurnSettings.configuration())
            assertTrue(DirectTurnSettings.active.value)
        } else {
            assertNull(DirectTurnSettings.configuration())
            assertFalse(DirectTurnSettings.active.value)
        }
        DirectTurnSettings.disable()
        assertNull(DirectTurnSettings.configuration())
        assertFalse(DirectTurnSettings.active.value)
    }
}
