package com.universalrp.rpastrology.kp

import java.time.Duration
import java.time.Instant
import kotlin.math.floor

/**
 * Moon-based Vimshottari dasha, five levels deep.
 *
 * The running lord at birth comes from the Moon's nakshatra; the balance is
 * the unexpired fraction of that star × the lord's dasha years. One
 * "year" is [DEFAULT_YEAR_DAYS] = 365.256364 days (the value the reference
 * charts use) and is configurable.
 *
 * Period boundaries are exact instants; each sub-period is its parent
 * length × (sub-lord years / 120), the standard proportional rule.
 */
object Vimshottari {

    const val DEFAULT_YEAR_DAYS: Double = 365.256364

    /** Birth balance: (lord whose dasha runs at birth, days remaining). */
    fun balanceAtBirth(moonSiderealLon: Double, yearDays: Double = DEFAULT_YEAR_DAYS): Pair<Graha, Double> {
        val star = Nakshatra.starIndexOf(moonSiderealLon)
        val lord = Nakshatra.lordOfStar(star)
        val starStart = Nakshatra.starStartDeg(star)
        val elapsedDeg = moonSiderealLon - starStart
        val elapsedFrac = elapsedDeg / Nakshatra.STAR_LEN_DEG
        val totalDays = DASHA_YEARS.getValue(lord) * yearDays
        return lord to totalDays * (1.0 - elapsedFrac)
    }

    data class Period(
        val lord: Graha,
        val start: Instant,
        val end: Instant,
        /** Theoretical start of the parent period this belongs to (for the
         *  first, partial mahadasha at birth this precedes the birth). */
        val parentStart: Instant = start
    )

    private fun plusDays(from: Instant, days: Double): Instant =
        from.plus(Duration.ofMillis(Math.round(days * 86_400_000.0)))

    /**
     * The mahadashas from the one running at [birth] onward.
     * Each period carries its theoretical [Period.start] (the first one
     * starts before [birth] by the already-expired part).
     */
    fun mahadashas(
        birth: Instant,
        moonSiderealLon: Double,
        count: Int = 9,
        yearDays: Double = DEFAULT_YEAR_DAYS
    ): List<Period> {
        val (firstLord, balanceDays) = balanceAtBirth(moonSiderealLon, yearDays)
        val totalDays = DASHA_YEARS.getValue(firstLord) * yearDays
        val firstStart = plusDays(birth, -(totalDays - balanceDays))
        val out = ArrayList<Period>(count)
        var start = firstStart
        var idx = VIMSHOTTARI_ORDER.indexOf(firstLord)
        repeat(count) {
            val lord = VIMSHOTTARI_ORDER[idx % 9]
            val end = plusDays(start, DASHA_YEARS.getValue(lord) * yearDays)
            out.add(Period(lord, start, end))
            start = end
            idx++
        }
        return out
    }

    /** The 9 bhuktis (2nd level) of a mahadasha, in order. */
    fun bhuktisOf(parent: Period, yearDays: Double = DEFAULT_YEAR_DAYS): List<Period> {
        val parentDays = Duration.between(parent.start, parent.end).toNanos() / 86_400_000_000_000.0
        val firstIdx = VIMSHOTTARI_ORDER.indexOf(parent.lord)
        val out = ArrayList<Period>(9)
        var cursor = parent.start
        for (k in 0 until 9) {
            val lord = VIMSHOTTARI_ORDER[(firstIdx + k) % 9]
            val days = parentDays * DASHA_YEARS.getValue(lord) / 120.0
            val end = plusDays(cursor, days)
            out.add(Period(lord, cursor, end, parentStart = parent.start))
            cursor = end
        }
        return out
    }

    /** Children of any period (next dasha level), by the same rule. */
    fun subPeriodsOf(parent: Period, yearDays: Double = DEFAULT_YEAR_DAYS): List<Period> =
        bhuktisOf(parent, yearDays)

    /** The chain of running periods at [at]: mahadasha, bhukti, and deeper. */
    fun runningChain(
        birth: Instant,
        moonSiderealLon: Double,
        at: Instant,
        levels: Int = 3,
        yearDays: Double = DEFAULT_YEAR_DAYS
    ): List<Period> {
        val md = mahadashas(birth, moonSiderealLon, count = 12, yearDays = yearDays)
            .firstOrNull { !at.isBefore(it.start) && at.isBefore(it.end) }
            ?: return emptyList()
        val chain = mutableListOf(md)
        var current = md
        repeat(levels - 1) {
            val child = subPeriodsOf(current, yearDays)
                .firstOrNull { !at.isBefore(it.start) && at.isBefore(it.end) }
                ?: return chain
            chain.add(child)
            current = child
        }
        return chain
    }

    /** Splits a day count into (years, months, days) at 30.436875-day months
     *  (365.256364/12), matching how reference charts print balances. */
    fun splitDays(days: Double): Triple<Int, Int, Int> {
        var remaining = floor(days + 1e-9).toInt()
        val years = remaining / 365
        remaining -= years * 365
        // Reference printouts use calendar-ish months; 30/31-day split is
        // ambiguous, so use the mean month and whole remaining days.
        val months = (remaining / 30.436875).toInt().coerceAtMost(11)
        val d = (remaining - months * 30.436875).roundToInt()
        return Triple(years, months, d)
    }

    private fun Double.roundToInt(): Int = Math.round(this).toInt()
}
