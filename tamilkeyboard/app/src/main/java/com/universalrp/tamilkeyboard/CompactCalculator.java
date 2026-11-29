package com.universalrp.tamilkeyboard;

import java.math.BigDecimal;
import java.math.MathContext;

/** Offline, left-to-right arithmetic. The expression exists only in memory. */
final class CompactCalculator {
    String display = "0", operator, expression = "";
    BigDecimal left;
    boolean waiting, error, approximate, leftApproximate, finished;
    void clear() { display = "0"; operator = null; expression = ""; left = null; waiting = error = approximate = leftApproximate = finished = false; }
    private String operand() { return !expression.isEmpty() && display.startsWith("-") ? "(" + display + ")" : display; }
    String fullText() {
        if (error) return expression.isEmpty() ? display : expression + "=" + display;
        if (finished) return expression + (approximate ? "≈" : "=") + display;
        if (operator != null) return expression + (waiting ? "" : operand());
        return display;
    }
    String insertion() {
        if (error || waiting) return null;
        if (operator != null) press("=");
        return error ? null : fullText();
    }
    void press(String key) {
        if (key.equals("C")) { clear(); return; }
        boolean digit = key.length() == 1 && key.charAt(0) >= '0' && key.charAt(0) <= '9';
        if ((error || finished) && (digit || key.equals("."))) clear();
        if (error) return;
        if (digit || key.equals(".")) {
            if (waiting) display = "0";
            if (key.equals(".")) { if (!display.contains(".")) display += "."; }
            else if (display.replaceAll("[^0-9]", "").length() < 40) {
                display = display.equals("0") ? key : display.equals("-0") ? "-" + key : display + key;
            }
            waiting = false; approximate = false; finished = false; return;
        }
        if (key.equals("±")) {
            if (waiting || finished) { display = "0"; if (finished) { expression = ""; operator = null; approximate = leftApproximate = false; } }
            display = display.startsWith("-") ? display.substring(1) : "-" + display;
            waiting = finished = false; return;
        }
        if (key.equals("⌫")) {
            if (finished) { clear(); return; }
            if (!waiting) { display = display.substring(0, display.length()-1); if (display.isEmpty() || display.equals("-")) display = "0"; approximate = false; }
            return;
        }
        if (key.equals("+") || key.equals("−") || key.equals("×") || key.equals("÷")) {
            if (operator != null && waiting) { operator = key; expression = expression.substring(0, expression.length()-1) + key; return; }
            if (finished) { expression = ""; finished = false; }
            String next = expression + operand();
            if (next.length() > 2048) { error = true; display = "Error: calculation too long"; return; }
            expression = next;
            if (operator != null && !calculate()) return;
            left = new BigDecimal(display); operator = key; expression += key;
            leftApproximate = approximate; waiting = true; return;
        }
        if (key.equals("=") && operator != null && !waiting) {
            String next = expression + operand();
            if (next.length() > 2048) { error = true; display = "Error: calculation too long"; return; }
            expression = next;
            if (!calculate()) return;
            left = null; operator = null; waiting = false; finished = true;
        }
    }
    private boolean calculate() {
        BigDecimal b = new BigDecimal(display), result;
        boolean rounded = leftApproximate;
        switch (operator) {
            case "+": result = left.add(b); break;
            case "−": result = left.subtract(b); break;
            case "×": result = left.multiply(b); break;
            case "÷":
                if (b.signum() == 0) { display = "Error: divide by zero"; error = true; return false; }
                try { result = left.divide(b); } catch (ArithmeticException e) { result = left.divide(b, MathContext.DECIMAL128); rounded = true; }
                break;
            default: throw new IllegalStateException("Unknown calculator operator");
        }
        display = result.stripTrailingZeros().toPlainString();
        if (display.length() > 1000) { display = "Error: result too large"; error = true; return false; }
        approximate = rounded; return true;
    }
}
