package com.rpideas.secretmessage.wifitest

import org.junit.Assert.*
import org.junit.Test

class CalculatorMathTest {
    @Test fun basicOperationsAndPinInput() {
        val c = CalculatorMath()
        "001234".forEach { c.key(it.toString()) }
        assertEquals("001234", c.plainDigits)
        c.key("AC")
        listOf("1", "2", "+", "7", "=").forEach(c::key)
        assertEquals("19", c.display)
        assertNull(c.plainDigits)
        listOf("÷", "2", "=").forEach(c::key)
        assertEquals("9.5", c.display)
    }
    @Test fun zeroDivisionIsAnErrorNotAnException() {
        val c = CalculatorMath()
        listOf("5", "÷", "0", "=").forEach(c::key)
        assertEquals("Error", c.display)
        c.key("7")
        assertEquals("7", c.display)
    }
    @Test fun onlyPlainDigitsCanUnlock() {
        val c = CalculatorMath()
        listOf("1", ".", "2", "3").forEach(c::key)
        assertNull(c.plainDigits)
        c.key("AC"); listOf("1", "+", "2").forEach(c::key)
        assertNull(c.plainDigits)
        c.key("AC"); listOf("0", "0", "1", "⌫").forEach(c::key)
        assertEquals("00", c.plainDigits)
    }
    @Test fun pinRules() {
        assertTrue(CalculatorMode.validPin("001234"))
        assertTrue(CalculatorMode.validPin("1".repeat(16)))
        assertFalse(CalculatorMode.validPin("12345"))
        assertFalse(CalculatorMode.validPin("1".repeat(17)))
        assertFalse(CalculatorMode.validPin("1234a6"))
    }
}
