package com.prayertimes.core

import com.prayertimes.core.parser.AcjuPdfParser
import com.prayertimes.core.parser.EzaniHtmlParser
import com.prayertimes.core.parser.IslamByHtmlParser
import com.prayertimes.core.parser.MuslimByJsonParser
import com.prayertimes.core.parser.ScheduleParseException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.zip.Deflater

class ParsersTest {

    @Test
    fun `ezani parser extracts valid row`() {
        val html = """
            <table><tbody>
            <tr data-date="2027-01-01" class="border-t">
              <th><span>1</span> <span>Fri</span></th>
              <td>05:07</td><td>06:22</td><td>12:15</td><td>15:36</td><td>18:06</td><td>19:21</td>
            </tr>
            </tbody></table>
        """.trimIndent()
        val parsed = EzaniHtmlParser.parse(html, cityId = "colombo", minExpectedRows = 1)
        assertEquals(1, parsed.size)
        assertEquals("05:07", parsed.first().fajr)
        assertEquals("19:21", parsed.first().isha)
    }

    @Test(expected = ScheduleParseException::class)
    fun `ezani parser rejects truncated html`() {
        EzaniHtmlParser.parse("<html><body>broken</body></html>", cityId = "colombo", minExpectedRows = 360)
    }

    @Test
    fun `muslimby parser extracts monthly schedule`() {
        val json = """
            {
              "city": {"name": "Vitebsk"},
              "method": "mwl",
              "days": [
                {
                  "date": "2027-01-01",
                  "times": {
                    "fajr": "07:08",
                    "sunrise": "09:21",
                    "dhuhr": "13:02",
                    "asr": "14:25",
                    "maghrib": "16:43",
                    "isha": "18:50",
                    "midnight": "01:02"
                  }
                }
              ]
            }
        """.trimIndent()
        val parsed = MuslimByJsonParser.parseMonth(json, cityId = "vitebsk", minExpectedDays = 1)
        assertEquals(1, parsed.size)
        assertEquals("07:08", parsed.first().fajr)
        assertEquals("18:50", parsed.first().isha)
    }

    @Test(expected = ScheduleParseException::class)
    fun `muslimby parser rejects malformed json`() {
        MuslimByJsonParser.parseMonth("""{"days":[]}""", cityId = "vitebsk", minExpectedDays = 28)
    }

    @Test
    fun `islamby parser extracts calendar url and rolls year across dec to jan`() {
        val homeHtml = """<a href="https://islam.by/2026-dekabr-vitebsk">На месяц</a>"""
        assertEquals(
            "https://islam.by/2026-dekabr-vitebsk",
            IslamByHtmlParser.extractCalendarUrl(homeHtml),
        )

        val calHtml = """
            <ul class="tabs">
              <li class="tab-link current" data-tab="1">Декабрь</li>
              <li class="tab-link" data-tab="2">Январь</li>
            </ul>
            <div class="tab-id-1 tab-content current">
              <table>
                <tr><th>Дата</th><th>День</th><th>Ф</th><th>В</th><th>З</th><th>А</th><th>М</th><th>И</th></tr>
                <tr><td>31</td><td>Чт</td><td>7:34</td><td>9:24</td><td>13:04</td><td>14:29</td><td>16:41</td><td>18:25</td></tr>
              </table>
            </div>
            <div class="tab-id-2 tab-content">
              <table>
                <tr><th>Дата</th><th>День</th><th>Ф</th><th>В</th><th>З</th><th>А</th><th>М</th><th>И</th></tr>
                <tr><td>1</td><td>Пт</td><td>7:34</td><td>9:24</td><td>13:05</td><td>14:30</td><td>16:42</td><td>18:26</td></tr>
              </table>
            </div>
        """.trimIndent()

        val parsed = IslamByHtmlParser.parse(
            html = calHtml,
            cityId = "vitebsk",
            referenceDate = LocalDate.of(2026, 12, 27),
            minExpectedDays = 2,
        )
        assertEquals(2, parsed.size)
        assertEquals("2026-12-31", parsed[0].dateIso)
        assertEquals("07:34", parsed[0].fajr)
        assertEquals("2027-01-01", parsed[1].dateIso)
        assertEquals("07:34", parsed[1].fajr)
        assertEquals("09:24", parsed[1].sunrise)
        assertEquals("13:05", parsed[1].dhuhr)
        assertEquals("14:30", parsed[1].asr)
        assertEquals("16:42", parsed[1].maghrib)
        assertEquals("18:26", parsed[1].isha)
    }

    @Test(expected = ScheduleParseException::class)
    fun `islamby parser rejects html without tabs`() {
        IslamByHtmlParser.parse("<html></html>", cityId = "vitebsk", referenceDate = LocalDate.of(2026, 12, 27))
    }

    @Test
    fun `acju pdf parser extracts urls and parses both date orders and leap day`() {
        val html = """
            <a href="https://www.acju.lk/wp-content/uploads/2026/10/01.-Colombo-1.pdf">Jan</a>
            <a href="https://www.acju.lk/wp-content/uploads/2026/10/01.-Colombo-6.pdf">Jun</a>
            <a href="https://www.acju.lk/wp-content/uploads/2026/10/02.-Kandy-1.pdf">Kandy</a>
        """.trimIndent()
        val urls = AcjuPdfParser.extractMonthlyPdfUrls(html, "01.-Colombo")
        assertEquals(2, urls.size)
        assertEquals("https://www.acju.lk/wp-content/uploads/2026/10/01.-Colombo-1.pdf", urls[1])
        assertEquals("https://www.acju.lk/wp-content/uploads/2026/10/01.-Colombo-6.pdf", urls[6])

        val pdfContent = """
            BT
            [(1-)20 (Jan)]TJ
            (5:00 AM)Tj (6:22 AM)Tj (12:15 PM)Tj (3:37 PM)Tj (4:29 PM)Tj (6:07 PM)Tj (7:21 PM)Tj
            (29-Feb)Tj
            (5:07 AM)Tj (6:24 AM)Tj (12:25 PM)Tj (3:43 PM)Tj (4:43 PM)Tj (6:24 PM)Tj (7:33 PM)Tj
            (Jun-1)Tj
            (4:30 AM)Tj (5:54 AM)Tj (12:10 PM)Tj (3:35 PM)Tj (4:38 PM)Tj (6:25 PM)Tj (7:40 PM)Tj
            ET
        """.trimIndent().toByteArray(StandardCharsets.ISO_8859_1)

        val deflater = Deflater()
        deflater.setInput(pdfContent)
        deflater.finish()
        val compressedOut = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            compressedOut.write(buf, 0, n)
        }
        deflater.end()

        val fakePdf = ByteArrayOutputStream().apply {
            write("%PDF-1.4\n1 0 obj\n<< /Filter /FlateDecode >>\nstream\n".toByteArray(StandardCharsets.ISO_8859_1))
            write(compressedOut.toByteArray())
            write("\nendstream\nendobj\n".toByteArray(StandardCharsets.ISO_8859_1))
        }.toByteArray()

        val parsed = AcjuPdfParser.parseMonthPdf(
            pdfBytes = fakePdf,
            cityId = "colombo",
            years = listOf(2027, 2028),
            minExpectedDays = 3,
        )
        // 2027 has 2 rows (no Feb 29), 2028 has 3 rows (leap year includes Feb 29)
        assertEquals(5, parsed.size)
        val jan27 = parsed.first { it.dateIso == "2027-01-01" }
        assertEquals("05:00", jan27.fajr)
        assertEquals("06:22", jan27.sunrise)
        assertEquals("12:15", jan27.dhuhr)
        assertEquals("15:37", jan27.asr) // Asr-Shafie, NOT 16:29 Hanafi
        assertEquals("18:07", jan27.maghrib)
        assertEquals("19:21", jan27.isha)

        val jun27 = parsed.first { it.dateIso == "2027-06-01" }
        assertEquals("04:30", jun27.fajr)
        assertEquals("19:40", jun27.isha)
    }

    @Test(expected = ScheduleParseException::class)
    fun `acju pdf parser rejects invalid bytes`() {
        AcjuPdfParser.parseMonthPdf("not a pdf".toByteArray(), "colombo", listOf(2027))
    }
}
