package com.universalrp.smartfiles.core

/** When the app's own "day and night" colours turn dark: from seven in the evening to six in the morning. */
object DayNight {
    const val NIGHT_STARTS_HOUR = 19
    const val NIGHT_ENDS_HOUR = 6

    /** [hourOfDay] is 0 to 23 on the phone's own clock. */
    fun isNight(hourOfDay: Int): Boolean = hourOfDay >= NIGHT_STARTS_HOUR || hourOfDay < NIGHT_ENDS_HOUR
}
