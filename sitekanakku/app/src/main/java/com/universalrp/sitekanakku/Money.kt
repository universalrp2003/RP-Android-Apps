package com.universalrp.sitekanakku

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

object Money {
    fun format(value: Double): String {
        val negative = value < 0
        val formatter = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))
        formatter.isGroupingUsed = true
        return (if (negative) "-" else "") + "₹" + formatter.format(abs(value))
    }

    fun formatCount(value: Double): String =
        DecimalFormat("0.##", DecimalFormatSymbols(Locale.US)).format(value)

    fun roundRupees(value: Double): Int = BigDecimal.valueOf(value)
        .setScale(0, RoundingMode.HALF_UP)
        .toInt()
}
