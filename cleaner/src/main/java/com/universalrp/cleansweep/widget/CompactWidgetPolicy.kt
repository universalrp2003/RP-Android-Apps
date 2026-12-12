package com.universalrp.cleansweep.widget

import kotlin.math.roundToInt

object CompactWidgetPolicy {
    /**
     * 2.61 — the four widget views cycled by the small "View" / "காட்சி" button on any card:
     * BATTERY = battery details plus the plan,
     * DATA    = plan data / days / today,
     * PHONE   = security review summary,
     * WEATHER = dated forecast snapshot and manually refreshed regional reports.
     */
    enum class Profile { BATTERY, DATA, PHONE, WEATHER;
        fun next(): Profile = entries[(ordinal + 1) % entries.size]
    }

    data class WeatherCardText(
        val title: String,
        val hero: String,
        val state: String,
        val details: String,
        val brief: String,
    )

    private const val URGENT_FRESH_WINDOW_MS = 2L * 60L * 60L * 1000L // 2 hours

    fun defaultFor(component: String): Profile = when (component.substringAfterLast('.')) {
        "CleanSweepDataWidget" -> Profile.DATA
        "CleanSweepPhoneWidget" -> Profile.PHONE
        "CleanSweepWeatherWidget" -> Profile.WEATHER
        else -> Profile.BATTERY
    }

    fun targetScreenName(profile: Profile): String = when (profile) {
        Profile.WEATHER -> "WEATHER"
        Profile.DATA -> "MY_PLAN"
        Profile.PHONE -> "SECURITY"
        Profile.BATTERY -> "HEALTH"
    }

    fun parse(value: String?, default: Profile = Profile.BATTERY): Profile =
        Profile.entries.firstOrNull { it.name == value } ?: default

    fun meteredData(wifi: Boolean, userSetUnlimited5g: Boolean): Boolean = !wifi && !userSetUnlimited5g
    fun wholePercent(value: Int?): String = value?.takeIf { it in 0..100 }?.let { "$it%" } ?: "— %"

    /** Human rain rate like "2.4 mm/hr" / "2.4 மிமீ/மணி", or a trace note when below 0.1 mm/hr. */
    private fun precipLabel(mmPerHour: Double, tamil: Boolean): String {
        val v = mmPerHour.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        if (v < 0.1) return if (tamil) "மிக லேசாக" else "very light"
        val num = String.format(java.util.Locale.US, "%.1f", v)
        return if (tamil) "$num மிமீ/மணி" else "$num mm/hr"
    }

    /** Today's high/low temperature and gust range for the card; null when no daily data was fetched. */
    fun highLowLabel(tamil: Boolean, highC: Double?, lowC: Double?, highGustKmh: Double?, lowGustKmh: Double?): String? {
        fun label(en: String, ta: String) = if (tamil) ta else en
        val temp = if (highC != null && lowC != null && highC.isFinite() && lowC.isFinite())
            label("H ${highC.roundToInt()}° L ${lowC.roundToInt()}°", "அதிக ${highC.roundToInt()}° குறை ${lowC.roundToInt()}°")
        else null
        val wind = if (highGustKmh != null && lowGustKmh != null && highGustKmh.isFinite() && lowGustKmh.isFinite())
            label("Gusts ${lowGustKmh.roundToInt()}–${highGustKmh.roundToInt()} km/h", "காற்று ${lowGustKmh.roundToInt()}–${highGustKmh.roundToInt()} km/h")
        else null
        return listOfNotNull(temp, wind).takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    fun formatWeatherCard(
        tamil: Boolean,
        enabled: Boolean,
        placeName: String,
        severityName: String,
        minutesUntilRain: Int?,
        temperatureC: Double?,
        windGustKmh: Double,
        sourceName: String,
        lastCheckedAtMs: Long,
        clockLabel: String,
        peakPrecipMmPerHour: Double = 0.0,
        currentPrecipMmPerHour: Double = 0.0,
    ): WeatherCardText {
        fun label(en: String, ta: String) = if (tamil) ta else en
        val title = label("Rain & storm", "மழை & புயல்")
        val cleanPlace = placeName.trim()
        val placePrefix = if (cleanPlace.isNotEmpty()) "$cleanPlace · " else ""
        val tempLabel = temperatureC?.takeIf { it.isFinite() }?.let { "${it.roundToInt()}°C" }

        if (!enabled) {
            return WeatherCardText(
                title = title,
                hero = tempLabel ?: "—",
                state = placePrefix + label("Alerts turned off", "எச்சரிக்கை அணைந்துள்ளது"),
                details = label("Tap Open to enable rain & storm alerts", "மழை & புயல் எச்சரிக்கையை இயக்க திற-ஐத் தட்டவும்"),
                brief = label("Zero background checks while switched off", "அணைத்திருக்கும்போது பின்னணி இயக்கம் இல்லை"),
            )
        }

        if (lastCheckedAtMs <= 0L) {
            return WeatherCardText(
                title = title,
                hero = "—",
                state = placePrefix + label("Tap Refresh or Open", "புதுப்பி அல்லது திற-ஐத் தட்டவும்"),
                details = if (cleanPlace.isEmpty()) {
                    label("Set GPS or PIN code inside Open", "திற-இல் ஊர் / PIN குறியீட்டை அமைக்கவும்")
                } else {
                    label("Ready to check forecast", "முன்னறிவிப்பு சரிபார்க்கத் தயார்")
                },
                brief = label("Forecast not checked yet", "முன்னறிவிப்பு இன்னும் சரிபார்க்கப்படவில்லை"),
            )
        }

        val mins = minutesUntilRain?.coerceAtLeast(0)
        val hero: String
        val statusLabel: String
        val brief: String
        when (severityName) {
            "CYCLONE_SEVERE" -> {
                // This bucket also includes gusts and extreme rain without a named cyclone.
                // Only the separate, dated disaster report can identify a cyclone.
                hero = label("Severe!", "கடுமை!")
                statusLabel = label("Severe weather forecast", "கடும் வானிலை முன்னறிவிப்பு")
                brief = label("Severe weather · open details", "கடும் வானிலை · விவரங்களைத் திறக்கவும்")
            }
            "VERY_HEAVY_RAIN" -> {
                hero = label("Heavy!", "கனமழை!")
                statusLabel = label("Very heavy rain ahead!", "மிகக் கனமழை எச்சரிக்கை!")
                brief = label("Heavy-rain forecast · take precautions", "கனமழை முன்னறிவிப்பு · முன்னெச்சரிக்கையுடன் இருங்கள்")
            }
            "RAIN_SOON" -> {
                if (mins != null && mins <= 2) {
                    hero = label("Rain", "மழை")
                    statusLabel = label("Forecast: rain may start now", "இப்போது மழை தொடங்க வாய்ப்பு")
                    brief = label(
                        "Forecast now · ${precipLabel(currentPrecipMmPerHour, false)}",
                        "இப்போது முன்னறிவிப்பு · ${precipLabel(currentPrecipMmPerHour, true)}",
                    )
                } else {
                    val shown = mins ?: 30
                    hero = "~${shown}m"
                    statusLabel = label("Rain in ~${shown} min", "~${shown} நிமிடத்தில் மழை")
                    brief = label(
                        "Up to ${precipLabel(peakPrecipMmPerHour, false)} in ~${shown} min",
                        "~${shown} நிமிடத்தில் ${precipLabel(peakPrecipMmPerHour, true)} வரை",
                    )
                }
            }
            else -> {
                hero = tempLabel ?: label("Clear", "அமைதி")
                statusLabel = label("No immediate rain alert", "உடனடி மழை எச்சரிக்கை இல்லை")
                brief = label("Forecast snapshot · not live monitoring", "முன்னறிவிப்பு நிலை · நேரலை கண்காணிப்பு அல்ல")
            }
        }

        val windRounded = windGustKmh.takeIf { it.isFinite() && it >= 0.5 }?.roundToInt()
        val forecastKind = if (sourceName == "TOMORROW_IO_1M") label("Forecast", "முன்னறிவிப்பு") else label("Model outlook", "மாதிரி முன்னறிவிப்பு")
        val parts = buildList {
            if (severityName != "CLEAR_OR_NORMAL" && tempLabel != null) add(tempLabel)
            if (windRounded != null) add(label("Wind ${windRounded} km/h", "காற்று ${windRounded} km/h"))
            add(forecastKind)
            if (clockLabel.isNotBlank()) add(clockLabel)
        }
        return WeatherCardText(
            title = title,
            hero = hero,
            state = placePrefix + statusLabel,
            details = parts.joinToString(" · "),
            brief = brief,
        )
    }

    fun urgentBriefOverride(
        tamil: Boolean,
        enabled: Boolean,
        placeName: String,
        severityName: String,
        minutesUntilRain: Int?,
        lastCheckedAtMs: Long,
        nowMs: Long,
        clockLabel: String,
    ): String? {
        if (!enabled || severityName == "CLEAR_OR_NORMAL" || severityName.isBlank()) return null
        if (lastCheckedAtMs <= 0L || nowMs - lastCheckedAtMs !in 0..URGENT_FRESH_WINDOW_MS) return null
        fun label(en: String, ta: String) = if (tamil) ta else en
        val cleanPlace = placeName.trim()
        val prefix = if (cleanPlace.isNotEmpty()) "$cleanPlace: " else ""
        val alertText = when (severityName) {
            "CYCLONE_SEVERE" -> label("Severe weather alert!", "கடும் வானிலை எச்சரிக்கை!")
            "VERY_HEAVY_RAIN" -> label("Very heavy rain!", "மிகக் கனமழை!")
            "RAIN_SOON" -> {
                val mins = minutesUntilRain?.coerceAtLeast(0)
                if (mins != null && mins <= 2) label("Forecast: rain may start now", "மழை தொடங்குகிறது")
                else label("Rain in ~${mins ?: 30} min", "~${mins ?: 30} நிமிடத்தில் மழை")
            }
            else -> return null
        }
        val suffix = if (clockLabel.isNotBlank()) " · $clockLabel" else ""
        return "⛈ $prefix$alertText$suffix"
    }
}
