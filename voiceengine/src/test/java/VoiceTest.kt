package com.universalrp.voiceengine
import org.junit.Assert.*
import org.junit.Test
class VoiceTest {
 @Test fun englishTime(){assertEquals("9 oh 5 PM",englishClock("21:05"));assertEquals("12 AM",englishClock("00:00"))}
 @Test fun casualTime(){assertEquals("காலை ஆறரை மணி",spokenTamil("06:30",true));assertEquals("மாலை ஐந்தே முக்கால் மணி",spokenTamil("17:45",true))}
 @Test fun clock(){assertEquals("அதிகாலை நான்கு மணி",spokenTamil("04:00"));assertEquals(spokenTamil("6:23 PM"),spokenTamil("18:23"));assertEquals("நள்ளிரவு பன்னிரண்டு மணி",spokenTamil("00:00"));assertTrue(spokenTamil("17 / 12 / 2026").contains("டிசம்பர்"))}
    @Test fun numericEnglishRequest(){ for(s in listOf("₹1,00,00,000","17/12/2026","17-12-2026")){assertTrue(useTamilNumbers(s,false,false,true));assertFalse(spokenTamil(s).any{it.isDigit()})} }
 @Test fun currency(){assertEquals("ஒரு கோடியே தொண்ணூற்று ஏழு லட்சத்து அறுபத்து நான்கு ஆயிரத்து அறுநூற்று ஐம்பத்து நான்கு ரூபாய்",spokenTamil("ரூபாய் 19764654"));assertEquals(spokenTamil("₹1,97,64,654"),spokenTamil("ரூபாய் 19764654"));assertEquals("ஐந்து ரூபாய் ஐம்பது காசுகள்",spokenTamil("₹5.50"));assertEquals("மாலை நான்கு மணி முப்பது நிமிடங்கள்",spokenTamil("4:30 PM"))}
 @Test fun catalog(){assertEquals(setOf("ta_in_valluvar_medium","ta_in_rasa_female","ta_in_rasa_male","en_in_spicor_research","en_us_amy_low","en_us_lessac_medium","en_us_libritts_r_medium"),packs.map{it.id}.toSet());assertEquals(2,packs.count{it.recommended});assertTrue(packs.all{it.downloads.all{d->d.sha256.length==64}})}
 @Test fun voiceLocalesAndPins(){
  assertEquals("en-IN", SherpaVoiceCatalog.byId("en_in_spicor_research")!!.localeTag)
  assertArrayEquals(arrayOf("eng","IND",""), packLocaleCodes(SherpaVoiceCatalog.byId("en_in_spicor_research")!!))
  assertArrayEquals(arrayOf("eng","USA",""), packLocaleCodes(SherpaVoiceCatalog.byId("en_us_amy_low")!!))
  assertEquals("en-US", SherpaVoiceCatalog.byId("en_us_amy_low")!!.localeTag)
  for(id in listOf("ta_in_rasa_female","ta_in_rasa_male","en_in_spicor_research")) {
   val pack=SherpaVoiceCatalog.byId(id)!!
   assertEquals(3,pack.downloads.size)
   assertTrue(pack.downloads.all{it.bytes>0 && it.sha256.matches(Regex("[0-9a-f]{64}"))})
   assertTrue(pack.configJsonPath.endsWith(".onnx.json"))
   assertFalse(pack.recommended)
  }
  assertTrue(SherpaVoiceCatalog.byId("en_in_spicor_research")!!.licenseNote.contains("unverified"))
 }
 @Test fun bilingual(){assertEquals(listOf(true,false,true),segments("வணக்கம் Amy தமிழ்",false,true).map{it.first});assertEquals("டாப்போ Tapology",pronounce("Tapo Tapology","Tapo=டாப்போ"))}
 @Test fun format(){assertArrayEquals(byteArrayOf(-1,127,0,0),pcm(floatArrayOf(1f,0f),22050,1f))}
}
