package com.universalrp.tamilkeyboard;

/** Pure conservative rules; callers must first enforce editor privacy restrictions. */
final class TypingPolicy {
    private TypingPolicy() { }
    static boolean sentenceStart(CharSequence before) {
        if (before == null) return false;
        for (int i = before.length() - 1; i >= 0; i--) {
            char c = before.charAt(i);
            if (c == '\n' || c == '\r') return true;
            if (Character.isWhitespace(c)) continue;
            if (c == '.' && i > 0 && Character.isDigit(before.charAt(i - 1))) return false;
            return c == '.' || c == '!' || c == '?';
        }
        return true;
    }
    static boolean spaceAfterPunctuation(String mark, CharSequence before, CharSequence after) {
        if (!(".".equals(mark) || "!".equals(mark) || "?".equals(mark))) return false;
        if (before == null || before.length() == 0 || after == null || after.length() != 0) return false;
        int last = Character.codePointBefore(before, before.length());
        int type = Character.getType(last);
        if (!Character.isLetter(last) && type != Character.NON_SPACING_MARK && type != Character.COMBINING_SPACING_MARK) return false;
        // Avoid interfering with common address, URL and number-like tokens.
        int start = before.length();
        while (start > 0 && !Character.isWhitespace(before.charAt(start - 1))) start--;
        String token = before.subSequence(start, before.length()).toString();
        return !token.contains("@") && !token.contains("/") && !token.contains("\\") && !token.contains(".") && !token.contains(":");
    }
}
