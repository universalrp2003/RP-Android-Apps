package com.rpideas.secretmessage.wifitest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer

class StunBindingTest {
    private val request = StunBinding.request()

    private fun response(xor: Boolean = true): ByteArray = ByteArray(32).also { bytes ->
        ByteBuffer.wrap(bytes).apply {
            putShort(0x0101); putShort(12); putInt(0x2112A442)
            put(request, 8, 12)
            putShort(if (xor) 0x0020 else 0x0001); putShort(8)
            put(0); put(1)
            putShort((if (xor) 54321 xor 0x2112 else 54321).toShort())
            val ip = intArrayOf(203, 0, 113, 44)
            val cookie = intArrayOf(0x21, 0x12, 0xa4, 0x42)
            ip.forEachIndexed { i, octet -> put((if (xor) octet xor cookie[i] else octet).toByte()) }
        }
    }

    @Test fun acceptsMatchingXorAndPlainMappedAddresses() {
        assertEquals("203.0.113.44:54321", StunBinding.mappedIpv4(response(), 32, request))
        assertEquals("203.0.113.44:54321", StunBinding.mappedIpv4(response(false), 32, request))
    }

    @Test fun rejectsUnexpectedTransactionsAndHeaders() {
        assertNull(StunBinding.mappedIpv4(response().also { it[8] = (it[8].toInt() xor 1).toByte() }, 32, request))
        assertNull(StunBinding.mappedIpv4(response().also { it[4] = 0 }, 32, request))
        assertNull(StunBinding.mappedIpv4(response().also { it[0] = 0 }, 32, request))
        assertFalse(request.copyOfRange(8, 20).contentEquals(StunBinding.request().copyOfRange(8, 20)))
    }

    @Test fun rejectsTruncatedAndMalformedPayloads() {
        assertNull(StunBinding.mappedIpv4(response(), 19, request))
        assertNull(StunBinding.mappedIpv4(response(), 31, request))
        assertNull(StunBinding.mappedIpv4(response().also { it[23] = 20 }, 32, request))
        assertNull(StunBinding.mappedIpv4(response().also { it[25] = 2 }, 32, request))
        assertNull(StunBinding.mappedIpv4(response().also { it[3] = 11 }, 32, request))
    }
}
