package com.universalrp.tamilkeyboard;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Small, deliberately conservative offline suggestions; never learns or persists user text. */
public final class SuggestionEngine {
    public static final class Suggestion {
        public final String label, oldText, replacement;
        Suggestion(String label, String oldText, String replacement) {
            this.label = label; this.oldText = oldText; this.replacement = replacement;
        }
    }
    private final List<String> english, tamil;
    // Hash copies for O(1) exact-match lookups on the IME thread; the frequency-ordered
    // lists above stay for prefix scans and one-edit spelling offers.
    private final Set<String> englishSet, tamilSet;
    public SuggestionEngine(List<String> english, List<String> tamil) {
        this.english = english; this.tamil = tamil;
        this.englishSet = english == null ? Collections.<String>emptySet() : new HashSet<>(english);
        this.tamilSet = tamil == null ? Collections.<String>emptySet() : new HashSet<>(tamil);
    }
    static boolean isWord(int cp) {
        int t = Character.getType(cp);
        return Character.isLetter(cp) || t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK;
    }
    static String lastWord(String s) {
        int i = s.length();
        while (i > 0) {
            int c = s.codePointBefore(i);
            if (!isWord(c)) break;
            i -= Character.charCount(c);
        }
        return s.substring(i);
    }
    static String normalized(String s) { return Normalizer.normalize(s, Normalizer.Form.NFC).toLowerCase(Locale.ROOT); }
    static String caseMatch(String word, String original) {
        if (!original.isEmpty() && Character.isUpperCase(original.codePointAt(0))) {
            if (original.length() > 1 && original.equals(original.toUpperCase(Locale.ROOT))) return word.toUpperCase(Locale.ROOT);
            return word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1);
        }
        return word;
    }
    /** Exact offline dictionary match, never a guessed completion or spelling correction. */
    boolean isCompleteWord(String word, boolean ta) {
        if (word == null || word.isEmpty() || word.codePointCount(0, word.length()) > 32) return false;
        return (ta ? tamilSet : englishSet).contains(normalized(word));
    }
    // True for a single insert/delete/replace or adjacent transposition, measured in code points.
    static boolean oneEdit(String a, String b) {
        int[] x = a.codePoints().toArray(), y = b.codePoints().toArray();
        if (Math.abs(x.length - y.length) > 1 || a.equals(b)) return false;
        int i = 0, j = 0, errors = 0;
        while (i < x.length && j < y.length) {
            if (x[i] == y[j]) { i++; j++; continue; }
            if (++errors > 1) return false;
            if (x.length == y.length && i + 1 < x.length && x[i] == y[j+1] && x[i+1] == y[j]) { i += 2; j += 2; }
            else if (x.length > y.length) i++;
            else if (y.length > x.length) j++;
            else { i++; j++; }
        }
        if (i < x.length || j < y.length) errors++;
        return errors == 1;
    }
    public List<Suggestion> suggest(String before, boolean ta) {
        List<Suggestion> out = new ArrayList<>();
        if (before == null || before.isEmpty()) return out;
        // Grammar hints are offers only. Repetition can be intentional, particularly in Tamil.
        if (before.endsWith(" ")) {
            String trimmed = before.substring(0, before.length()-1);
            String second = lastWord(trimmed);
            int boundary = trimmed.length() - second.length();
            if (boundary > 0 && trimmed.charAt(boundary-1) == ' ' && !second.isEmpty()) {
                String first = lastWord(trimmed.substring(0, boundary-1));
                if (!first.isEmpty() && normalized(first).equals(normalized(second))) {
                    String old = first + " " + second + " ";
                    out.add(new Suggestion("Repeated? → " + first, old, first + " "));
                }
            }
            return out;
        }
        String word = lastWord(before);
        if (word.isEmpty() || word.codePointCount(0, word.length()) > 32) return out;
        String key = normalized(word);
        List<String> dictionary = ta ? tamil : english;
        for (String candidate : dictionary) {
            if (candidate.startsWith(key) && !candidate.equals(key)) {
                String display = ta ? candidate : caseMatch(candidate, word);
                out.add(new Suggestion(display, word, display));
                if (out.size() == 3) return out;
            }
        }
        if (key.codePointCount(0, key.length()) >= 3 && !(ta ? tamilSet : englishSet).contains(key)) {
            for (String candidate : dictionary) {
                if (oneEdit(key, candidate)) {
                    String display = ta ? candidate : caseMatch(candidate, word);
                    out.add(new Suggestion(display, word, display));
                    if (out.size() == 3) break;
                }
            }
        }
        return out;
    }
}
