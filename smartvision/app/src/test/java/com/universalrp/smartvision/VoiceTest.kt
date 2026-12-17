package com.universalrp.smartvision

import com.universalrp.smartvision.tts.*
import org.junit.Assert.*
import org.junit.Test

class VoiceTest {
    @Test fun catalog() {
        assertEquals(7, SherpaVoiceCatalog.voices.map{it.id}.distinct().size)
        assertEquals(VoiceLanguage.TAMIL, SherpaVoiceCatalog.byId(defaultVoice(true))?.language)
        assertEquals(VoiceLanguage.ENGLISH, SherpaVoiceCatalog.byId(defaultVoice(false))?.language)
    }
    @Test fun rejectFakePack() {
        val file=VerifiedVoiceFile("sample","https://example.org",3L,"0".repeat(64))
        assertTrue(runCatching {file.copyVerified("abc".byteInputStream(),java.io.ByteArrayOutputStream()){} }.isFailure)
    }
}
