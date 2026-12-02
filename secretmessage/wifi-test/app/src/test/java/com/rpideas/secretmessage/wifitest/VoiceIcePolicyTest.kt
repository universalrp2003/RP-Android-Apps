package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class VoiceIcePolicyTest {
    private val urls = listOf("turn:turn.cloudflare.com:3478?transport=udp", "turns:turn.cloudflare.com:443?transport=tcp")
    @Test fun approvedTemporaryCredentialsProduceApprovedServersWithoutLoggingSecrets() {
        val turn = VoiceIcePolicy.accept(urls, "alice", "secret", 3600, 1000)!!
        assertFalse(turn.toString().contains("alice")); assertFalse(turn.toString().contains("secret"))
        assertEquals(2, VoiceIcePolicy.servers(turn, 1000)!!.size)
        assertNull(VoiceIcePolicy.servers(turn, 3_550_001))
    }
    @Test fun acceptsDocumentedCloudflareServerList() {
        val all = listOf("turn:turn.cloudflare.com:3478?transport=udp", "turn:turn.cloudflare.com:443?transport=udp",
            "turn:turn.cloudflare.com:3478?transport=tcp", "turn:turn.cloudflare.com:80?transport=tcp",
            "turns:turn.cloudflare.com:5349?transport=tcp", "turns:turn.cloudflare.com:443?transport=tcp")
        assertNotNull(VoiceIcePolicy.accept(all, "u", "p", 300, 10))
    }
    @Test fun rejectsUnapprovedEndpointsMissingFallbacksAndBadCredentials() {
        assertNull(VoiceIcePolicy.accept(listOf("turn:attacker.example:3478?transport=udp") + urls, "u", "p", 300, 10))
        assertNull(VoiceIcePolicy.accept(listOf(urls[0]), "u", "p", 300, 10))
        assertNull(VoiceIcePolicy.accept(urls + urls[0], "u", "p", 300, 10))
        assertNull(VoiceIcePolicy.accept(urls, "u\n", "p", 300, 10))
        assertNull(VoiceIcePolicy.accept(urls, "u", "", 300, 10))
        assertNull(VoiceIcePolicy.accept(urls, "u", "p", 59, 10))
        assertNull(VoiceIcePolicy.accept(urls, "u", "p", 172801, 10))
        assertNull(VoiceIcePolicy.accept(urls, "u", "p", 300, Long.MAX_VALUE))
    }
}
