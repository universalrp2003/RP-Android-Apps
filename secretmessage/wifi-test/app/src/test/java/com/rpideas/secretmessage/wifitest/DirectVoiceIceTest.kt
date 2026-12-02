package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class DirectVoiceIceTest {
    @Test fun onlyFreeStunIsConfiguredNotATurnService() {
        val servers = DirectVoiceIce.servers()
        assertEquals(1, servers.size)
        assertEquals(listOf("stun:stun.cloudflare.com:3478"), servers.single().urls)
        assertEquals("", servers.single().username)
        assertEquals("", servers.single().password)
    }
}
