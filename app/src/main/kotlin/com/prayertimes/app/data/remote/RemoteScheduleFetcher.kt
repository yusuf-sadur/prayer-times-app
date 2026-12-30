package com.prayertimes.app.data.remote

import com.prayertimes.core.engine.PrayerAstronomicalCalculator
import com.prayertimes.core.model.CityConfig
import com.prayertimes.core.model.DailyPrayerTimes
import com.prayertimes.core.model.ScheduleSourceType
import com.prayertimes.core.parser.AcjuPdfParser
import com.prayertimes.core.parser.EzaniHtmlParser
import com.prayertimes.core.parser.IslamByHtmlParser
import com.prayertimes.core.parser.MuslimByJsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

class RemoteScheduleFetcher(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build(),
) {
    /**
     * Dedicated derived client used ONLY for islam.by.
     *
     * Preserves full Android system CA chain & expiry verification via the default TrustManager.
     * Accepts islam.by directly when they renew their own cert, and currently permits their
     * valid GlobalSign-issued hosting wildcard cert (CN=*.hoster.by) for host "islam.by" only.
     */
    private val islamByClient: OkHttpClient by lazy {
        val defaultVerifier = HttpsURLConnection.getDefaultHostnameVerifier()
        client.newBuilder()
            .hostnameVerifier { hostname, session ->
                defaultVerifier.verify(hostname, session) ||
                    (hostname.equals("islam.by", ignoreCase = true) &&
                        defaultVerifier.verify("hoster.by", session))
            }
            .build()
    }

    suspend fun fetchCitySchedules(
        city: CityConfig,
        fullYear: Boolean,
    ): List<DailyPrayerTimes> = withContext(Dispatchers.IO) {
        val today = LocalDate.now(ZoneId.of(city.zoneId))
        when (city.sourceType) {
            ScheduleSourceType.EZANI_HTML -> fetchEzani(city, today, fullYear)
            ScheduleSourceType.MUSLIM_BY_API -> fetchMuslimBy(city, today, fullYear)
            ScheduleSourceType.ISLAM_BY_HTML -> fetchIslamBy(city, today)
            ScheduleSourceType.ACJU_PDF -> fetchAcjuPdf(city, today, fullYear)
            ScheduleSourceType.ASTRONOMICAL -> PrayerAstronomicalCalculator.generateRange(
                city = city,
                start = today.minusDays(if (fullYear) 365 else 7),
                end = today.plusDays(if (fullYear) 730 else 60),
            )
        }
    }

    private fun fetchEzani(
        city: CityConfig,
        today: LocalDate,
        fullYear: Boolean,
    ): List<DailyPrayerTimes> {
        val years = buildSet {
            add(today.year)
            if (fullYear || today.monthValue >= 11) {
                add(today.year + 1)
            }
        }
        val combined = LinkedHashMap<String, DailyPrayerTimes>()
        for (year in years) {
            val url = "https://ezani.app/en/prayer-times/${city.sourceSlug}/$year"
            val html = executeGet(url, httpClient = client)
            val rows = EzaniHtmlParser.parse(html, cityId = city.id, minExpectedRows = 360)
            rows.forEach { combined[it.dateIso] = it }
        }
        return combined.values.sortedBy { it.dateIso }
    }

    private fun fetchAcjuPdf(
        city: CityConfig,
        today: LocalDate,
        fullYear: Boolean,
    ): List<DailyPrayerTimes> {
        val indexHtml = executeGet("https://www.acju.lk/prayer-times/", httpClient = client)
        val urlsByMonth = AcjuPdfParser.extractMonthlyPdfUrls(indexHtml, city.sourceSlug)
        if (urlsByMonth.isEmpty()) {
            throw IOException("No ACJU PDF links found for ${city.sourceSlug}")
        }

        val targetMonths = if (fullYear) {
            (1..12).toList()
        } else {
            val nextMonth = if (today.monthValue == 12) 1 else today.monthValue + 1
            listOf(today.monthValue, nextMonth)
        }
        val years = listOf(today.year, today.year + 1)

        val combined = LinkedHashMap<String, DailyPrayerTimes>()
        for (month in targetMonths) {
            val pdfUrl = urlsByMonth[month]
                ?: throw IOException("Missing ACJU PDF link for month $month")
            val pdfBytes = executeGetBytes(pdfUrl, httpClient = client)
            val rows = AcjuPdfParser.parseMonthPdf(
                pdfBytes = pdfBytes,
                cityId = city.id,
                years = years,
                minExpectedDays = 28,
            )
            rows.forEach { combined[it.dateIso] = it }
        }
        return combined.values.sortedBy { it.dateIso }
    }

    private fun fetchIslamBy(
        city: CityConfig,
        today: LocalDate,
    ): List<DailyPrayerTimes> {
        val encodedCity = URLEncoder.encode(city.sourceSlug, "UTF-8")
        val cookie = "city=$encodedCity"
        val homeHtml = executeGet("https://islam.by/", cookie = cookie, httpClient = islamByClient)
        val calendarUrl = IslamByHtmlParser.extractCalendarUrl(homeHtml)
            ?: throw IOException("Could not find monthly prayer link on islam.by")
        val calendarHtml = executeGet(calendarUrl, cookie = cookie, httpClient = islamByClient)
        return IslamByHtmlParser.parse(
            html = calendarHtml,
            cityId = city.id,
            referenceDate = today,
            minExpectedDays = 28,
        )
    }

    private fun fetchMuslimBy(
        city: CityConfig,
        today: LocalDate,
        fullYear: Boolean,
    ): List<DailyPrayerTimes> {
        val months = if (fullYear) {
            val list = mutableListOf<YearMonth>()
            for (m in 1..12) list.add(YearMonth.of(today.year, m))
            if (today.monthValue >= 11) {
                for (m in 1..12) list.add(YearMonth.of(today.year + 1, m))
            }
            list
        } else {
            val start = YearMonth.from(today)
            listOf(start, start.plusMonths(1), start.plusMonths(2))
        }

        val combined = LinkedHashMap<String, DailyPrayerTimes>()
        for (ym in months) {
            val url = "https://muslim.by/api/prayer-times/city/${city.sourceSlug}/month" +
                "?year=${ym.year}&month=${ym.monthValue}&method=${city.calculationMethod}&lang=en"
            val json = executeGet(url, httpClient = client)
            val rows = MuslimByJsonParser.parseMonth(json, cityId = city.id, minExpectedDays = 28)
            rows.forEach { combined[it.dateIso] = it }
        }
        return combined.values.sortedBy { it.dateIso }
    }

    private fun executeGet(
        url: String,
        cookie: String? = null,
        httpClient: OkHttpClient,
    ): String {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "PrayerTimesApp/1.0 (Android)")
        if (cookie != null) {
            builder.header("Cookie", cookie)
        }
        httpClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} fetching $url")
            }
            return response.body?.string()
                ?: throw IOException("Empty response body from $url")
        }
    }

    private fun executeGetBytes(
        url: String,
        httpClient: OkHttpClient,
    ): ByteArray {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "PrayerTimesApp/1.0 (Android)")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} fetching $url")
            }
            return response.body?.bytes()
                ?: throw IOException("Empty PDF response body from $url")
        }
    }
}
