package com.rpideas.secretmessage.wifitest

import java.nio.ByteBuffer
import java.security.SecureRandom

/** Bounded standalone diagnostic probe, not the WebRTC call's ICE implementation. */
internal object StunBinding {
    private const val COOKIE = 0x2112A442
    private val cookieBytes = byteArrayOf(0x21, 0x12, 0xA4.toByte(), 0x42)

    fun request(random: SecureRandom = SecureRandom()): ByteArray = ByteArray(20).also { bytes ->
        ByteBuffer.wrap(bytes).apply { putShort(1); putShort(0); putInt(COOKIE) }
        val transaction = ByteArray(12).also(random::nextBytes)
        transaction.copyInto(bytes, 8)
    }

    /** A response proves only this one probe; unsupported IPv6 or malformed replies return null. */
    fun mappedIpv4(response: ByteArray, length: Int, request: ByteArray): String? {
        if (request.size != 20 || length < 20 || length > response.size) return null
        val input = ByteBuffer.wrap(response, 0, length)
        if ((input.getShort(0).toInt() and 0xffff) != 0x0101 || input.getInt(4) != COOKIE ||
            !(8 until 20).all { response[it] == request[it] }) return null
        val declared = input.getShort(2).toInt() and 0xffff
        if (declared % 4 != 0 || declared > length - 20) return null
        val end = 20 + declared
        var offset = 20
        while (offset + 4 <= end) {
            val type = input.getShort(offset).toInt() and 0xffff
            val size = input.getShort(offset + 2).toInt() and 0xffff
            val value = offset + 4
            val padded = (size + 3) and -4
            if (padded > end - value) return null
            if ((type == 0x0020 || type == 0x0001) && size == 8 && response[value + 1].toInt() == 1) {
                val rawPort = ((response[value + 2].toInt() and 0xff) shl 8) or (response[value + 3].toInt() and 0xff)
                val port = if (type == 0x0020) rawPort xor 0x2112 else rawPort
                val address = (0 until 4).joinToString(".") { i ->
                    val byte = response[value + 4 + i].toInt() and 0xff
                    (if (type == 0x0020) byte xor (cookieBytes[i].toInt() and 0xff) else byte).toString()
                }
                return "$address:$port"
            }
            offset = value + padded
        }
        return null
    }
}
