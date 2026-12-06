package com.rpideas.secretmessage.wifitest

import java.io.IOException
import java.io.InputStream

/** Reject a growing voice draft while streaming, not just at the initial file-length check. */
internal class BoundedAttachmentInput(private val source: InputStream, private val maximum: Long) : InputStream() {
    private var consumed = 0L
    init { require(maximum >= 0) }

    override fun read(): Int {
        val byte = ByteArray(1)
        return when (read(byte, 0, 1)) {
            -1 -> -1
            1 -> byte[0].toInt() and 0xff
            else -> throw IOException("Attachment source did not progress")
        }
    }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (offset < 0 || length < 0 || offset > buffer.size - length) throw IndexOutOfBoundsException()
        if (length == 0) return 0
        val remaining = maximum - consumed
        if (remaining == 0L) {
            if (source.read() != -1) throw IOException("Attachment exceeds its size limit")
            return -1
        }
        val read = source.read(buffer, offset, minOf(length.toLong(), remaining).toInt())
        if (read > 0) consumed += read
        return read
    }
    override fun close() = source.close()
}
