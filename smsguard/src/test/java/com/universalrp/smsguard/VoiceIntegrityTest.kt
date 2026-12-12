package com.universalrp.smsguard

import com.universalrp.smsguard.tts.SherpaVoiceCatalog
import com.universalrp.smsguard.tts.TamilVoiceSnapshot
import com.universalrp.smsguard.tts.VerifiedVoiceFile
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class VoiceIntegrityTest {
    private val sha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private val revision = "a".repeat(40)
    private val model = "ta_IN-ValluvaNeural-medium.onnx"
    private val metadata = """{"sha":"$revision","siblings":[
        {"rfilename":"$model.onnx","size":3,"lfs":{"sha256":"$sha"}},
        {"rfilename":"$model.json","size":3,"blobId":"f2ba8f84ab5c1bce84a7b441cb1959cfc7093b7f"}]}"""

    private fun read(file: VerifiedVoiceFile, text: String) {
        val out = ByteArrayOutputStream()
        file.copyVerified(text.byteInputStream(), out) {}
        assertEquals(text, out.toString("UTF-8"))
    }

    @Test fun acceptsOnlyVerifiedBytesAtThePinnedRevision() {
        val snapshot = TamilVoiceSnapshot(JSONObject(metadata), "main")
        val file = snapshot.resolve(model)
        assertTrue(file.url.contains("/resolve/$revision/"))
        read(file, "abc")
        read(snapshot.resolve("$model.json"), "abc")
        for (bad in listOf("ab", "abcd", "xyz")) {
            assertThrows(IllegalStateException::class.java) { read(file, bad) }
        }
        assertThrows(IllegalArgumentException::class.java) { TamilVoiceSnapshot(JSONObject(metadata), "b".repeat(40)) }
        assertThrows(IllegalStateException::class.java) { snapshot.resolve("ta_IN-HemaLatha-medium.onnx") }
    }

    @Test fun everyArchiveHasFixedPins() {
        for (pack in SherpaVoiceCatalog.voices) for (file in pack.downloads) {
            if (file.url == null) {
                assertTrue(file.fileName.endsWith(".onnx") || file.fileName.endsWith(".onnx.json"))
            } else {
                VerifiedVoiceFile(file.fileName, file.url, requireNotNull(file.bytes), requireNotNull(file.sha256))
            }
        }
    }
}
