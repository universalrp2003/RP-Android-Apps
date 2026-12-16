package com.universalrp.smartvision.tts

import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/** Trusted catalog entry. No optional hash, discovery, or first-use trust path. */
data class VerifiedVoiceFile(
    val fileName: String,
    val url: String,
    val bytes: Long,
    val sha256: String,
) {
    init {
        require(bytes in 1L..256_000_000L && url.startsWith("https://"))
        require(sha256.matches(Regex("[0-9a-f]{64}")))
    }

    fun copyVerified(input: InputStream, output: OutputStream, progress: (Long) -> Unit) {
        val hash = MessageDigest.getInstance("SHA-256")
        var read = 0L
        val buf = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buf)
            if (count < 0) break
            read += count
            check(read <= bytes) { "Oversized download: $fileName" }
            hash.update(buf, 0, count)
            output.write(buf, 0, count)
            progress(read)
        }
        val actual = hash.digest().joinToString("") { "%02x".format(it) }
        check(read == bytes && actual == sha256) { "Integrity check failed: $fileName" }
    }
}
