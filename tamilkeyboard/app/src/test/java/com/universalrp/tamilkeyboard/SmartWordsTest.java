package com.universalrp.tamilkeyboard;
import org.junit.Test;
import static org.junit.Assert.*;
public class SmartWordsTest {
    @Test public void typing() {
        assertEquals("வணக்கம்",SmartWords.roman("vanakkam"));
        assertEquals("கவி",SmartWords.roman("kavi"));
        assertEquals("திருச்சி",SmartWords.roman("trichy"));
        assertEquals("receive",SmartWords.correct("recive",false));
        assertNull(SmartWords.correct("keybord",false));
        assertEquals("keyboard",SmartWords.correct("keybord",true));
        assertNull(SmartWords.correct("Ramesh",true));
        assertEquals("Good morning!",SmartWords.shortcut(";gm"));
        assertTrue(SmartWords.next("Hi how are ").startsWith("you"));
        assertEquals("1,23,456",SmartWords.indian("123456"));
        assertEquals("நூற்று ஐந்து",SmartWords.number(105,true));
    }
}
