package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class SuggestionEngineTest {
    private final SuggestionEngine engine = new SuggestionEngine(
        Arrays.asList("welcome", "well", "world", "hello", "there"),
        Arrays.asList("வணக்கம்", "வாழ்க்கை", "தமிழ்", "தமிழகம்"));
    @Test public void wordSpacingAcceptsOnlyExactDictionaryWords() {
        assertTrue(engine.isCompleteWord("HELLO", false));
        assertTrue(engine.isCompleteWord("தமிழ்", true));
        assertFalse(engine.isCompleteWord("hel", false));
        assertFalse(engine.isCompleteWord("helo", false));
        assertFalse(engine.isCompleteWord("hello", true));
        assertFalse(engine.isCompleteWord("", false));
    }
    @Test public void englishCompletionPreservesCase() {
        List<SuggestionEngine.Suggestion> s = engine.suggest("Welc", false);
        assertEquals("Welcome", s.get(0).replacement);
        assertEquals("Welc", s.get(0).oldText);
    }
    @Test public void tamilCompletionKeepsMarks() {
        assertEquals("தமிழ்", engine.suggest("தமிழ", true).get(0).replacement);
        assertEquals("தமிழ்", SuggestionEngine.lastWord("இது தமிழ்"));
    }
    @Test public void spellingIsAnOfferNotAnAutomaticEdit() {
        assertEquals("hello", engine.suggest("helo", false).get(0).replacement);
        assertTrue(SuggestionEngine.oneEdit("hlelo", "hello"));
        assertFalse(SuggestionEngine.oneEdit("same", "same"));
    }
    @Test public void duplicateHintInBothLanguagesIsOptional() {
        assertEquals("the ", engine.suggest("the the ", false).get(0).replacement);
        assertEquals("தமிழ் ", engine.suggest("தமிழ் தமிழ் ", true).get(0).replacement);
        assertTrue(engine.suggest("one two ", false).isEmpty());
    }
    @Test public void exactMatchUsesSetLookupWithDuplicateEntries() {
        // Duplicate dictionary entries must not change exact-match behaviour (set-backed).
        SuggestionEngine dup = new SuggestionEngine(
            Arrays.asList("hello", "hello", "world"), Arrays.asList("தமிழ்", "தமிழ்"));
        assertTrue(dup.isCompleteWord("hello", false));
        assertTrue(dup.isCompleteWord("HELLO", false));
        assertTrue(dup.isCompleteWord("தமிழ்", true));
        assertFalse(dup.isCompleteWord("hell", false));
        assertFalse(dup.isCompleteWord("hello", true));
        // A known word gets completions only; the one-edit path stays closed for it.
        assertTrue(dup.suggest("hell", false).stream().anyMatch(s -> s.replacement.equals("hello")));
    }
    @Test public void noSuggestionsOnBlankOrVeryLongWord() {
        assertTrue(engine.suggest("", false).isEmpty());
        assertTrue(engine.suggest("a".repeat(33), false).isEmpty());
    }
}
