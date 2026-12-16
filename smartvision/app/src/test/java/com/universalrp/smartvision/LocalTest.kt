package com.universalrp.smartvision
import org.junit.Test
import org.junit.Assert.*
class LocalTest {
 @Test fun samplingStartsAtOne(){ assertEquals(1,sampling(0));assertEquals(1,sampling(2048));assertEquals(4,sampling(6000)) }
 @Test fun focusAndAgreement(){val a=floatArrayOf(300f,300f,700f,700f);assertTrue(matchesCenter(a));assertEquals(1f,overlap(a,a),.01f);assertEquals(0f,overlap(a,floatArrayOf(0f,0f,100f,100f)),.01f)}
 @Test fun distance(){assertEquals(0.0,difference("ABC","ABC"),.01);assertTrue(difference("AAA","ZZZ")>10)}
}
