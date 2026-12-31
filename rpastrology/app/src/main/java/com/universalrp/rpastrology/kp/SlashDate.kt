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

    /**
     * Normalizes any accepted stored form to dd/MM/yyyy display
     * text. ISO yyyy-MM-dd (e.g. a LocalDate.toString() fed into a
     * date field) becomes "15/12/2002" instead of being re-read as
     * ddMMyyyy digits ("20021215" -> "20/02/1215" — the 0.8.10 BTR
     * prediction-anchor bug). Slash/partial typed text and
     * unparseable values pass through unchanged.
     */
    fun toDisplayText(text: String): String {
        val t = text.trim()
        if (t.contains('-')) {
            return parse(t)?.let { format(it) } ?: t
        }
        return t
    }

    /**
     * Year range every date picker is built with (0.8.22). Historical
     * charts (Einstein 1879, Vivekananda 1863, Gandhi 1869) need years
     * before 1900; the Material3 default 1900..2100 threw. Every picker
     * passes this as yearRange, so the clamp below stays inside it.
     */
    val PICKER_YEARS: IntRange = 1800..2150

    /** Clamp so an out-of-range typed or stored date can never crash a picker. */
    fun pickerSafe(date: LocalDate): LocalDate = date.coerceIn(
        LocalDate.of(PICKER_YEARS.first, 1, 1),
        LocalDate.of(PICKER_YEARS.last, 12, 31)
    )
}
