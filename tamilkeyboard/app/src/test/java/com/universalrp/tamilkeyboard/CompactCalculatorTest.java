package com.universalrp.tamilkeyboard;
import static org.junit.Assert.*;
import org.junit.Test;

public class CompactCalculatorTest {
    private CompactCalculator calc(String... keys) { CompactCalculator c = new CompactCalculator(); for (String key : keys) c.press(key); return c; }
    @Test public void usesLeftToRightDecimalArithmetic() {
        CompactCalculator c = calc("2", "+", "3", "×", "4", "=");
        assertEquals("20", c.display); assertFalse(c.approximate);
        assertEquals("0.3", calc(".", "1", "+", ".", "2", "=").display);
        assertEquals("-3", calc("5", "±", "+", "2", "=").display);
    }
    @Test public void divisionAndErrorRecoveryAreExplicit() {
        CompactCalculator repeating = calc("1", "÷", "3", "=");
        assertTrue(repeating.approximate);
        assertTrue(repeating.display.startsWith("0.333"));
        assertFalse(calc("1", "÷", "4", "=").approximate);
        CompactCalculator error = calc("1", "÷", "0", "=");
        assertTrue(error.error); assertTrue(error.display.contains("zero"));
        error.press("C"); assertEquals("0", error.display); assertFalse(error.error);
    }
    @Test public void correctionAndOperatorChangesWork() {
        assertEquals("6", calc("1", "2", "⌫", "+", "×", "6", "=").display);
        assertEquals("0", calc("1", "⌫").display);
        CompactCalculator c = calc("8", "+", "2", "="); c.press("7"); assertEquals("7", c.display);
        c.clear(); assertEquals("0", c.display);
    }
}
