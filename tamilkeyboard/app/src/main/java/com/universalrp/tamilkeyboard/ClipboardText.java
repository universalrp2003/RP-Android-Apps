package com.universalrp.tamilkeyboard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The clipboard side of the keyboard: what to show, and what the keys mean.
 *
 * <p>Kept free of Android types on purpose. The chat does not keep a history of what was typed, and
 * neither should the keyboard keep a history of what was copied — a saved clipboard list is a
 * plaintext record of the person's other apps, sitting inside a module whose whole purpose is to
 * leave no readable trace. So this offers the one thing the system clipboard still holds, and
 * nothing else.
 *
 * <p>Every string here is short on purpose (owner rule: symbols, not sentences).
 */
public final class ClipboardText {
    private ClipboardText() { }

    /** The system clipboard holds nothing usable: empty, null, or a non-text clip. */
    public static final String NOTHING = "📋 none";

    /** Shown instead of the plaintext when the system clip is marked sensitive (Android 13+). */
    public static final String SENSITIVE = "📋 ••••";

    /** How much of a long clip is shown on the key. The full text is still what gets pasted. */
    public static final int LABEL_CHARS = 18;

    /**
     * The key label for a clip, or {@link #NOTHING} when there is nothing to paste. A sensitive
     * clip shows only the mask: the preview never reveals it, but tap-to-paste still works.
     */
    public static String pasteLabel(String clip, boolean sensitive) {
        if (clip == null || clip.isEmpty()) return NOTHING;
        if (sensitive) return SENSITIVE;
        return pasteLabel(clip);
    }

    /** The key label for a clip, or {@link #NOTHING} when there is nothing to paste. */
    public static String pasteLabel(String clip) {
        if (clip == null || clip.isEmpty()) return NOTHING;
        // Newlines would resize the key row and shift the whole keyboard; a clip is one label.
        String flat = clip.replaceAll("\\s+", " ").trim();
        if (flat.isEmpty()) return NOTHING;
        String shown = flat.length() <= LABEL_CHARS ? flat : flat.substring(0, LABEL_CHARS - 1) + "…";
        return "📋 " + shown;
    }

    /** The keys offered, in order. "copy" and "cut" need a selection; "all" does not. */
    public static List<String> actions(boolean hasSelection, boolean hasText) {
        List<String> out = new ArrayList<>();
        out.add("paste");
        if (hasText) out.add("all");
        if (hasSelection) {
            out.add("copy");
            out.add("cut");
        }
        return Collections.unmodifiableList(out);
    }

    /**
     * How many characters an action removes from the editor: "all" clears everything, "cut" clears
     * what is selected, everything else changes nothing.
     */
    public static int removedBy(String action, int textLength, int selectionStart, int selectionEnd) {
        if ("all".equals(action)) return Math.max(0, textLength);
        if ("cut".equals(action)) return Math.max(0, Math.abs(selectionEnd - selectionStart));
        return 0;
    }

    /** The part of the text that an action copies: all of it, or the selection. Never "paste". */
    public static String copiedBy(String action, String text, int selectionStart, int selectionEnd) {
        if (text == null) return null;
        if ("all".equals(action)) return text.isEmpty() ? null : text;
        if ("copy".equals(action) || "cut".equals(action)) {
            int start = Math.min(selectionStart, selectionEnd);
            int end = Math.max(selectionStart, selectionEnd);
            if (start < 0 || end > text.length() || start >= end) return null;
            String part = text.substring(start, end);
            // Newlines are kept here: a person copying a paragraph expects the paragraph.
            return part.isEmpty() ? null : part;
        }
        return null;
    }

    /** True when the clipboard content is text this keyboard can paste. */
    public static boolean isPasteable(CharSequence clip) {
        if (clip == null) return false;
        for (int i = 0; i < clip.length(); i++) {
            if (!Character.isWhitespace(clip.charAt(i))) return true;
        }
        return false;
    }
}
