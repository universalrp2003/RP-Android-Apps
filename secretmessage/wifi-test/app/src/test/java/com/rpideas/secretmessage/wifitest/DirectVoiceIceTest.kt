package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class DirectVoiceIceTest {
    @Test fun twoDirectStunProvidersWithoutTurnOrCredentials() {
        val servers = DirectVoiceIce.servers()
        assertEquals(2, servers.size)
        assertEquals(listOf("stun:stun.cloudflare.com:3478", "stun:stun.l.google.com:19302"),
            servers.flatMap { it.urls })
        servers.forEach {
            assertTrue(it.urls.all { url -> url.startsWith("stun:") })
            assertEquals("", it.username)
            assertEquals("", it.password)
        }
    }
}
