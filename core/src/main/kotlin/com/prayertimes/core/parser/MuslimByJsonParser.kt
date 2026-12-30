package com.prayertimes.core.parser

import com.prayertimes.core.model.DailyPrayerTimes
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Parses monthly JSON payloads from:
 *   https://muslim.by/api/prayer-times/city/{slug}/month?year={y}&month={m}&method={method}&lang=en
 */
object MuslimByJsonParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    private val hhMmRegex = Regex("""^\d{2}:\d{2}$""")

    @Serializable
    private data class MonthResponse(
        val method: String? = null,
        val days: List<DayEntry> = emptyList(),
    )

    @Serializable
    private data class DayEntry(
        val date: String,
        val times: TimesEntry,
    )

    @Serializable
    private data class TimesEntry(
        val fajr: String,
        val sunrise: String,
        val dhuhr: String,
        val asr: String,
        val maghrib: String,
        val isha: String,
        @SerialName("midnight") val midnight: String? = null,
    )

    fun parseMonth(
        payload: String,
        cityId: String,
        minExpectedDays: Int = 28,
    ): List<DailyPrayerTimes> {
        val response = try {
            json.decodeFromString<MonthResponse>(payload)
        } catch (e: Exception) {
            throw ScheduleParseException("Failed to decode muslim.by JSON for $cityId", e)
        }

        if (response.days.size < minExpectedDays) {
            throw ScheduleParseException(
                "muslim.by returned ${response.days.size} days for $cityId (expected >= $minExpectedDays)",
            )
        }

        return response.days.map { day ->
            try {
                LocalDate.parse(day.date, DateTimeFormatter.ISO_LOCAL_DATE)
            } catch (e: Exception) {
                throw ScheduleParseException("Invalid date '${day.date}' from muslim.by for $cityId", e)
            }
            DailyPrayerTimes(
                cityId = cityId,
                dateIso = day.date,
                fajr = validateTime(day.times.fajr, cityId, day.date, "fajr"),
                sunrise = validateTime(day.times.sunrise, cityId, day.date, "sunrise"),
                dhuhr = validateTime(day.times.dhuhr, cityId, day.date, "dhuhr"),
                asr = validateTime(day.times.asr, cityId, day.date, "asr"),
                maghrib = validateTime(day.times.maghrib, cityId, day.date, "maghrib"),
                isha = validateTime(day.times.isha, cityId, day.date, "isha"),
            )
        }.sortedBy { it.dateIso }
    }

    private fun validateTime(raw: String, cityId: String, dateIso: String, field: String): String {
        val trimmed = raw.trim()
        if (!hhMmRegex.matches(trimmed)) {
            throw ScheduleParseException("Invalid $field '$raw' for $cityId on $dateIso")
        }
        try {
            LocalTime.parse(trimmed, DailyPrayerTimes.HH_MM)
        } catch (e: Exception) {
            throw ScheduleParseException("Out-of-range $field '$raw' for $cityId on $dateIso", e)
        }
        return trimmed
    }
}
