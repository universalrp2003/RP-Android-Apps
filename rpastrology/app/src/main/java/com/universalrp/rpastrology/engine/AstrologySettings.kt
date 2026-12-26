package com.universalrp.rpastrology.engine

import android.content.Context
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.Vimshottari

/** House (bhava) system used for the 12 cusps. Placidus is the KP default. */
enum class HouseSystem { PLACIDUS, WHOLE_SIGN, EQUAL }

/** Preferred significator presentation (opens the matching result tab). */
enum class SignificatorView { KP_AD, BASKARAN, DEVARAJ, WEBJYOTISHI_AE }

/**
 * User-selectable calculation settings (owner 0.7.0 suite). Every default
 * reproduces the historical app behaviour exactly (KP New ayanamsa,
 * Placidus houses, Mean Node, sidereal Vimshottari year), so charts,
 * tables, predictions and PDFs are unchanged until the user opts in.
 * Persisted offline in the same SharedPreferences file as [AppPrefs];
 * also serialised into the JSON backup (see ProfileJson).
 */
data class AstrologySettings(
    val ayanamsa: AyanamsaMode = AyanamsaMode.KP_NEW,
    val houseSystem: HouseSystem = HouseSystem.PLACIDUS,
    val trueNode: Boolean = false,
    val yearDays: Double = Vimshottari.DEFAULT_YEAR_DAYS,
    val significatorView: SignificatorView = SignificatorView.KP_AD,
    val defaultPlaceNameEn: String = "Tiruchirappalli",
    val defaultPlaceNameTa: String = "திருச்சிராப்பள்ளி",
    val defaultLat: Double = 10.7905,
    val defaultLon: Double = 78.7047,
    val defaultZoneId: String = "Asia/Kolkata"
) {
    fun defaultPlace(): Place = Place(
        nameEn = defaultPlaceNameEn,
        nameTa = defaultPlaceNameTa,
        lat = defaultLat,
        lon = defaultLon,
        zoneId = defaultZoneId
    )

    fun withPlace(place: Place): AstrologySettings = copy(
        defaultPlaceNameEn = place.nameEn,
        defaultPlaceNameTa = place.nameTa,
        defaultLat = place.lat,
        defaultLon = place.lon,
        defaultZoneId = place.zoneId
    )

    /** Flat string map used for persistence and for the JSON backup. */
    fun toMap(): Map<String, String> = mapOf(
        "ayanamsa" to ayanamsa.name,
        "houseSystem" to houseSystem.name,
        "trueNode" to trueNode.toString(),
        "yearDays" to yearDays.toString(),
        "significatorView" to significatorView.name,
        "placeEn" to defaultPlaceNameEn,
        "placeTa" to defaultPlaceNameTa,
        "lat" to defaultLat.toString(),
        "lon" to defaultLon.toString(),
        "zone" to defaultZoneId
    )

    companion object {
        val DEFAULT = AstrologySettings()

        /** The three Vimshottari year-length choices offered in Settings. */
        val YEAR_DAY_CHOICES: List<Double> = listOf(365.256364, 365.25, 360.0)

        fun fromMap(map: Map<String, String>): AstrologySettings {
            val base = DEFAULT
            fun <E : Enum<E>> enumOf(values: Array<E>, key: String, fallback: E): E =
                values.firstOrNull { it.name == map[key] } ?: fallback
            return AstrologySettings(
                ayanamsa = enumOf(AyanamsaMode.values(), "ayanamsa", base.ayanamsa),
                houseSystem = enumOf(HouseSystem.values(), "houseSystem", base.houseSystem),
                trueNode = map["trueNode"]?.toBooleanStrictOrNull() ?: base.trueNode,
                yearDays = map["yearDays"]?.toDoubleOrNull()
                    ?.takeIf { it in YEAR_DAY_CHOICES } ?: base.yearDays,
                significatorView = enumOf(SignificatorView.values(), "significatorView", base.significatorView),
                defaultPlaceNameEn = map["placeEn"]?.takeIf { it.isNotBlank() } ?: base.defaultPlaceNameEn,
                defaultPlaceNameTa = map["placeTa"]?.takeIf { it.isNotBlank() } ?: base.defaultPlaceNameTa,
                defaultLat = map["lat"]?.toDoubleOrNull() ?: base.defaultLat,
                defaultLon = map["lon"]?.toDoubleOrNull() ?: base.defaultLon,
                defaultZoneId = map["zone"]?.takeIf { it.isNotBlank() } ?: base.defaultZoneId
            )
        }

        private fun prefs(context: Context) =
            context.getSharedPreferences("rp_prefs", Context.MODE_PRIVATE)

        fun load(context: Context): AstrologySettings = runCatching {
            val p = prefs(context)
            val map = mutableMapOf<String, String>()
            for ((k, v) in p.all) {
                if (k.startsWith("set_") && v is String) map[k.removePrefix("set_")] = v
            }
            if (map.isEmpty()) DEFAULT else fromMap(map)
        }.getOrDefault(DEFAULT)

        fun save(context: Context, settings: AstrologySettings) {
            val edit = prefs(context).edit()
            // Clear previous set_* keys first so removed values cannot linger.
            for (k in prefs(context).all.keys.filter { it.startsWith("set_") }) edit.remove(k)
            for ((k, v) in settings.toMap()) edit.putString("set_$k", v)
            edit.apply()
        }
    }
}
