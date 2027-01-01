package com.prayertimes.core.model

import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Serializable
enum class PrayerType(
    val displayName: String,
    val shortLabel: String,
    val arabicName: String,
    val isFard: Boolean,
) {
    FAJR("Fajr", "Fajr", "الفجر", true),
    SUNRISE("Sunrise", "Sunrise", "الشروق", false),
    DHUHR("Dhuhr", "Dhuhr", "الظهر", true),
    ASR("Asr", "Asr", "العصر", true),
    MAGHRIB("Maghrib", "Maghrib", "المغرب", true),
    ISHA("Isha", "Isha", "العشاء", true),
}

@Serializable
enum class ScheduleSourceType {
    EZANI_HTML,
    MUSLIM_BY_API,
    ISLAM_BY_HTML,
    ACJU_PDF,
    ASTRONOMICAL,
}

@Serializable
enum class CalculationMethod(
    val id: String,
    val displayName: String,
    val fajrAngle: Double,
    val ishaAngle: Double?,
    val ishaIntervalMinutes: Int? = null,
    val dhuhrOffsetMinutes: Int = 1,
    val hanafiAsr: Boolean = false,
) {
    MWL("mwl", "Muslim World League (18° / 17°)", 18.0, 17.0),
    ISNA("isna", "ISNA — North America (15° / 15°)", 15.0, 15.0),
    EGYPT("egypt", "Egyptian General Authority (19.5° / 17.5°)", 19.5, 17.5),
    UMM_AL_QURA("umm_al_qura", "Umm al-Qura — Makkah (18.5° / 90m)", 18.5, null, ishaIntervalMinutes = 90),
    KARACHI("karachi", "Karachi — South Asia (18° / 18°)", 18.0, 18.0, hanafiAsr = true),
    DUBAI("dubai", "Dubai / Gulf (18.2° / 18.2°)", 18.2, 18.2),
    JAKIM("jakim", "JAKIM / MUIS — SE Asia (20° / 18°)", 20.0, 18.0),
    DIYANET("diyanet", "Diyanet — Turkey (18° / 17°)", 18.0, 17.0),
    FRANCE_UOIF("uoif", "UOIF — France (12° / 12°)", 12.0, 12.0),
    RUSSIA_SAM("russia_sam", "Russia / Central Asia (16° / 15°)", 16.0, 15.0);

    companion object {
        fun byId(id: String?): CalculationMethod? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }

        fun forCountryCode(countryCode: String?): CalculationMethod = when (countryCode?.uppercase()) {
            "US", "CA" -> ISNA
            "SA", "YE" -> UMM_AL_QURA
            "AE", "QA", "BH", "KW", "OM" -> DUBAI
            "PK", "IN", "BD", "AF", "NP" -> KARACHI
            "MY", "SG", "ID", "BN" -> JAKIM
            "TR" -> DIYANET
            "FR" -> FRANCE_UOIF
            "EG", "SD", "LY", "SY", "LB", "JO", "PS", "IQ", "KE", "NG", "GH" -> EGYPT
            "RU", "KZ", "UZ", "KG", "TJ", "TM", "AZ" -> RUSSIA_SAM
            else -> MWL
        }
    }
}

@Serializable
data class CityConfig(
    val id: String,
    val displayName: String,
    val country: String,
    val zoneId: String,
    val latitude: Double,
    val longitude: Double,
    val sourceType: ScheduleSourceType,
    val sourceSlug: String,
    val calculationMethod: String,
    val countryCode: String = "",
    val calculationMethodId: String? = null,
)

object SupportedCities {
    const val AUTO_CITY_ID = "auto"

    val COLOMBO = CityConfig(
        id = "colombo",
        displayName = "Colombo",
        country = "Sri Lanka",
        countryCode = "LK",
        zoneId = "Asia/Colombo",
        latitude = 6.9271,
        longitude = 79.8612,
        sourceType = ScheduleSourceType.ACJU_PDF,
        sourceSlug = "01.-Colombo",
        calculationMethod = "ACJU",
    )

    val VITEBSK = CityConfig(
        id = "vitebsk",
        displayName = "Vitebsk",
        country = "Belarus",
        countryCode = "BY",
        zoneId = "Europe/Minsk",
        latitude = 55.1904,
        longitude = 30.2049,
        sourceType = ScheduleSourceType.ISLAM_BY_HTML,
        sourceSlug = "Витебск",
        calculationMethod = "Islam.by (Belarus)",
    )

    private fun astro(
        id: String,
        name: String,
        country: String,
        code: String,
        zoneId: String,
        lat: Double,
        lon: Double,
        method: CalculationMethod = CalculationMethod.forCountryCode(code),
    ) = CityConfig(
        id = id,
        displayName = name,
        country = country,
        countryCode = code,
        zoneId = zoneId,
        latitude = lat,
        longitude = lon,
        sourceType = ScheduleSourceType.ASTRONOMICAL,
        sourceSlug = id,
        calculationMethod = method.displayName,
        calculationMethodId = method.id,
    )

    val presetWorldwide: List<CityConfig> = listOf(
        // === Official Synced Sources (Pinned) ===
        COLOMBO,
        VITEBSK,

        // === Sri Lanka (additional regions) ===
        astro("kandy", "Kandy", "Sri Lanka", "LK", "Asia/Colombo", 7.2906, 80.6337, CalculationMethod.MWL),
        astro("galle", "Galle", "Sri Lanka", "LK", "Asia/Colombo", 6.0535, 80.2210, CalculationMethod.MWL),
        astro("jaffna", "Jaffna", "Sri Lanka", "LK", "Asia/Colombo", 9.6615, 80.0255, CalculationMethod.MWL),
        astro("batticaloa", "Batticaloa", "Sri Lanka", "LK", "Asia/Colombo", 7.7310, 81.6747, CalculationMethod.MWL),
        astro("trincomalee", "Trincomalee", "Sri Lanka", "LK", "Asia/Colombo", 8.5874, 81.2152, CalculationMethod.MWL),

        // === Belarus (all 6 major cities via official Islam.by) ===
        CityConfig(
            id = "minsk",
            displayName = "Minsk",
            country = "Belarus",
            countryCode = "BY",
            zoneId = "Europe/Minsk",
            latitude = 53.9006,
            longitude = 27.5590,
            sourceType = ScheduleSourceType.ISLAM_BY_HTML,
            sourceSlug = "Минск",
            calculationMethod = "Islam.by (Belarus)",
            calculationMethodId = CalculationMethod.RUSSIA_SAM.id,
        ),
        CityConfig(
            id = "brest",
            displayName = "Brest",
            country = "Belarus",
            countryCode = "BY",
            zoneId = "Europe/Minsk",
            latitude = 52.0976,
            longitude = 23.7341,
            sourceType = ScheduleSourceType.ISLAM_BY_HTML,
            sourceSlug = "Брест",
            calculationMethod = "Islam.by (Belarus)",
            calculationMethodId = CalculationMethod.RUSSIA_SAM.id,
        ),
        CityConfig(
            id = "grodno",
            displayName = "Grodno",
            country = "Belarus",
            countryCode = "BY",
            zoneId = "Europe/Minsk",
            latitude = 53.6694,
            longitude = 23.8131,
            sourceType = ScheduleSourceType.ISLAM_BY_HTML,
            sourceSlug = "Гродно",
            calculationMethod = "Islam.by (Belarus)",
            calculationMethodId = CalculationMethod.RUSSIA_SAM.id,
        ),
        CityConfig(
            id = "gomel",
            displayName = "Gomel",
            country = "Belarus",
            countryCode = "BY",
            zoneId = "Europe/Minsk",
            latitude = 52.4345,
            longitude = 30.9754,
            sourceType = ScheduleSourceType.ISLAM_BY_HTML,
            sourceSlug = "Гомель",
            calculationMethod = "Islam.by (Belarus)",
            calculationMethodId = CalculationMethod.RUSSIA_SAM.id,
        ),
        CityConfig(
            id = "mogilev",
            displayName = "Mogilev",
            country = "Belarus",
            countryCode = "BY",
            zoneId = "Europe/Minsk",
            latitude = 53.9007,
            longitude = 30.3314,
            sourceType = ScheduleSourceType.ISLAM_BY_HTML,
            sourceSlug = "Могилев",
            calculationMethod = "Islam.by (Belarus)",
            calculationMethodId = CalculationMethod.RUSSIA_SAM.id,
        ),

        // === Australia (all states & territories) ===
        astro("sydney", "Sydney (NSW)", "Australia", "AU", "Australia/Sydney", -33.8688, 151.2093, CalculationMethod.MWL),
        astro("melbourne", "Melbourne (VIC)", "Australia", "AU", "Australia/Melbourne", -37.8136, 144.9631, CalculationMethod.MWL),
        astro("brisbane", "Brisbane (QLD)", "Australia", "AU", "Australia/Brisbane", -27.4705, 153.0260, CalculationMethod.MWL),
        astro("perth", "Perth (WA)", "Australia", "AU", "Australia/Perth", -31.9505, 115.8605, CalculationMethod.MWL),
        astro("adelaide", "Adelaide (SA)", "Australia", "AU", "Australia/Adelaide", -34.9285, 138.6007, CalculationMethod.MWL),
        astro("hobart", "Hobart (TAS)", "Australia", "AU", "Australia/Hobart", -42.8821, 147.3272, CalculationMethod.MWL),
        astro("darwin", "Darwin (NT)", "Australia", "AU", "Australia/Darwin", -12.4634, 130.8456, CalculationMethod.MWL),
        astro("canberra", "Canberra (ACT)", "Australia", "AU", "Australia/Sydney", -35.2809, 149.1300, CalculationMethod.MWL),

        // === New Zealand ===
        astro("auckland", "Auckland", "New Zealand", "NZ", "Pacific/Auckland", -36.8485, 174.7633, CalculationMethod.MWL),
        astro("wellington", "Wellington", "New Zealand", "NZ", "Pacific/Auckland", -41.2865, 174.7762, CalculationMethod.MWL),

        // === Saudi Arabia ===
        astro("makkah", "Makkah", "Saudi Arabia", "SA", "Asia/Riyadh", 21.4225, 39.8262, CalculationMethod.UMM_AL_QURA),
        astro("madinah", "Madinah", "Saudi Arabia", "SA", "Asia/Riyadh", 24.4672, 39.6112, CalculationMethod.UMM_AL_QURA),
        astro("riyadh", "Riyadh", "Saudi Arabia", "SA", "Asia/Riyadh", 24.7136, 46.6753, CalculationMethod.UMM_AL_QURA),
        astro("jeddah", "Jeddah", "Saudi Arabia", "SA", "Asia/Riyadh", 21.4858, 39.1925, CalculationMethod.UMM_AL_QURA),
        astro("dammam", "Dammam", "Saudi Arabia", "SA", "Asia/Riyadh", 26.4207, 50.0888, CalculationMethod.UMM_AL_QURA),

        // === Gulf & Middle East ===
        astro("dubai", "Dubai", "United Arab Emirates", "AE", "Asia/Dubai", 25.2048, 55.2708, CalculationMethod.DUBAI),
        astro("abu_dhabi", "Abu Dhabi", "United Arab Emirates", "AE", "Asia/Dubai", 24.4539, 54.3773, CalculationMethod.DUBAI),
        astro("sharjah", "Sharjah", "United Arab Emirates", "AE", "Asia/Dubai", 25.3463, 55.4209, CalculationMethod.DUBAI),
        astro("doha", "Doha", "Qatar", "QA", "Asia/Qatar", 25.2854, 51.5310, CalculationMethod.DUBAI),
        astro("kuwait_city", "Kuwait City", "Kuwait", "KW", "Asia/Kuwait", 29.3759, 47.9774, CalculationMethod.DUBAI),
        astro("manama", "Manama", "Bahrain", "BH", "Asia/Bahrain", 26.2285, 50.5860, CalculationMethod.DUBAI),
        astro("muscat", "Muscat", "Oman", "OM", "Asia/Muscat", 23.5880, 58.3829, CalculationMethod.DUBAI),
        astro("sanaa", "Sana'a", "Yemen", "YE", "Asia/Aden", 15.3694, 44.1910, CalculationMethod.UMM_AL_QURA),
        astro("amman", "Amman", "Jordan", "JO", "Asia/Amman", 31.9454, 35.9284, CalculationMethod.EGYPT),
        astro("jerusalem", "Jerusalem", "Palestine", "PS", "Asia/Jerusalem", 31.7683, 35.2137, CalculationMethod.EGYPT),
        astro("beirut", "Beirut", "Lebanon", "LB", "Asia/Beirut", 33.8938, 35.5018, CalculationMethod.EGYPT),
        astro("damascus", "Damascus", "Syria", "SY", "Asia/Damascus", 33.5138, 36.2765, CalculationMethod.EGYPT),
        astro("baghdad", "Baghdad", "Iraq", "IQ", "Asia/Baghdad", 33.3152, 44.3661, CalculationMethod.EGYPT),

        // === Turkey ===
        astro("istanbul", "Istanbul", "Turkey", "TR", "Europe/Istanbul", 41.0082, 28.9784, CalculationMethod.DIYANET),
        astro("ankara", "Ankara", "Turkey", "TR", "Europe/Istanbul", 39.9334, 32.8597, CalculationMethod.DIYANET),
        astro("izmir", "Izmir", "Turkey", "TR", "Europe/Istanbul", 38.4237, 27.1428, CalculationMethod.DIYANET),
        astro("antalya", "Antalya", "Turkey", "TR", "Europe/Istanbul", 36.8969, 30.7133, CalculationMethod.DIYANET),
        astro("bursa", "Bursa", "Turkey", "TR", "Europe/Istanbul", 40.1885, 29.0610, CalculationMethod.DIYANET),
        astro("trabzon", "Trabzon", "Turkey", "TR", "Europe/Istanbul", 41.0027, 39.7168, CalculationMethod.DIYANET),

        // === Malaysia (Peninsular & Borneo) ===
        astro("kuala_lumpur", "Kuala Lumpur", "Malaysia", "MY", "Asia/Kuala_Lumpur", 3.1390, 101.6869, CalculationMethod.JAKIM),
        astro("penang", "George Town (Penang)", "Malaysia", "MY", "Asia/Kuala_Lumpur", 5.4141, 100.3288, CalculationMethod.JAKIM),
        astro("johor_bahru", "Johor Bahru", "Malaysia", "MY", "Asia/Kuala_Lumpur", 1.4927, 103.7414, CalculationMethod.JAKIM),
        astro("kota_kinabalu", "Kota Kinabalu (Sabah)", "Malaysia", "MY", "Asia/Kuala_Lumpur", 5.9804, 116.0735, CalculationMethod.JAKIM),
        astro("kuching", "Kuching (Sarawak)", "Malaysia", "MY", "Asia/Kuala_Lumpur", 1.5533, 110.3592, CalculationMethod.JAKIM),

        // === Southeast Asia & East Asia ===
        astro("singapore", "Singapore", "Singapore", "SG", "Asia/Singapore", 1.3521, 103.8198, CalculationMethod.JAKIM),
        astro("bandar_seri_begawan", "Bandar Seri Begawan", "Brunei", "BN", "Asia/Brunei", 4.9031, 114.9398, CalculationMethod.JAKIM),
        astro("jakarta", "Jakarta (WIB)", "Indonesia", "ID", "Asia/Jakarta", -6.2088, 106.8456, CalculationMethod.JAKIM),
        astro("surabaya", "Surabaya (WIB)", "Indonesia", "ID", "Asia/Jakarta", -7.2575, 112.7521, CalculationMethod.JAKIM),
        astro("makassar", "Makassar (WITA)", "Indonesia", "ID", "Asia/Makassar", -5.1477, 119.4327, CalculationMethod.JAKIM),
        astro("denpasar", "Denpasar / Bali (WITA)", "Indonesia", "ID", "Asia/Makassar", -8.6705, 115.2126, CalculationMethod.JAKIM),
        astro("jayapura", "Jayapura (WIT)", "Indonesia", "ID", "Asia/Jayapura", -2.5916, 140.6690, CalculationMethod.JAKIM),
        astro("bangkok", "Bangkok", "Thailand", "TH", "Asia/Bangkok", 13.7563, 100.5018, CalculationMethod.MWL),
        astro("manila", "Manila", "Philippines", "PH", "Asia/Manila", 14.5995, 120.9842, CalculationMethod.MWL),
        astro("ho_chi_minh", "Ho Chi Minh City", "Vietnam", "VN", "Asia/Ho_Chi_Minh", 10.8231, 106.6297, CalculationMethod.MWL),
        astro("tokyo", "Tokyo", "Japan", "JP", "Asia/Tokyo", 35.6762, 139.6503, CalculationMethod.MWL),
        astro("osaka", "Osaka", "Japan", "JP", "Asia/Tokyo", 34.6937, 135.5023, CalculationMethod.MWL),
        astro("seoul", "Seoul", "South Korea", "KR", "Asia/Seoul", 37.5665, 126.9780, CalculationMethod.MWL),
        astro("beijing", "Beijing", "China", "CN", "Asia/Shanghai", 39.9042, 116.4074, CalculationMethod.MWL),
        astro("urumqi", "Urumqi", "China", "CN", "Asia/Urumqi", 43.8256, 87.6168, CalculationMethod.MWL),
        astro("hong_kong", "Hong Kong", "China", "HK", "Asia/Hong_Kong", 22.3193, 114.1694, CalculationMethod.MWL),

        // === South Asia ===
        astro("karachi", "Karachi", "Pakistan", "PK", "Asia/Karachi", 24.8607, 67.0011, CalculationMethod.KARACHI),
        astro("lahore", "Lahore", "Pakistan", "PK", "Asia/Karachi", 31.5204, 74.3587, CalculationMethod.KARACHI),
        astro("islamabad", "Islamabad", "Pakistan", "PK", "Asia/Karachi", 33.6844, 73.0479, CalculationMethod.KARACHI),
        astro("peshawar", "Peshawar", "Pakistan", "PK", "Asia/Karachi", 34.0151, 71.5249, CalculationMethod.KARACHI),
        astro("quetta", "Quetta", "Pakistan", "PK", "Asia/Karachi", 30.1798, 66.9750, CalculationMethod.KARACHI),
        astro("mumbai", "Mumbai", "India", "IN", "Asia/Kolkata", 19.0760, 72.8777, CalculationMethod.KARACHI),
        astro("delhi", "New Delhi", "India", "IN", "Asia/Kolkata", 28.6139, 77.2090, CalculationMethod.KARACHI),
        astro("bengaluru", "Bengaluru", "India", "IN", "Asia/Kolkata", 12.9716, 77.5946, CalculationMethod.KARACHI),
        astro("hyderabad", "Hyderabad", "India", "IN", "Asia/Kolkata", 17.3850, 78.4867, CalculationMethod.KARACHI),
        astro("chennai", "Chennai", "India", "IN", "Asia/Kolkata", 13.0827, 80.2707, CalculationMethod.KARACHI),
        astro("kolkata", "Kolkata", "India", "IN", "Asia/Kolkata", 22.5726, 88.3639, CalculationMethod.KARACHI),
        astro("dhaka", "Dhaka", "Bangladesh", "BD", "Asia/Dhaka", 23.8103, 90.4125, CalculationMethod.KARACHI),
        astro("chittagong", "Chittagong", "Bangladesh", "BD", "Asia/Dhaka", 22.3569, 91.7832, CalculationMethod.KARACHI),
        astro("male", "Malé", "Maldives", "MV", "Indian/Maldives", 4.1755, 73.5093, CalculationMethod.MWL),
        astro("kathmandu", "Kathmandu", "Nepal", "NP", "Asia/Kathmandu", 27.7172, 85.3240, CalculationMethod.KARACHI),
        astro("kabul", "Kabul", "Afghanistan", "AF", "Asia/Kabul", 34.5553, 69.2075, CalculationMethod.KARACHI),

        // === Russia & Central Asia (multiple time zones) ===
        astro("moscow", "Moscow (MSK)", "Russia", "RU", "Europe/Moscow", 55.7558, 37.6173, CalculationMethod.RUSSIA_SAM),
        astro("st_petersburg", "Saint Petersburg (MSK)", "Russia", "RU", "Europe/Moscow", 59.9311, 30.3609, CalculationMethod.RUSSIA_SAM),
        astro("kazan", "Kazan (MSK)", "Russia", "RU", "Europe/Moscow", 55.7961, 49.1064, CalculationMethod.RUSSIA_SAM),
        astro("yekaterinburg", "Yekaterinburg (YEKT)", "Russia", "RU", "Asia/Yekaterinburg", 56.8389, 60.6057, CalculationMethod.RUSSIA_SAM),
        astro("novosibirsk", "Novosibirsk (NOVT)", "Russia", "RU", "Asia/Novosibirsk", 55.0084, 82.9357, CalculationMethod.RUSSIA_SAM),
        astro("vladivostok", "Vladivostok (VLAT)", "Russia", "RU", "Asia/Vladivostok", 43.1155, 131.8855, CalculationMethod.RUSSIA_SAM),
        astro("almaty", "Almaty", "Kazakhstan", "KZ", "Asia/Almaty", 43.2220, 76.8512, CalculationMethod.RUSSIA_SAM),
        astro("astana", "Astana", "Kazakhstan", "KZ", "Asia/Almaty", 51.1694, 71.4491, CalculationMethod.RUSSIA_SAM),
        astro("tashkent", "Tashkent", "Uzbekistan", "UZ", "Asia/Tashkent", 41.2995, 69.2401, CalculationMethod.RUSSIA_SAM),
        astro("baku", "Baku", "Azerbaijan", "AZ", "Asia/Baku", 40.4093, 49.8671, CalculationMethod.RUSSIA_SAM),
        astro("bishkek", "Bishkek", "Kyrgyzstan", "KG", "Asia/Bishkek", 42.8746, 74.5698, CalculationMethod.RUSSIA_SAM),
        astro("dushanbe", "Dushanbe", "Tajikistan", "TJ", "Asia/Dushanbe", 38.5598, 68.7870, CalculationMethod.RUSSIA_SAM),

        // === Europe ===
        astro("london", "London", "United Kingdom", "GB", "Europe/London", 51.5074, -0.1278, CalculationMethod.MWL),
        astro("birmingham", "Birmingham", "United Kingdom", "GB", "Europe/London", 52.4862, -1.8904, CalculationMethod.MWL),
        astro("manchester", "Manchester", "United Kingdom", "GB", "Europe/London", 53.4808, -2.2426, CalculationMethod.MWL),
        astro("edinburgh", "Edinburgh", "United Kingdom", "GB", "Europe/London", 55.9533, -3.1883, CalculationMethod.MWL),
        astro("dublin", "Dublin", "Ireland", "IE", "Europe/Dublin", 53.3498, -6.2603, CalculationMethod.MWL),
        astro("paris", "Paris", "France", "FR", "Europe/Paris", 48.8566, 2.3522, CalculationMethod.FRANCE_UOIF),
        astro("marseille", "Marseille", "France", "FR", "Europe/Paris", 43.2965, 5.3698, CalculationMethod.FRANCE_UOIF),
        astro("berlin", "Berlin", "Germany", "DE", "Europe/Berlin", 52.5200, 13.4050, CalculationMethod.MWL),
        astro("munich", "Munich", "Germany", "DE", "Europe/Berlin", 48.1351, 11.5820, CalculationMethod.MWL),
        astro("frankfurt", "Frankfurt", "Germany", "DE", "Europe/Berlin", 50.1109, 8.6821, CalculationMethod.MWL),
        astro("amsterdam", "Amsterdam", "Netherlands", "NL", "Europe/Amsterdam", 52.3676, 4.9041, CalculationMethod.MWL),
        astro("brussels", "Brussels", "Belgium", "BE", "Europe/Brussels", 50.8503, 4.3517, CalculationMethod.MWL),
        astro("madrid", "Madrid", "Spain", "ES", "Europe/Madrid", 40.4168, -3.7038, CalculationMethod.MWL),
        astro("barcelona", "Barcelona", "Spain", "ES", "Europe/Madrid", 41.3874, 2.1686, CalculationMethod.MWL),
        astro("lisbon", "Lisbon", "Portugal", "PT", "Europe/Lisbon", 38.7223, -9.1393, CalculationMethod.MWL),
        astro("rome", "Rome", "Italy", "IT", "Europe/Rome", 41.9028, 12.4964, CalculationMethod.MWL),
        astro("milan", "Milan", "Italy", "IT", "Europe/Rome", 45.4642, 9.1900, CalculationMethod.MWL),
        astro("zurich", "Zurich", "Switzerland", "CH", "Europe/Zurich", 47.3769, 8.5417, CalculationMethod.MWL),
        astro("vienna", "Vienna", "Austria", "AT", "Europe/Vienna", 48.2082, 16.3738, CalculationMethod.MWL),
        astro("stockholm", "Stockholm", "Sweden", "SE", "Europe/Stockholm", 59.3293, 18.0686, CalculationMethod.MWL),
        astro("oslo", "Oslo", "Norway", "NO", "Europe/Oslo", 59.9139, 10.7522, CalculationMethod.MWL),
        astro("copenhagen", "Copenhagen", "Denmark", "DK", "Europe/Copenhagen", 55.6761, 12.5683, CalculationMethod.MWL),
        astro("helsinki", "Helsinki", "Finland", "FI", "Europe/Helsinki", 60.1699, 24.9384, CalculationMethod.MWL),
        astro("warsaw", "Warsaw", "Poland", "PL", "Europe/Warsaw", 52.2297, 21.0122, CalculationMethod.MWL),
        astro("kyiv", "Kyiv", "Ukraine", "UA", "Europe/Kyiv", 50.4501, 30.5234, CalculationMethod.MWL),
        astro("athens", "Athens", "Greece", "GR", "Europe/Athens", 37.9838, 23.7275, CalculationMethod.MWL),
        astro("sarajevo", "Sarajevo", "Bosnia & Herzegovina", "BA", "Europe/Sarajevo", 43.8563, 18.4131, CalculationMethod.MWL),

        // === Africa ===
        astro("cairo", "Cairo", "Egypt", "EG", "Africa/Cairo", 30.0444, 31.2357, CalculationMethod.EGYPT),
        astro("alexandria", "Alexandria", "Egypt", "EG", "Africa/Cairo", 31.2001, 29.9187, CalculationMethod.EGYPT),
        astro("casablanca", "Casablanca", "Morocco", "MA", "Africa/Casablanca", 33.5731, -7.5898, CalculationMethod.MWL),
        astro("algiers", "Algiers", "Algeria", "DZ", "Africa/Algiers", 36.7538, 3.0588, CalculationMethod.EGYPT),
        astro("tunis", "Tunis", "Tunisia", "TN", "Africa/Tunis", 36.8065, 10.1815, CalculationMethod.EGYPT),
        astro("tripoli", "Tripoli", "Libya", "LY", "Africa/Tripoli", 32.8872, 13.1913, CalculationMethod.EGYPT),
        astro("khartoum", "Khartoum", "Sudan", "SD", "Africa/Khartoum", 15.5007, 32.5599, CalculationMethod.EGYPT),
        astro("lagos", "Lagos", "Nigeria", "NG", "Africa/Lagos", 6.5244, 3.3792, CalculationMethod.EGYPT),
        astro("dakar", "Dakar", "Senegal", "SN", "Africa/Dakar", 14.7167, -17.4677, CalculationMethod.MWL),
        astro("nairobi", "Nairobi", "Kenya", "KE", "Africa/Nairobi", -1.2921, 36.8219, CalculationMethod.EGYPT),
        astro("dar_es_salaam", "Dar es Salaam", "Tanzania", "TZ", "Africa/Dar_es_Salaam", -6.7924, 39.2083, CalculationMethod.EGYPT),
        astro("addis_ababa", "Addis Ababa", "Ethiopia", "ET", "Africa/Addis_Ababa", 9.0320, 38.7469, CalculationMethod.EGYPT),
        astro("johannesburg", "Johannesburg", "South Africa", "ZA", "Africa/Johannesburg", -26.2041, 28.0473, CalculationMethod.MWL),
        astro("cape_town", "Cape Town", "South Africa", "ZA", "Africa/Johannesburg", -33.9249, 18.4241, CalculationMethod.MWL),

        // === USA (all time zones) ===
        astro("new_york", "New York (ET)", "United States", "US", "America/New_York", 40.7128, -74.0060, CalculationMethod.ISNA),
        astro("miami", "Miami (ET)", "United States", "US", "America/New_York", 25.7617, -80.1918, CalculationMethod.ISNA),
        astro("chicago", "Chicago (CT)", "United States", "US", "America/Chicago", 41.8781, -87.6298, CalculationMethod.ISNA),
        astro("houston", "Houston (CT)", "United States", "US", "America/Chicago", 29.7604, -95.3698, CalculationMethod.ISNA),
        astro("denver", "Denver (MT)", "United States", "US", "America/Denver", 39.7392, -104.9903, CalculationMethod.ISNA),
        astro("phoenix", "Phoenix (MST)", "United States", "US", "America/Phoenix", 33.4484, -112.0740, CalculationMethod.ISNA),
        astro("los_angeles", "Los Angeles (PT)", "United States", "US", "America/Los_Angeles", 34.0522, -118.2437, CalculationMethod.ISNA),
        astro("seattle", "Seattle (PT)", "United States", "US", "America/Los_Angeles", 47.6062, -122.3321, CalculationMethod.ISNA),
        astro("anchorage", "Anchorage (AKT)", "United States", "US", "America/Anchorage", 61.2181, -149.9003, CalculationMethod.ISNA),
        astro("honolulu", "Honolulu (HST)", "United States", "US", "Pacific/Honolulu", 21.3069, -157.8583, CalculationMethod.ISNA),

        // === Canada (all major time zones) ===
        astro("halifax", "Halifax (AT)", "Canada", "CA", "America/Halifax", 44.6488, -63.5752, CalculationMethod.ISNA),
        astro("toronto", "Toronto (ET)", "Canada", "CA", "America/Toronto", 43.6532, -79.3832, CalculationMethod.ISNA),
        astro("montreal", "Montreal (ET)", "Canada", "CA", "America/Toronto", 45.5017, -73.5673, CalculationMethod.ISNA),
        astro("winnipeg", "Winnipeg (CT)", "Canada", "CA", "America/Winnipeg", 49.8951, -97.1384, CalculationMethod.ISNA),
        astro("calgary", "Calgary (MT)", "Canada", "CA", "America/Edmonton", 51.0447, -114.0719, CalculationMethod.ISNA),
        astro("vancouver", "Vancouver (PT)", "Canada", "CA", "America/Vancouver", 49.2827, -123.1207, CalculationMethod.ISNA),

        // === Latin America ===
        astro("mexico_city", "Mexico City", "Mexico", "MX", "America/Mexico_City", 19.4326, -99.1332, CalculationMethod.ISNA),
        astro("sao_paulo", "São Paulo", "Brazil", "BR", "America/Sao_Paulo", -23.5505, -46.6333, CalculationMethod.MWL),
        astro("buenos_aires", "Buenos Aires", "Argentina", "AR", "America/Argentina/Buenos_Aires", -34.6037, -58.3816, CalculationMethod.MWL),
    )

    /** Official online-synced cities (ACJU & Islam.by). */
    val officialSynced: List<CityConfig> = listOf(COLOMBO, VITEBSK)

    val all: List<CityConfig> = presetWorldwide

    fun byId(id: String, customCity: CityConfig? = null): CityConfig {
        if (id.equals(AUTO_CITY_ID, ignoreCase = true) && customCity != null) return customCity
        return all.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: COLOMBO
    }

    fun forAutoDetectedLocation(
        cityName: String,
        countryName: String,
        countryCode: String,
        latitude: Double,
        longitude: Double,
        zoneId: String,
    ): CityConfig {
        // Always prefer the exact official sources for Sri Lanka & Belarus!
        if (countryCode.equals("LK", ignoreCase = true)) return COLOMBO
        if (countryCode.equals("BY", ignoreCase = true)) return VITEBSK
        val method = CalculationMethod.forCountryCode(countryCode)
        return CityConfig(
            id = AUTO_CITY_ID,
            displayName = cityName.ifBlank { "Current Location" },
            country = countryName.ifBlank { countryCode.uppercase() },
            countryCode = countryCode.uppercase(),
            zoneId = zoneId,
            latitude = latitude,
            longitude = longitude,
            sourceType = ScheduleSourceType.ASTRONOMICAL,
            sourceSlug = AUTO_CITY_ID,
            calculationMethod = method.displayName,
            calculationMethodId = method.id,
        )
    }
}

@Serializable
data class DailyPrayerTimes(
    val cityId: String,
    val dateIso: String,
    val fajr: String,
    val sunrise: String,
    val dhuhr: String,
    val asr: String,
    val maghrib: String,
    val isha: String,
) {
    fun localDate(): LocalDate = LocalDate.parse(dateIso, DateTimeFormatter.ISO_LOCAL_DATE)

    fun timeStringFor(type: PrayerType): String = when (type) {
        PrayerType.FAJR -> fajr
        PrayerType.SUNRISE -> sunrise
        PrayerType.DHUHR -> dhuhr
        PrayerType.ASR -> asr
        PrayerType.MAGHRIB -> maghrib
        PrayerType.ISHA -> isha
    }

    fun timeFor(type: PrayerType): LocalTime = LocalTime.parse(timeStringFor(type), HH_MM)

    companion object {
        val HH_MM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}

data class PrayerInstantEvent(
    val prayer: PrayerType,
    val scheduleDate: LocalDate,
    val instant: Instant,
)

data class PrayerWindowState(
    val city: CityConfig,
    val currentDate: LocalDate,
    val todaySchedule: DailyPrayerTimes,
    val currentPrayer: PrayerType,
    val currentPrayerStart: Instant,
    val nextPrayer: PrayerType,
    val nextPrayerTime: Instant,
    val progressFraction: Float,
    val remaining: Duration,
)

data class HijriDateInfo(
    val day: Int,
    val month: Int,
    val year: Int,
    val monthNameEn: String,
    val monthNameAr: String,
) {
    fun formattedEn(): String = "$day $monthNameEn $year AH"

    fun formattedAr(): String =
        "${toArabicIndic(day)} $monthNameAr ${toArabicIndic(year)} هـ"

    companion object {
        fun toArabicIndic(number: Int): String {
            val digits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
            return number.toString().map { ch ->
                if (ch in '0'..'9') digits[ch - '0'] else ch
            }.joinToString("")
        }
    }
}

data class DayChange(
    val dateIso: String,
    val old: DailyPrayerTimes,
    val updated: DailyPrayerTimes,
    val changedPrayers: Set<PrayerType>,
)

data class ScheduleDiff(
    val added: List<DailyPrayerTimes>,
    val updated: List<DayChange>,
    val unchangedCount: Int,
) {
    val hasChanges: Boolean get() = added.isNotEmpty() || updated.isNotEmpty()
    val allToUpsert: List<DailyPrayerTimes>
        get() = added + updated.map { it.updated }
}

@Serializable
data class NotificationConfig(
    val enabledPrayers: Map<PrayerType, Boolean> = PrayerType.entries.associateWith { true },
    val soundUri: String? = null,
    val vibrate: Boolean = true,
    val reminderEnabled: Boolean = true,
    val reminderMinutesBefore: Int = DEFAULT_REMINDER_MINUTES,
    val mirrorToWatch: Boolean = false,
) {
    fun isEnabled(prayer: PrayerType): Boolean = enabledPrayers[prayer] ?: true

    fun clampedReminderMinutes(): Int =
        reminderMinutesBefore.coerceIn(MIN_REMINDER_MINUTES, MAX_REMINDER_MINUTES)

    companion object {
        const val DEFAULT_REMINDER_MINUTES = 15
        const val MIN_REMINDER_MINUTES = 1
        const val MAX_REMINDER_MINUTES = 180
    }
}

object PrayerNotificationId {
    fun dismissalId(
        cityId: String,
        dateIso: String?,
        prayer: PrayerType,
        isReminder: Boolean,
    ): String? {
        val cleanDate = dateIso?.trim().orEmpty()
        if (cleanDate.isEmpty()) return null
        val kind = if (isReminder) "reminder" else "exact"
        return "prayer:${cityId.trim()}:$cleanDate:${prayer.name}:$kind"
    }
}

@Serializable
data class WearSyncPayload(
    val selectedCityId: String,
    val schedules: List<DailyPrayerTimes>,
    val lastVerifiedEpochMs: Long,
    val syncedAtEpochMs: Long,
)

data class SyncReport(
    val cityId: String,
    val verifiedAtEpochMs: Long,
    val daysChecked: Int,
    val daysAdded: Int,
    val daysUpdated: Int,
    val errorMessage: String? = null,
) {
    val isSuccess: Boolean get() = errorMessage == null
}
