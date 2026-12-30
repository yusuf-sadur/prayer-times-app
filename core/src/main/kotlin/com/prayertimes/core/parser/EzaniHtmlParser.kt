package com.prayertimes.core.parser

import com.prayertimes.core.model.DailyPrayerTimes
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Parses static HTML monthly tables from https://ezani.app/en/prayer-times/{slug}/{year}.
 *
 * Each day row has the form:
 *   <tr data-date="YYYY-MM-DD" ...>
 *     <th>...</th>
 *     <td>HH:mm</td> (Fajr)
 *     <td>HH:mm</td> (Sunrise)
 *     <td>HH:mm</td> (Dhuhr)
 *     <td>HH:mm</td> (Asr)
 *     <td>HH:mm</td> (Maghrib)
 *     <td>HH:mm</td> (Isha)
 *   </tr>
 */
object EzaniHtmlParser {

    private val rowRegex = Regex(
        pattern = """<tr[^>]*data-date="(\d{4}-\d{2}-\d{2})"[^>]*>(.*?)</tr>""",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private val tdRegex = Regex(
        pattern = """<td[^>]*>(.*?)</td>""",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val hhMmRegex = Regex("""^\d{2}:\d{2}$""")

    fun parse(
        html: String,
        cityId: String,
        minExpectedRows: Int = 360,
    ): List<DailyPrayerTimes> {
        val matches = rowRegex.findAll(html).toList()
        if (matches.size < minExpectedRows) {
            throw ScheduleParseException(
                "ezani.app HTML for $cityId returned ${matches.size} day rows (expected >= $minExpectedRows)",
            )
        }

        val results = LinkedHashMap<String, DailyPrayerTimes>(matches.size)
        for (match in matches) {
            val dateIso = match.groupValues[1]
            validateIsoDate(dateIso, cityId)

            val cellHtml = match.groupValues[2]
            val cells = tdRegex.findAll(cellHtml)
                .map { htmlTagRegex.replace(it.groupValues[1], "").trim() }
                .toList()

            if (cells.size != 6) {
                throw ScheduleParseException(
                    "ezani.app HTML for $cityId $dateIso had ${cells.size} time cells (expected 6)",
                )
            }

            val times = cells.map { validateTime(it, cityId, dateIso) }
            results[dateIso] = DailyPrayerTimes(
                cityId = cityId,
                dateIso = dateIso,
                fajr = times[0],
                sunrise = times[1],
                dhuhr = times[2],
                asr = times[3],
                maghrib = times[4],
                isha = times[5],
            )
        }

        return results.values.sortedBy { it.dateIso }
    }

    private fun validateIsoDate(dateIso: String, cityId: String) {
        try {
            LocalDate.parse(dateIso, DateTimeFormatter.ISO_LOCAL_DATE)
        } catch (e: Exception) {
            throw ScheduleParseException("Invalid date '$dateIso' for $cityId", e)
        }
    }

    private fun validateTime(raw: String, cityId: String, dateIso: String): String {
        if (!hhMmRegex.matches(raw)) {
            throw ScheduleParseException("Invalid time '$raw' for $cityId on $dateIso")
        }
        try {
            LocalTime.parse(raw, DailyPrayerTimes.HH_MM)
        } catch (e: Exception) {
            throw ScheduleParseException("Out-of-range time '$raw' for $cityId on $dateIso", e)
        }
        return raw
    }
}
