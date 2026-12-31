package com.universalrp.rpastrology.kp

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 12-hour clock text handling for the Live Sky Date/Time/Place sheet
 * (owner 0.8.17): `hh:mm:ss` display with an AM/PM toggle, strict real-clock
 * validation, and a round-trip that keeps 12:00:00 AM = midnight and
 * 12:00:00 PM = noon (the two hours a naive `hour12 = hour % 12` gets wrong).
 *
 * Pure Kotlin on purpose: the sky UI must never hand a string it cannot parse
 * to the ephemeris, so every rule here is unit-tested without an Android
 * device. Internal storage stays a 24-hour [LocalTime]; only the text is
 * 12-hour.
 */
object SlashClock {

    /** Digits only, capped at 6 (hhmmss). */
    fun digitsOf(text: String): String = text.filter { it.isDigit() }.take(6)

    /** "075231" -> "07:52:31"; partial input formats progressively. */
    fun displayOf(rawDigits: String): String {
        val d = digitsOf(rawDigits)
        val sb = StringBuilder(8)
        sb.append(d.take(2))
        if (d.length > 2) {
            sb.append(':')
            sb.append(d.substring(2, minOf(4, d.length)))
        }
        if (d.length > 4) {
            sb.append(':')
            sb.append(d.substring(4))
        }
        return sb.toString()
    }

    /** 24-hour -> 12-hour reading: 0 -> 12 (midnight), 12 -> 12 (noon). */
    fun hour12(hour24: Int): Int {
        val h = ((hour24 % 24) + 24) % 24
        return when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
    }

    /** 12-hour reading + AM/PM -> 24-hour hour, or null outside 1..12. */
    fun hour24(hour12: Int, pm: Boolean): Int? = when {
        hour12 !in 1..12 -> null
        hour12 == 12 -> if (pm) 12 else 0
        pm -> hour12 + 12
        else -> hour12
    }

    fun isPm(time: LocalTime): Boolean = time.hour >= 12

    fun meridiemLabel(pm: Boolean): String = if (pm) "PM" else "AM"

    /** Editable text for [time] in 12-hour form: 00:07:05 -> "12:07:05". */
    fun clockText(time: LocalTime): String =
        String.format(
            java.util.Locale.US, "%02d:%02d:%02d",
            hour12(time.hour), time.minute, time.second
        )

    /** One-line readout with the meridiem: "07:52:31 PM". */
    fun label(time: LocalTime): String = clockText(time) + " " + meridiemLabel(isPm(time))

    /**
     * Strict parse of `hh:mm:ss`, also accepting `hh:mm` (seconds 0) and bare
     * digits. [pm] is the AM/PM toggle. Returns null for anything that is not
     * a real 12-hour time, so an invalid keyboard entry can never reach the
     * sky or crash it.
     */
    fun parse(text: String, pm: Boolean): LocalTime? {
        val digits = digitsOf(text)
        val hh: Int
        val mm: Int
        val ss: Int
        when (digits.length) {
            4 -> {
                hh = digits.substring(0, 2).toIntOrNull() ?: return null
                mm = digits.substring(2, 4).toIntOrNull() ?: return null
                ss = 0
            }
            6 -> {
                hh = digits.substring(0, 2).toIntOrNull() ?: return null
                mm = digits.substring(2, 4).toIntOrNull() ?: return null
                ss = digits.substring(4, 6).toIntOrNull() ?: return null
            }
            else -> return null
        }
        val h24 = hour24(hh, pm) ?: return null
        if (mm !in 0..59 || ss !in 0..59) return null
        return LocalTime.of(h24, mm, ss)
    }

    /** Combines the dd/MM/yyyy field, the hh:mm:ss field and the toggle. */
    fun dateTime(dateText: String, timeText: String, pm: Boolean): LocalDateTime? {
        val date = SlashDate.parse(dateText) ?: return null
        val time = parse(timeText, pm) ?: return null
        return LocalDateTime.of(date, time)
    }

    /** Header pill text: "28/12/2026 07:52:31 PM". */
    fun stampText(date: LocalDate, time: LocalTime): String =
        SlashDate.format(date) + " " + label(time)
}
