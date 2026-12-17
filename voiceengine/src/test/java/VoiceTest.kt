package com.universalrp.voiceengine
import org.junit.Assert.*
import org.junit.Test
class VoiceTest {
 @Test fun catalog(){assertEquals(setOf("ta_in_valluvar_medium","en_us_amy_low","en_us_lessac_medium","en_us_libritts_r_medium"),packs.map{it.id}.toSet());assertEquals(2,packs.count{it.recommended});assertTrue(packs.all{it.downloads.all{d->d.sha256.length==64}})}
 @Test fun bilingual(){assertEquals(listOf(true,false,true),segments("வணக்கம் Amy தமிழ்",false,true).map{it.first});assertEquals("டாப்போ Tapology",pronounce("Tapo Tapology","Tapo=டாப்போ"))}
 @Test fun format(){assertArrayEquals(byteArrayOf(-1,127,0,0),pcm(floatArrayOf(1f,0f),22050,1f))}
}
