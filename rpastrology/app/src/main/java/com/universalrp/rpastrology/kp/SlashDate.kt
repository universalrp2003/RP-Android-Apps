package com.universalrp.rpastrology.kp

import java.time.LocalDate

/**
 * dd/MM/yyyy manual-date handling (owner 0.8.3): raw-digit display
 * formatting with auto-slashes, strict real-calendar validation,
 * and backward-compatible parsing of saved yyyy-MM-dd data.
 * Internal storage stays ISO (yyyy-MM-dd); UI always shows dd/MM/yyyy.
 */
object SlashDate {

    /** Digits only, capped at 8 (ddMMyyyy). */
    fun digitsOf(text: String): String = text.filter { it.isDigit() }.take(8)

    /** "13081981" -> "13/08/1981"; partial input formats progressively. */
    fun displayOf(rawDigits: String): String {
        val d = digitsOf(rawDigits)
        val sb = StringBuilder(d.length + 2)
        sb.append(d.take(2))
        if (d.length > 2) {
            sb.append('/')
            sb.append(d.substring(2, minOf(4, d.length)))
        }
        if (d.length > 4) {
            sb.append('/')
            sb.append(d.substring(4))
        }
        return sb.toString()
    }

    /** dd/MM/yyyy display format. */
    fun format(date: LocalDate): String =
        "%02d/%02d/%04d".format(date.dayOfMonth, date.monthValue, date.year)

    /** Strict parse of exactly 8 digits ddMMyyyy (real calendar date). */
    fun parseDigits(rawDigits: String): LocalDate? {
        val d = digitsOf(rawDigits)
        if (d.length != 8) return null
        return runCatching {
            LocalDate.of(
                d.substring(4).toInt(),
                d.substring(2, 4).toInt(),
                d.substring(0, 2).toInt()
            )
        }.getOrNull()
    }

    /**
     * Parses dd/MM/yyyy (also bare ddMMyyyy) and, for backward
     * compatibility with saved charts, ISO yyyy-MM-dd. Returns null
     * for anything that is not a real calendar date.
     */
    fun parse(text: String): LocalDate? {
        val t = text.trim()
        if (t.isEmpty()) return null
        if (t.contains('/')) {
            val parts = t.split('/')
            if (parts.size == 3) {
                val d = parts[0].toIntOrNull()
                val m = parts[1].toIntOrNull()
                val y = parts[2].toIntOrNull()
                if (d != null && m != null && y != null) {
                    return runCatching { LocalDate.of(y, m, d) }.getOrNull()
                }
            }
            return parseDigits(t)
        }
        if (t.contains('-')) {
            return runCatching { LocalDate.parse(t) }.getOrNull()
        }
        return parseDigits(t)
    }
}
