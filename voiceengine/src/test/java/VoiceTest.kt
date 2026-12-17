package com.universalrp.voiceengine
import org.junit.Assert.*
import org.junit.Test
class VoiceTest {
 @Test fun catalog(){assertEquals(5,packs.size);assertEquals(2,packs.count{it.recommended});assertTrue(packs.all{it.downloads.all{d->d.sha256.length==64}})}
 @Test fun bilingual(){assertEquals(listOf(true,false,true),segments("வணக்கம் Amy தமிழ்",false,true).map{it.first});assertEquals("டாப்போ Tapology",pronounce("Tapo Tapology","Tapo=டாப்போ"))}
 @Test fun format(){assertArrayEquals(byteArrayOf(-1,127,0,0),pcm(floatArrayOf(1f,0f),22050,1f))}
}
