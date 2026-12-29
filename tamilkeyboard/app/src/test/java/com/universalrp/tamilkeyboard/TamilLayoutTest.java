package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import org.junit.Test;

public class TamilLayoutTest {
    @Test public void independentVowelsAndConsonantForms() {
        assertArrayEquals(new String[]{"அ","ஆ","இ","ஈ","உ","ஊ","எ","ஏ","ஐ","ஒ","ஓ","ஔ"}, TamilLayout.leftKeys(null));
        assertArrayEquals(new String[]{"க்","கா","கி","கீ","கு","கூ","கெ","கே","கை","கொ","கோ","கௌ"}, TamilLayout.leftKeys("க"));
        assertArrayEquals(new String[]{"ச்","சா","சி","சீ","சு","சூ","செ","சே","சை","சொ","சோ","சௌ"}, TamilLayout.leftKeys("ச"));
        assertEquals("வௌ", TamilLayout.leftKeys("வ")[11]);
        assertEquals("க்ஷா", TamilLayout.leftKeys("க்ஷ")[1]);
    }
    @Test public void restoresKnownConsonantFormsOnly() {
        assertEquals("வ", TamilLayout.lastSyllable("வா").base);
        assertEquals("வா", TamilLayout.lastSyllable("வா").text);
        assertEquals("ழ்", TamilLayout.lastSyllable("வாழ்").text);
        assertEquals("க்ஷ", TamilLayout.lastSyllable("க்ஷா").base);
        assertEquals("கொ", TamilLayout.lastSyllable("கொ").text);
        assertNull(TamilLayout.lastSyllable("word "));
        assertNull(TamilLayout.lastSyllable(null));
    }
    @Test public void shaSyllablesResolveFromTheConsonantRow() {
        // ஶ lives in CONSONANTS[3]; the duplicate bases entry must not be needed for it.
        assertEquals("ஶ", TamilLayout.lastSyllable("ஶ").base);
        assertEquals("ஶா", TamilLayout.lastSyllable("ஶா").text);
        assertEquals("ஶௌ", TamilLayout.lastSyllable("ஶௌ").text);
    }
    @Test public void returnedArraysDoNotChangeConstants() {
        String[] vowels = TamilLayout.leftKeys(null);
        vowels[0] = "x";
        assertEquals("அ", TamilLayout.leftKeys(null)[0]);
    }
}
