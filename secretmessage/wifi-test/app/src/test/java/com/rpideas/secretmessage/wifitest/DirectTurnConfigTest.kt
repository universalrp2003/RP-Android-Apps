package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class DirectTurnConfigTest {
    private val validUrls = """
        turn:standard.relay.metered.ca:80
        turn:standard.relay.metered.ca:80?transport=tcp
        turn:standard.relay.metered.ca:443
        turns:standard.relay.metered.ca:443?transport=tcp
    """.trimIndent()

    private fun valid(): DirectTurnConfiguration {
        val result = DirectTurnConfiguration.parse(validUrls, "user", "secret")
        assertTrue(result is DirectTurnParseResult.Valid)
        return (result as DirectTurnParseResult.Valid).configuration
    }

    @Test fun acceptsAndNormalizesOnlyOpenRelayTurnUrls() {
        val config = DirectTurnConfiguration.parse(
            "TURN:STANDARD.RELAY.METERED.CA:80\n\nturn:standard.relay.metered.ca:80\nturns:standard.relay.metered.ca:443?transport=tcp",
            " user ",
            " secret ",
        )
        assertTrue(config is DirectTurnParseResult.Valid)
        val value = (config as DirectTurnParseResult.Valid).configuration
        assertEquals(listOf(
            "turn:standard.relay.metered.ca:80",
            "turns:standard.relay.metered.ca:443?transport=tcp",
        ), value.urls)
        assertEquals("user", value.username)
        assertEquals("secret", value.password)
        assertFalse(value.toString().contains("secret"))
        assertFalse(value.toString().contains("user"))
    }

    @Test fun rejectsArbitraryHostsSchemesPortsAndTransports() {
        val invalid = listOf(
            "stun:standard.relay.metered.ca:80",
            "turn:example.com:80",
            "turn:standard.relay.metered.ca.evil.test:80",
            "turn://standard.relay.metered.ca:80",
            "turn:user@standard.relay.metered.ca:80",
            "turn:standard.relay.metered.ca:0",
            "turn:standard.relay.metered.ca:65536",
            "turn:standard.relay.metered.ca:80?transport=sctp",
            "turns:standard.relay.metered.ca:443?transport=udp",
            "turn:standard.relay.metered.ca:80/path",
            "turn:standard..relay.metered.ca:80",
        )
        invalid.forEach { url ->
            val result = DirectTurnConfiguration.parse(url, "user", "secret")
            assertTrue(url, result is DirectTurnParseResult.Invalid)
            assertEquals(url, DirectTurnInputError.URLS, (result as DirectTurnParseResult.Invalid).reason)
        }
    }

    @Test fun rejectsMissingOrOversizedCredentialsAndUrlLists() {
        assertEquals(DirectTurnInputError.CREDENTIALS,
            (DirectTurnConfiguration.parse(validUrls, "", "secret") as DirectTurnParseResult.Invalid).reason)
        assertEquals(DirectTurnInputError.CREDENTIALS,
            (DirectTurnConfiguration.parse(validUrls, "user", "") as DirectTurnParseResult.Invalid).reason)
        assertEquals(DirectTurnInputError.URLS,
            (DirectTurnConfiguration.parse("", "user", "secret") as DirectTurnParseResult.Invalid).reason)
        val tooMany = (1..9).joinToString("\n") { "turn:standard.relay.metered.ca:${80 + it}" }
        assertEquals(DirectTurnInputError.URLS,
            (DirectTurnConfiguration.parse(tooMany, "user", "secret") as DirectTurnParseResult.Invalid).reason)
    }

    @Test fun distinguishesInvalidInputFromOversizedInputAndBoundsTheUrlList() {
        assertEquals(DirectTurnInputError.URL_TOO_LONG,
            (DirectTurnConfiguration.parse("x".repeat(8_193), "user", "secret") as DirectTurnParseResult.Invalid).reason)
        assertEquals(DirectTurnInputError.URL_TOO_LONG,
            (DirectTurnConfiguration.parse("turn:standard.relay.metered.ca:" + "1".repeat(600), "user", "secret") as DirectTurnParseResult.Invalid).reason)
        assertEquals(DirectTurnInputError.CREDENTIALS_TOO_LONG,
            (DirectTurnConfiguration.parse(validUrls, "u".repeat(257), "secret") as DirectTurnParseResult.Invalid).reason)
        assertEquals(DirectTurnInputError.CREDENTIALS_TOO_LONG,
            (DirectTurnConfiguration.parse(validUrls, "user", "s".repeat(513)) as DirectTurnParseResult.Invalid).reason)
        assertEquals(DirectTurnInputError.CREDENTIALS,
            (DirectTurnConfiguration.parse(validUrls, "user", "bad\nsecret") as DirectTurnParseResult.Invalid).reason)
        val eight = (1..8).joinToString("\n") { "turn:standard.relay.metered.ca:${80 + it}" }
        assertTrue(DirectTurnConfiguration.parse(eight, "user", "secret") is DirectTurnParseResult.Valid)
        // Repeated URLs count once even when their spelling differs only by case.
        val repeated = "TURN:STANDARD.RELAY.METERED.CA:80\nturn:standard.relay.metered.ca:080"
        assertEquals(listOf("turn:standard.relay.metered.ca:80"),
            (DirectTurnConfiguration.parse(repeated, "user", "secret") as DirectTurnParseResult.Valid).configuration.urls)
    }

    @Test fun validConfigurationCanBeUsedByIcePolicy() {
        val config = valid()
        val servers = DirectVoiceIce.servers(config)
        assertEquals(6, servers.size)
        assertEquals(listOf("stun:stun.cloudflare.com:3478", "stun:stun.l.google.com:19302") + config.urls,
            servers.flatMap { it.urls })
        servers.drop(2).forEach {
            assertEquals("user", it.username)
            assertEquals("secret", it.password)
        }
        assertTrue(DirectVoiceIce.hasTurn(servers))
        assertFalse(DirectVoiceIce.hasTurn(DirectVoiceIce.servers()))
    }
}
