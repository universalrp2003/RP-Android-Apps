package com.rpideas.secretmessage.wifitest

import java.math.BigDecimal
import java.math.MathContext

/** Bounded basic calculator, evaluated left-to-right, with no expression interpreter. */
internal class CalculatorMath {
    var display: String = "0"
        private set
    private var accumulator: BigDecimal? = null
    private var operation: Char? = null
    private var fresh = true
    var plainDigits: String? = null
        private set

    fun key(key: String) {
        when (key) {
            "AC" -> clear()
            "⌫" -> {
                if (!fresh) {
                    display = display.dropLast(1).ifEmpty { "0" }
                    plainDigits = plainDigits?.dropLast(1)?.ifEmpty { null }
                }
            }
            in listOf("+", "−", "×", "÷") -> {
                if (!fresh && operation != null) calculate()
                accumulator = display.toBigDecimalOrNull()
                operation = key.single()
                fresh = true
                plainDigits = null
            }
            "=" -> { calculate(); plainDigits = null }
            "." -> {
                if (fresh) display = "0"
                if (!display.contains('.') && display.length < 20) display += "."
                fresh = false
                plainDigits = null
            }
            else -> if (key.length == 1 && key[0] in '0'..'9') {
                if (fresh) { display = ""; plainDigits = if (operation == null) "" else null }
                if (display.length < 20) {
                    display += key
                    plainDigits = plainDigits?.plus(key)
                }
                fresh = false
            }
        }
    }

    private fun calculate() {
        val left = accumulator ?: return
        val right = display.toBigDecimalOrNull() ?: return
        val result = try {
            when (operation) {
                '+' -> left.add(right)
                '−' -> left.subtract(right)
                '×' -> left.multiply(right)
                '÷' -> left.divide(right, MathContext.DECIMAL64)
                else -> return
            }
        } catch (_: ArithmeticException) { null }
        display = result?.stripTrailingZeros()?.toPlainString()?.takeIf { it.length <= 30 } ?: "Error"
        accumulator = null
        operation = null
        fresh = true
    }

    private fun clear() { display = "0"; accumulator = null; operation = null; fresh = true; plainDigits = null }
}
