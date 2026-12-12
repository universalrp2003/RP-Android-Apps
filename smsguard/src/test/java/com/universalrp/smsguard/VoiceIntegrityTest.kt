package com.universalrp.smsguard

import com.universalrp.smsguard.tts.SherpaVoiceCatalog
import com.universalrp.smsguard.tts.VerifiedVoiceFile
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class VoiceIntegrityTest {
    private val sha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private fun read(file: VerifiedVoiceFile, text: String) {
        val out = ByteArrayOutputStream()
        file.copyVerified(text.byteInputStream(), out) {}
        assertEquals(text, out.toString("UTF-8"))
    }

    @Test fun rejectsUnverifiedData() {
        val file = VerifiedVoiceFile("voice.onnx", "https://example.org/voice", 3, sha)
        read(file, "abc")
        for (bad in listOf("ab", "abcd", "xyz")) {
            assertThrows(IllegalStateException::class.java) { read(file, bad) }
        }
        assertThrows(IllegalArgumentException::class.java) { file.copy(sha256 = "") }
        assertThrows(IllegalArgumentException::class.java) { file.copy(url = "http://example.org") }
    }

    @Test fun everyDownloadHasFixedPins() {
        val files = SherpaVoiceCatalog.voices.flatMap { it.downloads }
        assertEquals(10, files.distinctBy { it.url }.size)
        val tamil = files.filter { it.url.startsWith("https://huggingface.co/") }
        assertEquals(4, tamil.size)
        for (file in tamil) assertTrue(Regex("/resolve/[0-9a-f]{40}/").containsMatchIn(file.url))
    }
}
