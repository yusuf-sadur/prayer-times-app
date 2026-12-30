package com.prayertimes.core.parser

import com.prayertimes.core.model.DailyPrayerTimes
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.Locale

/**
 * Parses official prayer schedule HTML pages from https://islam.by/ ("Ислам в Беларуси").
 *
 * The calendar page contains rolling monthly tabs:
 *   <li class="tab-link ..." data-tab="1">Декабрь</li>
 *   <div class="tab-id-1 tab-content ...">
 *     <table>
 *       <tr><th>Дата</th>...</tr>
 *       <tr><td>1</td><td>Вт</td><td>7:12</td><td>9:01</td><td>12:51</td><td>14:22</td><td>16:36</td><td>18:19</td></tr>
 *     </table>
 *   </div>
 */
object IslamByHtmlParser {

    private val russianMonths = mapOf(
        "январь" to 1,
        "февраль" to 2,
        "март" to 3,
        "апрель" to 4,
        "май" to 5,
        "июнь" to 6,
        "июль" to 7,
        "август" to 8,
        "сентябрь" to 9,
        "октябрь" to 10,
        "ноябрь" to 11,
        "декабрь" to 12,
    )

    private val calendarLinkRegex = Regex(
        pattern = """href="(https?://islam\.by/[^"]+)"[^>]*>\s*На\s+месяц\s*<""",
        options = setOf(RegexOption.IGNORE_CASE),
    )

    private val tabHeaderRegex = Regex(
        pattern = """<li[^>]*data-tab="(\d+)"[^>]*>(.*?)</li>""",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private val rowRegex = Regex(
        pattern = """<tr[^>]*>(.*?)</tr>""",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private val tdRegex = Regex(
        pattern = """<td[^>]*>(.*?)</td>""",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private val tagRegex = Regex("""<[^>]+>""")
    private val timeRegex = Regex("""^(\d{1,2}):(\d{2})$""")

    fun extractCalendarUrl(homeHtml: String): String? =
        calendarLinkRegex.find(homeHtml)?.groupValues?.getOrNull(1)

    fun parse(
        html: String,
        cityId: String,
        referenceDate: LocalDate,
        minExpectedDays: Int = 28,
    ): List<DailyPrayerTimes> {
        val tabs = tabHeaderRegex.findAll(html).mapNotNull { m ->
            val tabId = m.groupValues[1]
            val label = tagRegex.replace(m.groupValues[2], "").trim().lowercase(Locale.ROOT)
            val month = russianMonths[label] ?: return@mapNotNull null
            tabId to month
        }.toList()

        if (tabs.isEmpty()) {
            throw ScheduleParseException("islam.by HTML for $cityId contained no month tabs")
        }

        val results = LinkedHashMap<String, DailyPrayerTimes>()
        var currentYear = inferStartingYear(referenceDate, tabs.first().second)
        var prevMonth: Int? = null

        for ((tabId, month) in tabs) {
            if (prevMonth != null && month < prevMonth) {
                currentYear++
            }
            prevMonth = month

            val divMarker = Regex("""class="[^"]*\btab-id-$tabId\b[^"]*"[^>]*>""", RegexOption.IGNORE_CASE)
                .find(html) ?: continue
            val tableStart = html.indexOf("<table", startIndex = divMarker.range.last, ignoreCase = true)
            if (tableStart == -1) continue
            val tableEnd = html.indexOf("</table>", startIndex = tableStart, ignoreCase = true)
            if (tableEnd == -1) continue

            val tableHtml = html.substring(tableStart, tableEnd)
            val ym = YearMonth.of(currentYear, month)

            for (rowMatch in rowRegex.findAll(tableHtml)) {
                val cells = tdRegex.findAll(rowMatch.groupValues[1])
                    .map { tagRegex.replace(it.groupValues[1], "").trim() }
                    .toList()
                if (cells.size != 8) continue

                val day = cells[0].toIntOrNull() ?: continue
                if (day !in 1..ym.lengthOfMonth()) continue

                val date = LocalDate.of(currentYear, month, day)
                val dateIso = date.toString()
                val times = (2..7).map { normalizeTime(cells[it], cityId, dateIso) }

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
        }

        if (results.size < minExpectedDays) {
            throw ScheduleParseException(
                "islam.by HTML for $cityId returned ${results.size} valid days (expected >= $minExpectedDays)",
            )
        }

        return results.values.sortedBy { it.dateIso }
    }

    private fun inferStartingYear(referenceDate: LocalDate, firstTabMonth: Int): Int {
        // Handle late-Dec/early-Jan boundary cleanly
        return when {
            referenceDate.monthValue == 1 && firstTabMonth == 12 -> referenceDate.year - 1
            referenceDate.monthValue == 12 && firstTabMonth == 1 -> referenceDate.year + 1
            else -> referenceDate.year
        }
    }

    private fun normalizeTime(raw: String, cityId: String, dateIso: String): String {
        val m = timeRegex.matchEntire(raw.trim())
            ?: throw ScheduleParseException("Invalid islam.by time '$raw' for $cityId on $dateIso")
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        val formatted = String.format(Locale.US, "%02d:%02d", h, min)
        try {
            LocalTime.parse(formatted, DailyPrayerTimes.HH_MM)
        } catch (e: Exception) {
            throw ScheduleParseException("Out-of-range islam.by time '$raw' for $cityId on $dateIso", e)
        }
        return formatted
    }
}
