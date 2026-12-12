package com.universalrp.smsguard

import com.universalrp.smsguard.tts.SherpaVoiceManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SherpaVoiceTokenTest {

    @Test
    fun generatesTokensFromPiperPhonemeIdMap() {
        val json = """
            {
              "phoneme_id_map": {
                "_": [0],
                "^": [1],
                "${'$'}": [2],
                " ": [3],
                "a": [4],
                "b": [5]
              }
            }
        """.trimIndent()

        val tokens = SherpaVoiceManager.generateTokensText(json)
        assertTrue(tokens.contains("_ 0"))
        assertTrue(tokens.contains("^ 1"))
        assertTrue(tokens.contains("$ 2"))
        assertTrue(tokens.contains("  3"))
        assertTrue(tokens.contains("a 4"))
        assertTrue(tokens.contains("b 5"))
    }

    @Test
    fun skipsNewlineAndMultiCharPhonemes() {
        val json = """
            {
              "phoneme_id_map": {
                "_": [0],
                "\n": [9],
                "aɪ": [10],
                "b": [2]
              }
            }
        """.trimIndent()

        val tokens = SherpaVoiceManager.generateTokensText(json)
        assertTrue(tokens.contains("_ 0"))
        assertTrue(tokens.contains("b 2"))
        // multi-char phoneme should be skipped
        assertTrue(!tokens.contains("aɪ"))
    }

    @Test
    fun acceptsIntegerIds() {
        val json = """{"phoneme_id_map": {"_": 0, "a": 7}}"""
        val tokens = SherpaVoiceManager.generateTokensText(json)
        assertTrue(tokens.contains("_ 0"))
        assertTrue(tokens.contains("a 7"))
    }
}
