package com.universalrp.smsguard.tts

import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/** A model/archive needs a SHA-256. Small, non-LFS config files use their Git blob identity. */
internal class VerifiedVoiceFile(
    val fileName: String,
    val url: String,
    val bytes: Long,
    private val digest: String,
) {
    private val gitBlob = fileName.endsWith(".onnx.json") && digest.length == 40

    init {
        require(bytes in 1L..256_000_000L && url.startsWith("https://"))
        require(digest.matches(if (gitBlob) Regex("[0-9a-f]{40}") else Regex("[0-9a-f]{64}")))
    }

    fun copyVerified(input: InputStream, output: OutputStream, progress: (Long) -> Unit) {
        val hash = MessageDigest.getInstance(if (gitBlob) "SHA-1" else "SHA-256")
        if (gitBlob) hash.update("blob $bytes\u0000".toByteArray())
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
        check(read == bytes && actual == digest) { "Integrity check failed: $fileName" }
    }
}
