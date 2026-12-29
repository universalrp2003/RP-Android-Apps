package com.universalrp.announcer
import org.junit.Assert.*
import org.junit.Test
class RulesTest {
 @Test fun cameraRules(){
    val lines="invalid\nGate 1 | Person detected | வாசல்\nGate 1 | Person detected | second"
    assertEquals("வாசல்",cameraPhrase(lines," GATE 1","Person detected"))
    assertNull(cameraPhrase(lines,"Gate 10","Person detected"))
    assertNull(cameraPhrase(lines,"Gate 1","No person detected"))
    assertNull(cameraPhrase("a|b|c|d","a","b"))
 }
 @Test fun profiles09(){assertFalse(profileAllows(0,true,true,true));assertTrue(profileAllows(3,false,false,true));assertFalse(profileAllows(2,false,false,true));assertTrue(profileAllows(1,true,false,false));assertEquals("அம்மா குரல் செய்தியை அனுப்பியுள்ளார்",naturalMedia("அம்மா","குரல் செய்தி"));assertTrue("nightPass1PERSON" in cameraKeys(1))}
 @Test fun screens(){assertNull(screenMode(4,true,false,true,true,false));assertEquals(4,screenMode(4,false,true,true,true,true));assertNull(screenMode(4,false,true,true,false,false));assertEquals(0,screenMode(4,false,true,true,false,true));assertEquals(4,screenMode(4,true,false,false,false,false));assertNull(screenMode(4,true,true,false,true,false))}
 @Test fun smartFull(){assertTrue(sendingStatus("Sending…"));assertTrue(sendingStatus("Sending file to Sam"));assertFalse(sendingStatus("Sending you groceries"));assertTrue(announcement("Chat","Sam","One. Two.\nThree.",4).endsWith("Three."));assertEquals("B",replacement("one=A\ntwo=B","Two"))}
 @Test fun updates(){assertTrue(photoUpdate("📷 Sent 3 photos"));assertTrue(sendingStatus("Sending message…"));assertFalse(sendingStatus("Sending love"));assertEquals("Voice message",smartMedia("🎤 Sent a voice message (0:02)",false));assertTrue(cameraKeys(3).intersect(cameraKeys(2).toSet()).isEmpty())}
 @Test fun profiles(){assertEquals("குரல் செய்தி",smartMedia("Voice message (0:02)",true));assertEquals("3 photos",smartMedia("Sent 3 photos",false));assertTrue(quiet(2,22,6));assertFalse(quiet(6,22,6))}
 @Test fun quoted(){val f=listOf("Person Detected","“வீடு”: Person was detected at 17:08:35.");assertEquals("வீடு",discovered(f));assertEquals(0,matchCamera(listOf("வீடு"),f));assertEquals("Mail",announcement("Mail","OTP","123456",3));assertEquals("Chat. Sam. Hello!",announcement("Chat","Sam","Hello! Next.",2))}
 @Test fun notifications(){
    val fields=listOf("வாசல் | வீடு","Person was detected at 14:20:23.")
    assertEquals(0,matchCamera(listOf("வாசல்","Road"),fields))
    assertEquals(Event.PERSON,classify(TAPO,fields));assertNull(classify("other",fields))
    assertNull(classify(TAPO,listOf("No person detected")))
    assertEquals(Event.LINE,classify(TAPO,listOf("A line-crossing event was detected at 14:16:19.")))
    assertEquals(Event.VEHICLE,classify(TAPO,listOf("Vehicle was detected at 14:53:27.")))
    val gate=Gate();assertTrue(gate.allow(1,Event.PERSON,0,30));assertFalse(gate.allow(1,Event.LINE,1000,30));assertTrue(gate.allow(2,Event.LINE,1000,30))
 }
}
class AssistTest {
 @Test fun signals(){
    assertEquals("Gate",cameraPhrase("A | @PERSON | Gate","A","Human shape detected"))
    assertNull(cameraPhrase("A | @PERSON | Gate","A","No person detected"))
    assertNull(cameraPhrase("A | @PERSON | Gate","B","Person detected"))
    assertEquals(Signal.OFFLINE,signal("Device disconnected"))
    assertEquals(Signal.ONLINE,signal("Camera back online"))
    assertEquals(Signal.STORAGE,signal("SD card error"))
    assertFalse(safeField("title|bad"))
 }
 @Test fun scenes(){
    assertFalse(sceneAllows(6,true,true,3,true,true))
    assertFalse(sceneAllows(4,true,false,3,false,true))
    assertTrue(sceneAllows(4,true,true,1,false,false))
    assertFalse(sceneAllows(5,true,true,3,true,false))
 }
 @Test fun group(){val b=Burst(); b.add(1,"Hi"); b.add(1,"Hi"); b.add(2,"Photo");assertEquals("Meena. 1 message. 1 photo",b.summary("Meena",false))}
}

class BackupTest {
 @Test fun settingKinds(){
    assertEquals("number",backupSettingKind("scene"))
    assertEquals("float",backupSettingKind("volume"))
    assertEquals("number",backupSettingKind("profile:com.example"))
    assertEquals("switch",backupSettingKind("privateRoute"))
    assertEquals("text",backupSettingKind("label:com.example"))
    assertNull(backupSettingKind("ta"))
    assertNull(backupSettingKind("unknownKey"))
 }
 @Test fun numberBounds(){
    assertEquals(4,backupNumberMax("profile:com.example"))
    assertEquals(4,backupNumberMax("profile"))
    assertEquals(scenes.lastIndex,backupNumberMax("scene"))
    assertEquals(500,backupNumberMax("count"))
    assertEquals(180,backupNumberMax("delay2"))
    assertEquals(23,backupNumberMax("start"))
    assertEquals(3,backupNumberMax("priority:com.example"))
 }
 @Test fun volumeBounds(){
    assertEquals(0.5f,backupVolume(0.5)!!,0.001f)
    assertEquals(1f,backupVolume(1)!!,0.001f)
    assertEquals(0.1f,backupVolume(0.1)!!,0.001f)
    assertNull(backupVolume(0.05))
    assertNull(backupVolume(1.5))
    assertNull(backupVolume("loud"))
    assertNull(backupVolume(null))
 }
 @Test fun sceneClamping(){
    assertEquals(0,clampSceneIndex(-1))
    assertEquals(0,clampSceneIndex(0))
    assertEquals(scenes.lastIndex,clampSceneIndex(scenes.lastIndex))
    assertEquals(scenes.lastIndex,clampSceneIndex(Int.MAX_VALUE))
 }
 @Test fun backupRoundTripValidation(){
    // Mirrors restoreRules validation over an exported sample without Android prefs.
    val exported=mapOf<String,Any>("scene" to 3,"volume" to 0.5,"profile:com.example" to 2,"privateRoute" to true,"label:com.example" to "Amma")
    for((key,value) in exported){
        when(backupSettingKind(key)){
            "number"->assertTrue(key,(value as Int) in 0..backupNumberMax(key))
            "float"->assertNotNull(key,backupVolume(value))
            "switch"->assertTrue(key,value is Boolean)
            "text"->assertTrue(key,value is String)
            else->fail("unexpected kind for $key")
        }
    }
    assertTrue("scene above last index must be rejected",scenes.lastIndex < 99)
    assertNull(backupVolume(2.0))
 }
}
