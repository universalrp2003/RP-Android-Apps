package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import org.junit.Test;

public class TypingPolicyTest {
    @Test public void beginningOfEnglishSentences() {
        assertTrue(TypingPolicy.sentenceStart(""));
        assertTrue(TypingPolicy.sentenceStart("hello. "));
        assertTrue(TypingPolicy.sentenceStart("hello?\n"));
        assertFalse(TypingPolicy.sentenceStart("hello "));
        assertFalse(TypingPolicy.sentenceStart("3."));
        assertFalse(TypingPolicy.sentenceStart(null));
    }
    @Test public void punctuationSpaceDoesNotBreakCommonSensitiveCases() {
        assertTrue(TypingPolicy.spaceAfterPunctuation(".", "Hello", ""));
        assertTrue(TypingPolicy.spaceAfterPunctuation("!", "வணக்கம்", ""));
        assertFalse(TypingPolicy.spaceAfterPunctuation(".", "3", ""));
        assertFalse(TypingPolicy.spaceAfterPunctuation(".", "site.com", ""));
        assertFalse(TypingPolicy.spaceAfterPunctuation(".", "a@b", ""));
        assertFalse(TypingPolicy.spaceAfterPunctuation("?", "hello", " more"));
        assertFalse(TypingPolicy.spaceAfterPunctuation("?", "hello", null));
        assertFalse(TypingPolicy.spaceAfterPunctuation(",", "hello", ""));
    }
}
