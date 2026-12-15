package com.universalrp.smartfiles.core

import java.io.InputStream
import java.security.MessageDigest

/** Checksums of one file, all four in a single read. */
object Hashing {
    val ALGORITHMS = listOf("MD5", "SHA-1", "SHA-256", "SHA-512")

    fun all(input: InputStream, cancelled: () -> Boolean, progress: (Long) -> Unit): Map<String, String>? {
        val digests = ALGORITHMS.map { MessageDigest.getInstance(it) }
        val buffer = ByteArray(256 * 1024)
        var done = 0L
        input.use {
            while (true) {
                if (cancelled()) return null
                val n = it.read(buffer)
                if (n < 0) break
                for (d in digests) d.update(buffer, 0, n)
                done += n
                progress(done)
            }
        }
        return ALGORITHMS.zip(digests.map { d -> d.digest().joinToString("") { "%02x".format(it) } }).toMap()
    }
}
