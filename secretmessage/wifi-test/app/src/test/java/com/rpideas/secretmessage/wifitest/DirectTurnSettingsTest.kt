package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class DirectTurnSettingsTest {
    private fun configuration() =
        (DirectTurnConfiguration.parse(
            "turn:standard.relay.metered.ca:80\nturns:standard.relay.metered.ca:443?transport=tcp",
            "user",
            "secret",
        ) as DirectTurnParseResult.Valid).configuration

    @Test
    fun startsOffUntilTheUserOptsIn() {
        val state = DirectTurnSettingsState()
        state.restore(null, false)
        assertNull(state.configuration())
        assertFalse(state.active())
        state.enable(configuration())
        assertTrue(state.active())
        assertNotNull(state.configuration())
    }

    @Test
    fun enabledSettingAndCredentialSurviveSimulatedRestart() {
        val state = DirectTurnSettingsState()
        val config = configuration()
        state.enable(config)
        val restarted = DirectTurnSettingsState()
        restarted.restore(state.savedConfiguration(), state.active())
        assertSame(config, restarted.configuration())
        assertTrue(restarted.active())
    }

    @Test
    fun turningOffRetainsCredentialAndTurningBackOnRestoresIt() {
        val state = DirectTurnSettingsState()
        val config = configuration()
        state.enable(config)
        state.disable()
        assertNull(state.configuration())
        assertFalse(state.active())
        assertSame(config, state.savedConfiguration())
        state.enable(state.savedConfiguration()!!)
        assertSame(config, state.configuration())
        assertTrue(state.active())
    }

    @Test
    fun aDisabledSavedSettingDoesNotStartTurnAfterRestart() {
        val state = DirectTurnSettingsState()
        state.restore(configuration(), false)
        assertNull(state.configuration())
        assertFalse(state.active())
        assertNotNull(state.savedConfiguration())
    }
}
