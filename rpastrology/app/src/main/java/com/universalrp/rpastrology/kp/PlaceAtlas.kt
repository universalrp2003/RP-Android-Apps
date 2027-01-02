package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.RpContext

import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Built-in offline place atlas (Phase 3): curated Indian (heavy Tamil Nadu
 * coverage, matching the owner's region) and major world places with
 * coordinates and IANA timezones. Selecting a place fills Latitude /
 * Longitude / Timezone automatically; the atlas also answers
 * nearest-place and timezone-inference queries for pasted or shared
 * coordinates (e.g. copied out of Google Maps).
 *
 * Pallapatti and Dindigul keep their exact legacy coordinates
 * (10.716667/77.883333 and 10.366667/77.966667) so the verified reference
 * charts are unchanged.
 */
data class Place(
    val nameEn: String,
    val nameTa: String,
    val lat: Double,
    val lon: Double,
    val zoneId: String
) {
    fun name(tamil: Boolean): String = if (tamil) nameTa else nameEn
}

object PlaceAtlas {

    /** Runs of whitespace inside a place name, folded to one space in [rowKey]. */
    private val WHITESPACE = Regex("\\s+")

    private fun p(en: String, ta: String, lat: Double, lon: Double, zone: String = "Asia/Kolkata") =
        Place(en, ta, lat, lon, zone)

    val PLACES: List<Place> = listOf(
        // Tamil Nadu (Asia/Kolkata)
        p("Pallapatti", "பள்ளப்பட்டி", 10.716667, 77.883333),
        p("Dindigul", "திண்டுக்கல்", 10.366667, 77.966667),
        p("Tiruchirappalli", "திருச்சிராப்பள்ளி", 10.7905, 78.7047),
        p("Chennai", "சென்னை", 13.0827, 80.2707),
        p("Madurai", "மதுரை", 9.9252, 78.1198),
        p("Coimbatore", "கோயம்புத்தூர்", 11.0168, 76.9558),
        p("Salem", "சேலம்", 11.6643, 78.1460),
        p("Tirunelveli", "திருநெல்வேலி", 8.7139, 77.7567),
        p("Thanjavur", "தஞ்சாவூர்", 10.7870, 79.1378),
        p("Vellore", "வேலூர்", 12.9165, 79.1325),
        p("Karur", "கரூர்", 10.9605, 78.0768),
        p("Erode", "ஈரோடு", 11.3410, 77.7172),
        p("Tiruppur", "திருப்பூர்", 10.1075, 77.3417),
        p("Nagercoil", "நாகர்கோவில்", 8.1833, 77.4333),
        p("Kanyakumari", "கன்னியாகுமரி", 8.0883, 77.5385),
        p("Ramanathapuram", "இராமநாதபுரம்", 9.3639, 78.8395),
        p("Sivakasi", "சிவகாசி", 9.4566, 77.8156),
        p("Virudhunagar", "விருதுநகர்", 9.5885, 77.9627),
        p("Theni", "தேனி", 10.0104, 77.4768),
        p("Bodinayakanur", "போடிநாயக்கனூர்", 10.0129, 77.3510),
        p("Vedasandur", "வேடசந்தூர்", 10.5458, 77.9253),
        p("Palani", "பழனி", 10.4517, 77.5207),
        p("Oddanchatram", "ஒட்டன்சத்திரம்", 10.4869, 77.7611),
        p("Nilakottai", "நிலக்கோட்டை", 10.2819, 78.0772),
        p("Natham", "நத்தம்", 10.2719, 78.2194),
        p("Melur", "மேலூர்", 10.0456, 78.3353),
        p("Usilampatti", "உசிலம்பட்டி", 9.9670, 77.7942),
        p("Periyakulam", "பெரியகுளம்", 10.1240, 77.5429),
        p("Cumbum", "கம்பம்", 10.0100, 77.2800),
        p("Kodaikanal", "கொடைக்கானல்", 10.2315, 77.4900),
        p("Pollachi", "பொள்ளாச்சி", 10.6583, 76.9983),
        p("Udumalpet", "உடுமலைப்பேட்டை", 10.5867, 77.0564),
        p("Valparai", "வால்பாறை", 10.3239, 76.9514),
        p("Ooty", "ஊட்டி", 11.4102, 76.6950),
        p("Coonoor", "குன்னூர்", 11.3530, 76.7950),
        p("Kotagiri", "கோத்தகிரி", 11.4167, 76.8639),
        p("Krishnagiri", "கிருஷ்ணகிரி", 12.5186, 78.2137),
        p("Hosur", "ஓசூர்", 12.7409, 77.8253),
        p("Dharmapuri", "தர்மபுரி", 12.1278, 78.1579),
        p("Viluppuram", "விழுப்புரம்", 11.9399, 79.4983),
        p("Cuddalore", "கடலூர்", 11.7450, 79.7714),
        p("Chidambaram", "சிதம்பரம்", 11.3995, 79.6955),
        p("Nagapattinam", "நாகப்பட்டினம்", 10.7672, 79.8392),
        p("Mayiladuthurai", "மயிலாடுதுறை", 11.1017, 79.6662),
        p("Kumbakonam", "கும்பகோணம்", 10.9592, 79.3833),
        p("Karaikal", "காரைக்கால்", 10.9333, 79.8333),
        p("Puducherry", "புதுச்சேரி", 11.9139, 79.8145),
        p("Ariyalur", "அரியலூர்", 11.1396, 79.0790),
        p("Perambalur", "பெரம்பலூர்", 11.2333, 78.8833),
        p("Tiruchengode", "திருச்செங்கோடு", 11.3844, 77.8936),
        p("Namakkal", "நாமக்கல்", 11.2188, 78.1630),
        p("Rasipuram", "இராசிபுரம்", 11.4667, 78.1667),
        p("Mettur", "மேட்டூர்", 11.8017, 77.8000),
        p("Harur", "அரூர்", 12.0500, 78.4667),
        p("Pudukkottai", "புதுக்கோட்டை", 10.3833, 78.8000),
        p("Thiruvarur", "திருவாரூர்", 10.7725, 79.6333),
        p("Mannargudi", "மன்னார்குடி", 10.6667, 79.4500),
        p("Pattukkottai", "பட்டுக்கோட்டை", 10.4333, 79.3167),
        p("Aranthangi", "அறந்தாங்கி", 10.1480, 78.9813),
        p("Sivagangai", "சிவகங்கை", 9.8433, 78.4833),
        p("Karaikudi", "காரைக்குடி", 10.0667, 78.7833),
        p("Devakottai", "தேவகோட்டை", 9.9517, 78.8667),
        p("Paramakudi", "பரமக்குடி", 9.5500, 78.6500),
        p("Rameswaram", "இராமேஸ்வரம்", 9.2875, 79.3167),
        p("Thoothukudi", "தூத்துக்குடி", 8.7500, 78.2000),
        p("Kovilpatti", "கோவில்பட்டி", 9.1667, 77.8667),
        p("Aruppukottai", "அருப்புக்கோட்டை", 9.5167, 78.1000),
        p("Sattur", "சாத்தூர்", 9.3667, 77.9167),
        p("Rajapalayam", "இராஜபாளையம்", 9.4500, 77.5500),
        p("Srivilliputhur", "ஸ்ரீவில்லிபுத்தூர்", 9.0167, 77.6333),
        p("Tenkasi", "தென்காசி", 8.9583, 77.3167),
        p("Ambasamudram", "அம்பாசமுத்திரம்", 8.7167, 77.4667),
        p("Nanguneri", "நாங்குநேரி", 8.5000, 77.5667),
        p("Srivaikuntam", "ஸ்ரீவைகுண்டம்", 8.6167, 78.0167),
        p("Tiruchendur", "திருச்செந்தூர்", 8.4833, 78.1333),
        p("Lalgudi", "லால்குடி", 10.9000, 78.7833),
        p("Srirangam", "ஸ்ரீரங்கம்", 10.8625, 78.6863),
        p("Thuraiyur", "துறையூர்", 11.1419, 78.6028),
        p("Musiri", "முசிறி", 10.9333, 78.4333),
        p("Kulithalai", "குளித்தலை", 10.5667, 78.2667),
        p("Manapparai", "மணப்பாறை", 10.6167, 78.4333),
        p("Viralimalai", "விராலிமலை", 10.5833, 78.5500),
        p("Uthamapalayam", "உத்தமபாளையம்", 9.9333, 77.3667),
        p("Chinnamanur", "சின்னமனூர்", 10.0667, 77.3667),
        p("Aundipatti", "ஆண்டிப்பட்டி", 10.1167, 77.7333),
        p("Vadipatti", "வாடிப்பட்டி", 10.0167, 77.7833),
        p("Batlagundu", "பட்டலகுண்டு", 10.1400, 77.7167),
        p("Kottakudi", "கொட்டக்குடி", 10.0800, 77.7000),

        // Rest of India (Asia/Kolkata)
        p("Bengaluru", "பெங்களூரு", 12.9716, 77.5946),
        p("Mumbai", "மும்பை", 19.0760, 72.8777),
        p("Delhi", "தில்லி", 28.6139, 77.2090),
        p("Kolkata", "கொல்கத்தா", 22.5726, 88.3639),
        p("Hyderabad", "ஐதராபாத்", 17.3850, 78.4867),
        p("Kochi", "கொச்சி", 9.9312, 76.2673),
        p("Thiruvananthapuram", "திருவனந்தபுரம்", 8.5241, 76.9366),
        p("Kozhikode", "கோழிக்கோடு", 11.2588, 75.7804),
        p("Thrissur", "திருச்சூர்", 10.5276, 76.2144),
        p("Palakkad", "பாலக்காடு", 10.7867, 76.6548),
        p("Kannur", "கண்ணூர்", 11.8745, 75.3704),
        p("Kollam", "கொல்லம்", 8.8932, 76.6141),
        p("Alappuzha", "ஆலப்புழா", 9.4981, 76.3388),
        p("Kottayam", "கோட்டயம்", 9.5916, 76.5222),
        p("Mysuru", "மைசூரு", 12.2958, 76.6394),
        p("Mangaluru", "மங்களூரு", 12.9141, 74.8560),
        p("Vijayawada", "விஜயவாடா", 16.5062, 80.6480),
        p("Visakhapatnam", "விசாகப்பட்டினம்", 17.6868, 83.2185),
        p("Tirupati", "திருப்பதி", 13.6288, 79.4192),
        p("Guntur", "குண்டூர்", 16.3067, 80.4360),
        p("Warangal", "வாரங்கல்", 17.9689, 79.5941),
        p("Nizamabad", "நிஜாமாபாத்", 18.6725, 78.0941),
        p("Pune", "புனே", 18.5204, 73.8567),
        p("Nagpur", "நாக்பூர்", 21.1458, 79.0882),
        p("Ahmedabad", "அகமதாபாத்", 23.0225, 72.5714),
        p("Surat", "சூரத்", 21.1702, 72.8311),
        p("Vadodara", "வடோதரா", 22.3072, 73.1812),
        p("Jaipur", "ஜெய்ப்பூர்", 26.9124, 75.7873),
        p("Lucknow", "லக்னோ", 26.8467, 80.9462),
        p("Kanpur", "கான்பூர்", 26.4499, 80.3319),
        p("Varanasi", "வாரணாசி", 25.3176, 82.9739),
        p("Patna", "பட்னா", 25.5941, 85.1376),
        p("Ranchi", "ராஞ்சி", 23.3441, 85.3096),
        p("Bhubaneswar", "புவனேஸ்வர்", 20.2961, 85.8245),
        p("Guwahati", "குவஹாத்தி", 26.1445, 91.7362),
        p("Agartala", "அகர்தலா", 23.8315, 91.2868),
        p("Imphal", "இம்பால்", 24.8170, 93.9368),
        p("Shillong", "ஷில்லாங்", 25.5788, 91.8933),
        p("Aizawl", "ஐஸ்வால்", 23.7271, 92.7176),
        p("Kohima", "கோஹிமா", 25.6751, 94.1086),
        p("Itanagar", "இட்டாநகர்", 27.0844, 93.6053),
        p("Gangtok", "காங்டாக்", 27.3314, 88.6137),
        p("Dehradun", "டேராடூன்", 30.3165, 78.0322),
        p("Shimla", "சிம்லா", 31.1048, 77.1734),
        p("Chandigarh", "சண்டிகர்", 30.7333, 76.7794),
        p("Amritsar", "அமிர்தசரஸ்", 31.6340, 74.8723),
        p("Ludhiana", "லூதியானா", 30.9010, 75.8573),
        p("Jammu", "ஜம்மு", 34.0778, 74.8088),
        p("Srinagar", "ஸ்ரீநகர்", 34.0837, 74.7973),
        p("Leh", "லே", 34.1526, 77.5770),
        p("Bhopal", "போபால்", 23.2599, 77.4126),
        p("Indore", "இந்தூர்", 22.7196, 75.8577),
        p("Raipur", "ராய்ப்பூர்", 21.2514, 81.6296),
        p("Jabalpur", "ஜபல்பூர்", 23.1815, 79.9864),
        p("Udaipur", "உதய்ப்பூர்", 24.5854, 73.7125),
        p("Jodhpur", "ஜோத்பூர்", 26.2389, 73.0243),
        p("Kota", "கோட்டா", 25.2138, 75.8648),
        p("Bikaner", "பிகானேர்", 28.0229, 73.3119),
        p("Agra", "ஆக்ரா", 27.1767, 78.0081),
        p("Prayagraj", "பிரயாகராஜ்", 25.4358, 81.8463),
        p("Gorakhpur", "கோரக்பூர்", 26.7606, 83.3732),
        p("Bareilly", "பரேலி", 28.3640, 79.4227),
        p("Meerut", "மீரட்", 28.9845, 77.7069),
        p("Haridwar", "ஹரித்துவார்", 29.9457, 78.1642),
        p("Rishikesh", "ரிஷிகேஷ்", 30.0869, 78.2676),
        p("Panaji", "பணாஜி", 15.4909, 73.8278),
        p("Port Blair", "போர்ட் பிளேர்", 11.6234, 92.7265),

        // Sri Lanka (Asia/Colombo)
        p("Colombo", "கொழும்பு", 6.9271, 79.8612, "Asia/Colombo"),
        p("Kandy", "கண்டி", 7.2906, 80.6337, "Asia/Colombo"),
        p("Galle", "காலி", 6.0535, 80.2210, "Asia/Colombo"),
        p("Jaffna", "யாழ்ப்பாணம்", 9.6615, 80.0255, "Asia/Colombo"),
        p("Trincomalee", "திருகோணமலை", 8.5874, 81.2152, "Asia/Colombo"),
        p("Batticaloa", "மட்டக்களப்பு", 7.7102, 81.6927, "Asia/Colombo"),
        p("Kurunegala", "குருநாகல்", 7.4863, 80.3647, "Asia/Colombo"),
        p("Anuradhapura", "அனுராதபுரம்", 8.3114, 80.4037, "Asia/Colombo"),

        // World majors
        p("Singapore", "சிங்கப்பூர்", 1.3521, 103.8198, "Asia/Singapore"),
        p("Kuala Lumpur", "கோலாலம்பூர்", 3.1390, 101.6869, "Asia/Kuala_Lumpur"),
        p("Bangkok", "பாங்காக்", 13.7563, 100.5018, "Asia/Bangkok"),
        p("Dubai", "துபாய்", 25.2048, 55.2708, "Asia/Dubai"),
        p("Abu Dhabi", "அபுதாபி", 24.4539, 54.3773, "Asia/Dubai"),
        p("Doha", "தோஹா", 25.2854, 51.5310, "Asia/Qatar"),
        p("Riyadh", "ரியாத்", 24.7136, 46.6753, "Asia/Riyadh"),
        p("Muscat", "மஸ்கட்", 23.5880, 58.3829, "Asia/Muscat"),
        p("Karachi", "கராச்சி", 24.8607, 67.0011, "Asia/Karachi"),
        p("Lahore", "லாகூர்", 31.5204, 74.3587, "Asia/Karachi"),
        p("Dhaka", "டாக்கா", 23.8103, 90.4125, "Asia/Dhaka"),
        p("Kathmandu", "காத்மாண்டு", 27.7172, 85.3240, "Asia/Kathmandu"),
        p("Kabul", "காபூல்", 34.5289, 69.1722, "Asia/Kabul"),
        p("Tehran", "டெஹ்ரான்", 35.6892, 51.3890, "Asia/Tehran"),
        p("Baghdad", "பாக்தாத்", 33.3152, 44.3661, "Asia/Baghdad"),
        p("Jerusalem", "ஜெருசலேம்", 31.7683, 35.2137, "Asia/Jerusalem"),
        p("Istanbul", "இஸ்தான்புல்", 41.0082, 28.9784, "Europe/Istanbul"),
        p("London", "லண்டன்", 51.5074, -0.1278, "Europe/London"),
        p("Paris", "பாரிஸ்", 48.8566, 2.3522, "Europe/Paris"),
        p("Berlin", "பெர்லின்", 52.5200, 13.4050, "Europe/Berlin"),
        p("Madrid", "மாட்ரிட்", 40.4168, -3.7038, "Europe/Madrid"),
        p("Rome", "ரோம்", 41.9028, 12.4964, "Europe/Rome"),
        p("Tokyo", "டோக்கியோ", 35.6762, 139.6503, "Asia/Tokyo"),
        p("Osaka", "ஒசாகா", 34.6937, 135.5023, "Asia/Tokyo"),
        p("Seoul", "சியோல்", 37.5665, 126.9780, "Asia/Seoul"),
        p("Beijing", "பீஜிங்", 39.9042, 116.4074, "Asia/Shanghai"),
        p("Shanghai", "ஷாங்காய்", 31.2304, 121.4737, "Asia/Shanghai"),
        p("Hong Kong", "ஹாங்காங்", 22.3193, 114.1694, "Asia/Hong_Kong"),
        p("Taipei", "தைபே", 25.0330, 121.5654, "Asia/Taipei"),
        p("Jakarta", "ஜகார்த்தா", -6.2088, 106.8456, "Asia/Jakarta"),
        p("Manila", "மணிலா", 14.5995, 120.9842, "Asia/Manila"),
        p("Ho Chi Minh City", "ஹோ சி மின் நகரம்", 10.8231, 106.6297, "Asia/Ho_Chi_Minh"),
        p("Sydney", "சிட்னி", -33.8688, 151.2093, "Australia/Sydney"),
        p("Melbourne", "மெல்போர்ன்", -37.8136, 144.9631, "Australia/Melbourne"),
        p("Auckland", "ஆக்லாந்து", -36.8485, 174.7633, "Pacific/Auckland"),
        p("New York", "நியூயார்க்", 40.7128, -74.0060, "America/New_York"),
        p("Los Angeles", "லாஸ் ஏஞ்சலஸ்", 34.0522, -118.2437, "America/Los_Angeles"),
        p("Chicago", "சிகாகோ", 41.8781, -87.6298, "America/Chicago"),
        p("Houston", "ஹூஸ்டன்", 29.7604, -95.3698, "America/Chicago"),
        p("Toronto", "டொரண்டோ", 43.6532, -79.3832, "America/Toronto"),
        p("Vancouver", "வான்கூவர்", 49.2827, -123.1207, "America/Vancouver"),
        p("Mexico City", "மெக்சிகோ நகரம்", 19.4326, -99.1332, "America/Mexico_City"),
        p("Sao Paulo", "சாவோ பாலோ", -23.5505, -46.6333, "America/Sao_Paulo"),
        p("Buenos Aires", "புவெனோஸ் ஐரிஸ்", -34.6037, -58.3816, "America/Argentina/Buenos_Aires"),
        p("Cairo", "கெய்ரோ", 30.0444, 31.2357, "Africa/Cairo"),
        p("Lagos", "லாகோஸ்", 6.5244, 3.3792, "Africa/Lagos"),
        p("Nairobi", "நைரோபி", -1.2921, 36.8219, "Africa/Nairobi"),
        p("Johannesburg", "ஜோகன்னஸ்பர்க்", -26.2041, 28.0473, "Africa/Johannesburg"),
        p("Cape Town", "கேப் டவுன்", -33.9249, 18.4241, "Africa/Johannesburg"),
        p("Moscow", "மாஸ்கோ", 55.7558, 37.6173, "Europe/Moscow"),
        p("Kyiv", "கீவ்", 50.4501, 30.5234, "Europe/Kiev"),
        p("Warsaw", "வார்சா", 52.2297, 21.0122, "Europe/Warsaw"),
        p("Amsterdam", "ஆம்ஸ்டர்டாம்", 52.3676, 4.9041, "Europe/Amsterdam"),
        p("Stockholm", "ஸ்டாக்ஹோம்", 59.3293, 18.0686, "Europe/Stockholm"),
        p("Oslo", "ஒஸ்லோ", 59.9139, 10.7522, "Europe/Oslo"),
        p("Helsinki", "ஹெல்சிங்கி", 60.1699, 24.9384, "Europe/Helsinki"),
        p("Athens", "ஏதென்ஸ்", 37.9838, 23.7275, "Europe/Athens"),
        p("Lisbon", "லிஸ்பன்", 38.7223, -9.1393, "Europe/Lisbon"),
        p("Dublin", "டப்ளின்", 53.3498, -6.2603, "Europe/Dublin")
    )

    /** Places whose English or Tamil name contains [query] (case-insensitive). */
    @Volatile
    private var extendedPlaces: List<Place> = emptyList()

    @Volatile
    var extendedLoaded: Boolean = false
        private set

    /**
     * Loads the bundled extended place list (assets/places_extended.tsv,
     * GeoNames data, CC BY 4.0: Indian populated places with population
     * >= 2000 plus all admin seats, and world cities >= 50000; ~18k rows).
     * Call once from a background thread; search/nearest merge results
     * after the curated Tamil-named list. No-op when already loaded or
     * when the asset is missing (offline curated list still works).
     */
    fun loadExtended(context: RpContext) {
        if (extendedLoaded) return
        synchronized(this) {
            if (extendedLoaded) return
            val loaded = mutableListOf<Place>()
            runCatching {
                context.assets.open("places_extended.tsv").bufferedReader().useLines { lines ->
                    for (line in lines) {
                        val parts = line.split('\t')
                        if (parts.size < 4) continue
                        val lat = parts[1].toDoubleOrNull() ?: continue
                        val lon = parts[2].toDoubleOrNull() ?: continue
                        val zone = if (parts[3] == "IN") "Asia/Kolkata" else inferZoneId(lat, lon).id
                        loaded += Place(parts[0], parts[0], lat, lon, zone)
                    }
                }
            }
            extendedPlaces = loaded
            extendedLoaded = true
        }
    }

    /**
     * Identity of one place-picker row (owner 0.8.18): the normalised name plus
     * the coordinates rounded to three decimals (~110 m). The picker used to
     * concatenate the current place, profile places and frequent cities
     * blindly, so a city that was both current and frequent — or saved in two
     * profiles — was listed two or three times. Rows sharing a key are the
     * same place for selection purposes and are shown once.
     */
    fun rowKey(place: Place): String = rowKey(place.nameEn, place.lat, place.lon)

    fun rowKey(name: String, lat: Double, lon: Double): String =
        name.trim().lowercase(Locale.ROOT).replace(WHITESPACE, " ") + "|" + pointKey(lat, lon)

    /**
     * Coordinates rounded to three decimals (~110 m) — the same physical point
     * whatever the name is spelled as. A profile saved with the Tamil label
     * "பள்ளப்பட்டி" and the frequent entry "Pallapatti" sit on identical
     * coordinates, which is exactly how the picker used to show them twice.
     */
    fun pointKey(lat: Double, lon: Double): String =
        String.format(Locale.US, "%.3f", lat) + "," + String.format(Locale.US, "%.3f", lon)

    /**
     * Keeps the first row for every distinct [rowKey], preserving order. Pass
     * a shared [seen] set to de-duplicate ACROSS sections (current place, then
     * saved places, then frequent places) instead of only inside one list.
     *
     * A row is also dropped when its rounded coordinates were already emitted
     * under a different spelling of the name: the curated atlas has no two
     * places on the same 3-decimal point, so this only ever folds one town
     * back onto itself. Both keys are stored in [seen] under distinct
     * prefixes, so the same set serves every section.
     */
    fun dedupeRows(places: List<Place>, seen: MutableSet<String> = mutableSetOf()): List<Place> {
        val out = ArrayList<Place>(places.size)
        for (place in places) {
            val row = "row|" + rowKey(place)
            val point = "pt|" + pointKey(place.lat, place.lon)
            if (row in seen || point in seen) continue
            seen += row
            seen += point
            out += place
        }
        return out
    }

    /**
     * Substring search over both names (owner 0.8.18). Matching is
     * case-insensitive on the English name and plain substring on the Tamil
     * one, on the curated list first and then the GeoNames asset; prefix hits
     * rank above mid-word hits, and a place that exists in both lists is shown
     * once (curated row wins, extended rows are unique by name as well, since
     * GeoNames lists the same town several times with slightly different
     * coordinates).
     */
    fun search(query: String, limit: Int = 8): List<Place> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return emptyList()

        fun matches(place: Place): Boolean =
            place.nameEn.lowercase(Locale.ROOT).contains(q) ||
                place.nameTa.lowercase(Locale.ROOT).contains(q)

        fun startsWith(place: Place): Boolean =
            place.nameEn.lowercase(Locale.ROOT).startsWith(q) ||
                place.nameTa.lowercase(Locale.ROOT).startsWith(q)

        fun tier(places: List<Place>): List<Place> {
            val hits = places.filter(::matches)
            val starts = hits.filter(::startsWith)
            return starts + hits.filterNot(::startsWith)
        }

        val curated = tier(PLACES)
        val seenNames = curated.map { nameKey(it) }.toMutableSet()
        // Skip extended rows whose town is already in the curated list, and
        // keep only the first extended row per name (GeoNames duplicates).
        val extended = tier(extendedPlaces)
            .filter { nameKey(it) !in seenNames && seenNames.add(nameKey(it)) }
        return dedupeRows(curated + extended).take(limit)
    }

    /** Lower-cased English name, used to fold GeoNames' repeated towns. */
    private fun nameKey(place: Place): String =
        place.nameEn.trim().lowercase(Locale.ROOT)

    /**
     * [search] after making sure the bundled GeoNames list is loaded. The
     * picker uses this so a small town such as Alangudi (only in the asset)
     * is found on the very first keystroke. Cheap after the first call; safe
     * from a background thread.
     */
    fun searchIncludingExtended(context: RpContext, query: String, limit: Int = 8): List<Place> {
        if (!extendedLoaded) loadExtended(context)
        return search(query, limit)
    }

    fun byNameEn(nameEn: String): Place? =
        PLACES.firstOrNull { it.nameEn == nameEn }
            ?: extendedPlaces.firstOrNull { it.nameEn.equals(nameEn, ignoreCase = true) }

    /**
     * Finds an atlas place whose English or Tamil name appears inside
     * [text] — used to resolve short Plus Codes against their locality
     * (e.g. "WQ6Q+84X Jaipur, Rajasthan") and to label shared places.
     * Curated list wins; longest matching name wins within a tier.
     */
    fun findByLooseName(text: String): Place? {
        val lower = text.lowercase(Locale.ROOT)
        fun longestMatch(places: List<Place>): Place? = places
            .filter {
                it.nameTa in text ||
                    (it.nameEn.length >= 4 && lower.contains(it.nameEn.lowercase(Locale.ROOT)))
            }
            .maxByOrNull { it.nameEn.length }
        return longestMatch(PLACES) ?: if (extendedLoaded) longestMatch(extendedPlaces) else null
    }

    private fun degDistance(lat: Double, lon: Double, place: Place): Double {
        val dy = lat - place.lat
        val dx = (lon - place.lon) * cos(Math.toRadians((lat + place.lat) / 2.0))
        return sqrt(dx * dx + dy * dy)
    }

    private fun nearestRaw(lat: Double, lon: Double): Pair<Place, Double>? {
        var best: Place? = null
        var bestDist = Double.MAX_VALUE
        for (place in PLACES) {
            val d = degDistance(lat, lon, place)
            if (d < bestDist) {
                bestDist = d
                best = place
            }
        }
        return best?.let { it to bestDist }
    }

    /** Closest atlas place within [maxDeg] degrees (approx), or null. */
    fun nearest(lat: Double, lon: Double, maxDeg: Double = 0.75): Place? {
        val curated = nearestRaw(lat, lon)
        val extended = if (extendedLoaded) nearestExtendedRaw(lat, lon) else null
        val best = when {
            curated == null -> extended
            extended == null -> curated
            extended.second < curated.second -> extended
            else -> curated
        }
        return best?.takeIf { it.second <= maxDeg }?.first
    }

    private fun nearestExtendedRaw(lat: Double, lon: Double): Pair<Place, Double>? {
        var best: Place? = null
        var bestDist = Double.MAX_VALUE
        for (place in extendedPlaces) {
            val d = degDistance(lat, lon, place)
            if (d < bestDist) {
                bestDist = d
                best = place
            }
        }
        return best?.let { it to bestDist }
    }

    /**
     * Timezone for arbitrary coordinates: the nearest atlas place's zone
     * when one is reasonably close, India's zone inside the India bounding
     * box, Sri Lanka's zone in its waters, otherwise a fixed-offset zone
     * from the longitude bucket (a labelled approximation — pick a nearby
     * atlas place for an exact IANA zone).
     */
    fun inferZoneId(lat: Double, lon: Double): ZoneId {
        val near = nearestRaw(lat, lon)
        if (near != null && near.second <= 2.0) return ZoneId.of(near.first.zoneId)
        if (lat in 6.0..38.0 && lon in 66.0..98.0) return ZoneId.of("Asia/Kolkata")
        if (lat in 5.0..10.5 && lon in 79.5..82.0) return ZoneId.of("Asia/Colombo")
        val totalMin = Math.round(lon / 15.0) * 60
        val sign = if (totalMin < 0) "-" else "+"
        val a = abs(totalMin)
        return ZoneId.of(String.format(Locale.US, "%s%02d:%02d", sign, a / 60, a % 60))
    }
}
