package com.universalrp.smartvision
import org.junit.Test
import org.junit.Assert.*
class LocalTest {
 @Test fun conversation(){assertFalse(visualQuestion("i thought about that"));assertTrue(visualQuestion("அடுப்பு எங்கே"));assertTrue(visualQuestion("what was that"));assertEquals("television",canonical("TV"));assertEquals("சோபா",localized(canonical("sofa"),true));assertFalse(narrate(emptyMap(),false).contains("50%"))}
 @Test fun samplingStartsAtOne(){ assertEquals(1,sampling(0));assertEquals(1,sampling(2048));assertEquals(4,sampling(6000)) }
 @Test fun focusAndAgreement(){val a=floatArrayOf(300f,300f,700f,700f);assertTrue(matchesCenter(a));assertEquals(1f,overlap(a,a),.01f);assertEquals(0f,overlap(a,floatArrayOf(0f,0f,100f,100f)),.01f)}
 @Test fun distance(){assertEquals(0.0,difference("ABC","ABC"),.01);assertTrue(difference("AAA","ZZZ")>10)}
 @Test fun dualPrefersStrongDetection(){
    val weak=OverlayView.Obj(1,"man",.43,floatArrayOf(20f,20f,320f,900f),emptyList())
    val strong=weak.copy(name="person",score=.84)
    val other=strong.copy(box=floatArrayOf(510f,20f,910f,900f))
    assertEquals(listOf(strong,other),combine(listOf(weak),listOf(strong,other),false))
    assertEquals(listOf(strong),combine(listOf(weak),listOf(strong,other),true))
 }
 @Test fun normalizedExamples(){
    assertEquals(1.0,similarity(byteArrayOf(3,-1),byteArrayOf(6,-2)),.001)
    assertEquals(0.0,similarity(byteArrayOf(0,0),byteArrayOf(6,-2)),.001)
    assertEquals(0.0,similarity(byteArrayOf(2),byteArrayOf(6,-2)),.001)
 }
 @Test fun bilingualSearch(){
    assertTrue(target("Wastebasket","Trash box"))
    assertTrue(target("black sandals","செருப்பு"))
    assertTrue(target("குப்பைத்தொட்டி","dustbin"))
    assertFalse(target("person","slippers"))
    assertFalse(target("cabinet","trash box"))
 }
 @Test fun feedback(){
    assertTrue(possibleBin("basket","குப்பை தொட்டி"))
    assertFalse(possibleBin("basket","leg"))
    assertFalse(reliableReading("Air is everywhere",77))
    assertFalse(reliableReading("aன் s2rr",95))
    assertTrue(reliableReading("Air is everywhere",95))
    assertEquals("இது என்ன",heardOnce("இது என்ன? இது என்ன?"))
 }
 @Test fun repeatedCaption(){
    assertEquals("A calculator, a notebook, a pen",cleanAnswer("A calculator, a notebook, a pen, a calculator, a calculator"))
 }
 @Test fun documentQuality(){
    assertFalse(Reading("A page with mistakes",90,listOf(98,99,99,30)).automatic)
    assertTrue(Reading("A clean page",94,listOf(95,96,91)).automatic)
    assertFalse(Reading("Lost",95,listOf(95)).betterThan(Reading("A complete longer sentence",80,listOf(80))))
    assertEquals(100,gutter(IntArray(200){if(it in 95..104)0 else 20}))
    assertNull(gutter(IntArray(200){10}))
 }
}
