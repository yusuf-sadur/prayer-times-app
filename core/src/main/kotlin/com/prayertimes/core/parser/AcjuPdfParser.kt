package com.prayertimes.core.parser

import com.prayertimes.core.model.DailyPrayerTimes
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.Inflater

/**
 * Zero-dependency parser for official All Ceylon Jamiyyathul Ulama (ACJU)
 * Zone 01 (Colombo, Gampaha, Kalutara Districts) monthly PDF schedules:
 *   https://www.acju.lk/prayer-times/
 *   https://www.acju.lk/wp-content/uploads/2026/10/01.-Colombo-{1..12}.pdf
 *
 * ACJU PDFs store table cells as plain ASCII strings inside FlateDecode streams
 * using standard PDF text operators (`(...)Tj` and `[...]TJ`).
 *
 * Columns per row: Date, Fajr, Sunrise, Luhr, Asr-Shafie, Asr-Hanafi, Magrib, Isha.
 * This parser uses **Asr-Shafie** (standard ACJU/Sri Lanka prayer time) and normalizes
 * all 6 times from 12-hour `AM/PM` format to canonical 24-hour `HH:mm`.
 */
object AcjuPdfParser {

    private val monthMap = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4,
        "may" to 5, "jun" to 6, "jul" to 7, "aug" to 8,
        "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
    )

    private val dateDayMonthRegex = Regex("""^(\d{1,2})-([A-Za-z]{3})$""")
    private val dateMonthDayRegex = Regex("""^([A-Za-z]{3})-(\d{1,2})$""")
    private val time12Regex = Regex("""^(\d{1,2}):(\d{2})\s*([AP]M)$""", RegexOption.IGNORE_CASE)
    private val textOpRegex = Regex("""\[(.*?)]\s*TJ|\(([^)]*)\)\s*Tj""", RegexOption.DOT_MATCHES_ALL)
    private val parenStringRegex = Regex("""\(([^)]*)\)""")
    private val twelveHourFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    fun extractMonthlyPdfUrls(
        pageHtml: String,
        slugPrefix: String = "01.-Colombo",
    ): Map<Int, String> {
        val escaped = Regex.escape(slugPrefix)
        val regex = Regex("""https?://[^"'\s<>]+/$escaped-(\d{1,2})\.pdf""", RegexOption.IGNORE_CASE)
        val urls = LinkedHashMap<Int, String>()
        for (match in regex.findAll(pageHtml)) {
            val month = match.groupValues[1].toIntOrNull() ?: continue
            if (month in 1..12 && month !in urls) {
                urls[month] = match.value
            }
        }
        return urls
    }

    fun parseMonthPdf(
        pdfBytes: ByteArray,
        cityId: String,
        years: List<Int>,
        minExpectedDays: Int = 28,
    ): List<DailyPrayerTimes> {
        val tokens = extractTextTokens(pdfBytes)
        val perpetualRows = LinkedHashMap<Pair<Int, Int>, List<String>>()

        var i = 0
        while (i < tokens.size) {
            val tok = tokens[i]
            val parsedDate = parseDayMonth(tok)
            if (parsedDate != null && i + 7 < tokens.size) {
                val timeTokens = (1..7).map { tokens[i + it] }
                if (timeTokens.all { time12Regex.matches(it) }) {
                    // Columns: Fajr(0), Sunrise(1), Luhr(2), Asr-Shafie(3), Asr-Hanafi(4), Magrib(5), Isha(6)
                    val sixTimes = listOf(
                        to24Hour(timeTokens[0], cityId, tok),
                        to24Hour(timeTokens[1], cityId, tok),
                        to24Hour(timeTokens[2], cityId, tok),
                        to24Hour(timeTokens[3], cityId, tok), // Asr-Shafie
                        to24Hour(timeTokens[5], cityId, tok), // Maghrib
                        to24Hour(timeTokens[6], cityId, tok), // Isha
                    )
                    perpetualRows[parsedDate] = sixTimes
                    i += 8
                    continue
                }
            }
            i++
        }

        if (perpetualRows.size < minExpectedDays) {
            throw ScheduleParseException(
                "ACJU PDF for $cityId yielded ${perpetualRows.size} valid days (expected >= $minExpectedDays)",
            )
        }

        val expanded = ArrayList<DailyPrayerTimes>(perpetualRows.size * years.size)
        for (year in years) {
            for ((md, times) in perpetualRows) {
                val (month, day) = md
                val maxDay = YearMonth.of(year, month).lengthOfMonth()
                if (day > maxDay) continue
                expanded.add(
                    DailyPrayerTimes(
                        cityId = cityId,
                        dateIso = LocalDate.of(year, month, day).toString(),
                        fajr = times[0],
                        sunrise = times[1],
                        dhuhr = times[2],
                        asr = times[3],
                        maghrib = times[4],
                        isha = times[5],
                    ),
                )
            }
        }
        return expanded.sortedBy { it.dateIso }
    }

    private fun parseDayMonth(token: String): Pair<Int, Int>? {
        dateDayMonthRegex.matchEntire(token)?.let { m ->
            val day = m.groupValues[1].toIntOrNull() ?: return null
            val month = monthMap[m.groupValues[2].lowercase(Locale.ROOT)] ?: return null
            if (day in 1..31) return month to day
        }
        dateMonthDayRegex.matchEntire(token)?.let { m ->
            val month = monthMap[m.groupValues[1].lowercase(Locale.ROOT)] ?: return null
            val day = m.groupValues[2].toIntOrNull() ?: return null
            if (day in 1..31) return month to day
        }
        return null
    }

    private fun to24Hour(raw: String, cityId: String, dateToken: String): String {
        val m = time12Regex.matchEntire(raw.trim())
            ?: throw ScheduleParseException("Invalid ACJU time '$raw' for $cityId ($dateToken)")
        val normalized = "${m.groupValues[1]}:${m.groupValues[2]} ${m.groupValues[3].uppercase(Locale.US)}"
        return try {
            LocalTime.parse(normalized, twelveHourFormatter).format(DailyPrayerTimes.HH_MM)
        } catch (e: Exception) {
            throw ScheduleParseException("Failed parsing ACJU time '$raw' for $cityId ($dateToken)", e)
        }
    }

    private fun extractTextTokens(pdfBytes: ByteArray): List<String> {
        val tokens = mutableListOf<String>()
        val streamMarker = "stream".toByteArray(StandardCharsets.ISO_8859_1)
        val endMarker = "endstream".toByteArray(StandardCharsets.ISO_8859_1)
        var pos = 0

        while (pos < pdfBytes.size) {
            val start = indexOf(pdfBytes, streamMarker, pos)
            if (start == -1) break
            var dataStart = start + streamMarker.size
            // Skip EOL after `stream`
            if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\r'.code.toByte()) dataStart++
            if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\n'.code.toByte()) dataStart++

            val end = indexOf(pdfBytes, endMarker, dataStart)
            if (end == -1) break
            var dataEnd = end
            while (dataEnd > dataStart && (pdfBytes[dataEnd - 1] == '\n'.code.toByte() || pdfBytes[dataEnd - 1] == '\r'.code.toByte())) {
                dataEnd--
            }

            val inflated = tryInflate(pdfBytes, dataStart, dataEnd - dataStart)
            if (inflated != null) {
                val text = String(inflated, StandardCharsets.ISO_8859_1)
                if (text.contains("FAJR") || text.contains("AM") || text.contains("PM")) {
                    for (match in textOpRegex.findAll(text)) {
                        val value = if (match.groupValues[1].isNotEmpty() || match.value.trimStart().startsWith("[")) {
                            parenStringRegex.findAll(match.groupValues[1])
                                .joinToString("") { it.groupValues[1] }
                        } else {
                            match.groupValues[2]
                        }.trim()
                        if (value.isNotEmpty()) {
                            tokens.add(value)
                        }
                    }
                }
            }
            pos = end + endMarker.size
        }
        return tokens
    }

    private fun tryInflate(bytes: ByteArray, offset: Int, length: Int): ByteArray? {
        if (length <= 0) return null
        val inflater = Inflater()
        return try {
            inflater.setInput(bytes, offset, length)
            val out = ByteArrayOutputStream(length * 2)
            val buffer = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    out.write(buffer, 0, count)
                }
            }
            if (out.size() > 0) out.toByteArray() else null
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    private fun indexOf(haystack: ByteArray, needle: ByteArray, fromIndex: Int): Int {
        outer@ for (i in fromIndex..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
