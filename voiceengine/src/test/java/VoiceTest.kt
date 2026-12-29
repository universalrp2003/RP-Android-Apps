package com.universalrp.voiceengine
import org.junit.Assert.*
import org.junit.Test
class VoiceTest {
 @Test fun englishTime(){assertEquals("9 oh 5 PM",englishClock("21:05"));assertEquals("12 AM",englishClock("00:00"))}
 @Test fun casualTime(){assertEquals("காலை ஆறரை மணி",spokenTamil("06:30",true));assertEquals("மாலை ஐந்தே முக்கால் மணி",spokenTamil("17:45",true))}
 @Test fun clock(){assertEquals("அதிகாலை நான்கு மணி",spokenTamil("04:00"));assertEquals(spokenTamil("6:23 PM"),spokenTamil("18:23"));assertEquals("நள்ளிரவு பன்னிரண்டு மணி",spokenTamil("00:00"));assertTrue(spokenTamil("17 / 12 / 2026").contains("டிசம்பர்"))}
    @Test fun numericEnglishRequest(){ for(s in listOf("₹1,00,00,000","17/12/2026","17-12-2026")){assertTrue(useTamilNumbers(s,false,false,true));assertFalse(spokenTamil(s).any{it.isDigit()})} }
 @Test fun currency(){assertEquals("ஒரு கோடியே தொண்ணூற்று ஏழு லட்சத்து அறுபத்து நான்கு ஆயிரத்து அறுநூற்று ஐம்பத்து நான்கு ரூபாய்",spokenTamil("ரூபாய் 19764654"));assertEquals(spokenTamil("₹1,97,64,654"),spokenTamil("ரூபாய் 19764654"));assertEquals("ஐந்து ரூபாய் ஐம்பது காசுகள்",spokenTamil("₹5.50"));assertEquals("மாலை நான்கு மணி முப்பது நிமிடங்கள்",spokenTamil("4:30 PM"))}
 @Test fun catalog(){assertEquals(setOf("ta_in_valluvar_medium","ta_in_rasa_female","ta_in_rasa_male","en_us_amy_low","en_us_lessac_medium","en_us_libritts_r_medium"),packs.map{it.id}.toSet());assertEquals(2,packs.count{it.recommended});assertTrue(packs.all{it.downloads.all{d->d.sha256.length==64}})}
 @Test fun voiceLocalesAndPins(){
  assertArrayEquals(arrayOf("eng","USA",""), packLocaleCodes(SherpaVoiceCatalog.byId("en_us_amy_low")!!))
  assertEquals("en-US", SherpaVoiceCatalog.byId("en_us_amy_low")!!.localeTag)
  for(id in listOf("ta_in_rasa_female","ta_in_rasa_male")) {
   val pack=SherpaVoiceCatalog.byId(id)!!
   assertEquals(3,pack.downloads.size)
   assertTrue(pack.downloads.all{it.bytes>0 && it.sha256.matches(Regex("[0-9a-f]{64}"))})
   assertTrue(pack.configJsonPath.endsWith(".onnx.json"))
   assertFalse(pack.recommended)
  }
  assertNull(SherpaVoiceCatalog.byId("en_in_spicor_research"))
 }
 @Test fun bilingual(){assertEquals(listOf(true,false,true),segments("வணக்கம் Amy தமிழ்",false,true).map{it.first});assertEquals("டாப்போ Tapology",pronounce("Tapo Tapology","Tapo=டாப்போ"))}
 @Test fun format(){assertArrayEquals(byteArrayOf(-1,127,0,0),pcm(floatArrayOf(1f,0f),22050,1f))}
 @Test fun pcmEdgeCases(){
    assertEquals(0,pcm(FloatArray(0),22050,1f).size)
    assertEquals(0,pcm(floatArrayOf(0.5f),0,1f).size)
    assertEquals(0,pcm(floatArrayOf(0.5f),-16000,1f).size)
    // High pitch shortens the output; the first sample is still the first input sample.
    val high=pcm(floatArrayOf(0.5f,0.5f),22050,1.4f)
    assertEquals(2,high.size)
    assertEquals(16384,high[0].toInt() and 0xFF or ((high[1].toInt() and 0xFF) shl 8))
    // Pitch is coerced to the supported band instead of producing garbage lengths.
    assertEquals(high.size,pcm(floatArrayOf(0.5f,0.5f),22050,2f).size)
    // Out-of-range samples clamp instead of wrapping the 16-bit output.
    assertArrayEquals(byteArrayOf(-1,127,1,-128),pcm(floatArrayOf(2f,-2f),22050,1f))
 }
 @Test fun mixedClockAndRupee(){
    val combined=spokenWithEnglishClock("Meeting at 21:05, fee \u20B9500",false)
    assertTrue(combined,combined.contains("9 oh 5 PM"))
    assertTrue(combined,combined.contains("ஐந்நூறு"))
    assertTrue(combined,combined.contains("ரூபாய்"))
    assertFalse(combined,combined.contains("\u20B9"))
    assertFalse(combined,combined.contains("500"))
    assertFalse(combined,combined.contains("\uE000"))
    val two=spokenWithEnglishClock("9:00 to 17:30 costs \u20B9100 only",false)
    assertTrue(two,two.contains("9 AM"))
    assertTrue(two,two.contains("5 30 PM"))
    assertTrue(two,two.contains("நூறு"))
 }
}
