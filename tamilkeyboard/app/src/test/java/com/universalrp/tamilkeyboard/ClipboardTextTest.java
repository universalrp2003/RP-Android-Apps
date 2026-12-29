package com.universalrp.tamilkeyboard;
import static org.junit.Assert.*;
import org.junit.Test;
import java.util.List;

/** The clipboard row: what it shows, which keys it offers, and what those keys mean. */
public class ClipboardTextTest {
    @Test public void anEmptyClipboardOffersNothingToPaste() {
        assertEquals(ClipboardText.NOTHING, ClipboardText.pasteLabel(null));
        assertEquals(ClipboardText.NOTHING, ClipboardText.pasteLabel(""));
        // Whitespace is not something anyone can paste.
        assertFalse(ClipboardText.isPasteable("   \n\t "));
        assertTrue(ClipboardText.isPasteable("Rp"));
    }

    @Test public void aSensitiveClipIsMaskedOnTheKeyButStillPasteable() {
        assertEquals(ClipboardText.SENSITIVE, ClipboardText.pasteLabel("secret otp 482913", true));
        assertEquals("📋 ••••", ClipboardText.SENSITIVE);
        // Not sensitive: the usual one-line preview.
        assertTrue(ClipboardText.pasteLabel("hello", false).startsWith("📋 h"));
        // Nothing to paste stays nothing, sensitive or not.
        assertEquals(ClipboardText.NOTHING, ClipboardText.pasteLabel(null, true));
        assertEquals(ClipboardText.NOTHING, ClipboardText.pasteLabel("", true));
        // Masking is display-only: the text itself is still pasteable.
        assertTrue(ClipboardText.isPasteable("482913"));
    }

    @Test public void aLongClipIsShortenedOnTheKeyButPastedInFull() {
        String longClip = "0123456789abcdefghijklmnopqrstuvwxyz";
        String label = ClipboardText.pasteLabel(longClip);
        // A long clip must not stretch the key row and shift the whole keyboard. Count characters,
        // not UTF-16 units: the 📋 prefix is two units, which made this check fail on 6 Dec 2026.
        assertTrue(label.codePointCount(0, label.length()) <= 2 + ClipboardText.LABEL_CHARS);
        assertTrue(label.endsWith("…"));
        // The shortening is cosmetic only; paste still uses the original text.
        assertEquals(longClip, "0123456789abcdefghijklmnopqrstuvwxyz");
    }

    @Test public void aClipWithLineBreaksStaysOneLabel() {
        String label = ClipboardText.pasteLabel("first line\nsecond line");
        assertFalse(label.contains("\n"));
        assertTrue(label.startsWith("📋 "));
    }

    @Test public void copyAndCutNeedASelectionAndSelectAllNeedsText() {
        assertEquals(List.of("paste"), ClipboardText.actions(false, false));
        assertEquals(List.of("paste", "all"), ClipboardText.actions(false, true));
        assertEquals(List.of("paste", "all", "copy", "cut"), ClipboardText.actions(true, true));
    }

    @Test public void whatEachActionCopiesAndRemoves() {
        String text = "hello world";
        assertEquals("hello world", ClipboardText.copiedBy("all", text, 0, 0));
        assertEquals("hello", ClipboardText.copiedBy("copy", text, 0, 5));
        assertEquals("world", ClipboardText.copiedBy("cut", text, 6, 11));
        // A selection drawn backwards copies the same characters, never a reversed string.
        assertEquals("hello", ClipboardText.copiedBy("copy", text, 5, 0));
        assertNull(ClipboardText.copiedBy("paste", text, 0, 5));
        // Nothing selected: nothing to copy, and nothing is removed.
        assertNull(ClipboardText.copiedBy("copy", text, 3, 3));
        assertEquals(0, ClipboardText.removedBy("copy", text.length(), 0, 5));
        assertEquals(5, ClipboardText.removedBy("cut", text.length(), 0, 5));
        assertEquals(text.length(), ClipboardText.removedBy("all", text.length(), 0, 0));
        assertEquals(0, ClipboardText.removedBy("paste", text.length(), 0, 5));
    }
}
