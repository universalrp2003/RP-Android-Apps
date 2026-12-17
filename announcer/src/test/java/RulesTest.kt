package com.universalrp.announcer
import org.junit.Assert.*
import org.junit.Test
class RulesTest {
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
