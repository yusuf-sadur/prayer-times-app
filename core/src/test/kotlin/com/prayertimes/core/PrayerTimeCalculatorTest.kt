package com.prayertimes.core

import com.prayertimes.core.engine.PrayerTimeCalculator
import com.prayertimes.core.model.DailyPrayerTimes
import com.prayertimes.core.model.PrayerType
import com.prayertimes.core.model.SupportedCities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class PrayerTimeCalculatorTest {

    private val colomboZone = ZoneId.of("Asia/Colombo")
    private val minskZone = ZoneId.of("Europe/Minsk")

    private val colomboJan1 = DailyPrayerTimes(
        cityId = "colombo",
        dateIso = "2027-01-01",
        fajr = "05:07",
        sunrise = "06:22",
        dhuhr = "12:15",
        asr = "15:36",
        maghrib = "18:06",
        isha = "19:21",
    )

    private val colomboJan2 = DailyPrayerTimes(
        cityId = "colombo",
        dateIso = "2027-01-02",
        fajr = "05:08",
        sunrise = "06:22",
        dhuhr = "12:15",
        asr = "15:36",
        maghrib = "18:06",
        isha = "19:21",
    )

    private val colomboDec31 = DailyPrayerTimes(
        cityId = "colombo",
        dateIso = "2026-12-31",
        fajr = "05:07",
        sunrise = "06:22",
        dhuhr = "12:14",
        asr = "15:35",
        maghrib = "18:05",
        isha = "19:20",
    )

    @Test
    fun `colombo midday computes dhuhr active and asr next`() {
        val now = LocalDate.of(2027, 1, 1).atTime(LocalTime.of(13, 30)).atZone(colomboZone).toInstant()
        val state = PrayerTimeCalculator.computeWindow(
            now = now,
            city = SupportedCities.COLOMBO,
            yesterday = colomboDec31,
            today = colomboJan1,
            tomorrow = colomboJan2,
        )
        assertEquals(PrayerType.DHUHR, state.currentPrayer)
        assertEquals(PrayerType.ASR, state.nextPrayer)
        assertEquals(Duration.ofMinutes(126), state.remaining)
        assertTrue(state.progressFraction in 0.35f..0.40f)
    }

    @Test
    fun `colombo before fajr uses yesterday isha`() {
        val now = LocalDate.of(2027, 1, 1).atTime(LocalTime.of(4, 7)).atZone(colomboZone).toInstant()
        val state = PrayerTimeCalculator.computeWindow(
            now = now,
            city = SupportedCities.COLOMBO,
            yesterday = colomboDec31,
            today = colomboJan1,
            tomorrow = colomboJan2,
        )
        assertEquals(PrayerType.ISHA, state.currentPrayer)
        assertEquals(PrayerType.FAJR, state.nextPrayer)
        assertEquals(Duration.ofHours(1), state.remaining)
    }

    @Test
    fun `colombo after isha targets tomorrow fajr`() {
        val now = LocalDate.of(2027, 1, 1).atTime(LocalTime.of(22, 0)).atZone(colomboZone).toInstant()
        val state = PrayerTimeCalculator.computeWindow(
            now = now,
            city = SupportedCities.COLOMBO,
            yesterday = colomboDec31,
            today = colomboJan1,
            tomorrow = colomboJan2,
        )
        assertEquals(PrayerType.ISHA, state.currentPrayer)
        assertEquals(PrayerType.FAJR, state.nextPrayer)
        assertEquals(Duration.ofMinutes(7 * 60 + 8), state.remaining)
    }

    @Test
    fun `vitebsk summer midnight wrapping isha resolves cleanly`() {
        val jun14 = DailyPrayerTimes(
            cityId = "vitebsk",
            dateIso = "2027-06-14",
            fajr = "01:00",
            sunrise = "04:14",
            dhuhr = "13:00",
            asr = "17:30",
            maghrib = "21:44",
            isha = "01:00",
        )
        val jun15 = DailyPrayerTimes(
            cityId = "vitebsk",
            dateIso = "2027-06-15",
            fajr = "01:00",
            sunrise = "04:14",
            dhuhr = "13:00",
            asr = "17:30",
            maghrib = "21:45",
            isha = "01:00",
        )
        val jun16 = DailyPrayerTimes(
            cityId = "vitebsk",
            dateIso = "2027-06-16",
            fajr = "01:00",
            sunrise = "04:14",
            dhuhr = "13:00",
            asr = "17:30",
            maghrib = "21:46",
            isha = "01:00",
        )

        // 23:30 on June 15 -> after Maghrib (21:45), waiting for midnight-wrapped Isha/Fajr (01:00 June 16)
        val lateNight = LocalDate.of(2027, 6, 15).atTime(23, 30).atZone(minskZone).toInstant()
        val s1 = PrayerTimeCalculator.computeWindow(lateNight, SupportedCities.VITEBSK, jun14, jun15, jun16)
        assertEquals(PrayerType.MAGHRIB, s1.currentPrayer)
        assertEquals(Duration.ofMinutes(90), s1.remaining)

        // 00:30 on June 15 -> still in June 14's Maghrib window, waiting for 01:00
        val afterMidnight = LocalDate.of(2027, 6, 15).atTime(0, 30).atZone(minskZone).toInstant()
        val s2 = PrayerTimeCalculator.computeWindow(afterMidnight, SupportedCities.VITEBSK, jun14, jun15, jun16)
        assertEquals(PrayerType.MAGHRIB, s2.currentPrayer)
        assertEquals(Duration.ofMinutes(30), s2.remaining)

        // 01:01 on June 15 -> Fajr supersedes yesterday's Isha at exact 01:00 instant, next is Sunrise
        val justAfterFajr = LocalDate.of(2027, 6, 15).atTime(1, 1).atZone(minskZone).toInstant()
        val s3 = PrayerTimeCalculator.computeWindow(justAfterFajr, SupportedCities.VITEBSK, jun14, jun15, jun16)
        assertEquals(PrayerType.FAJR, s3.currentPrayer)
        assertEquals(PrayerType.SUNRISE, s3.nextPrayer)
    }

    @Test
    fun `next refresh instant chooses midnight before tomorrow fajr`() {
        val now = LocalDate.of(2027, 1, 1).atTime(23, 0).atZone(colomboZone).toInstant()
        val next = PrayerTimeCalculator.computeNextRefreshInstant(
            now = now,
            city = SupportedCities.COLOMBO,
            yesterday = colomboDec31,
            today = colomboJan1,
            tomorrow = colomboJan2,
        )
        val expectedMidnight = LocalDate.of(2027, 1, 2).atStartOfDay(colomboZone).toInstant()
        assertEquals(expectedMidnight, next)
    }

    @Test
    fun `timezone difference resolves same utc instant independently`() {
        // 2027-01-01T09:00:00Z -> 14:30 in Colombo (+05:30), 12:00 in Vitebsk (+03:00)
        val utcInstant = Instant.parse("2027-01-01T09:00:00Z")
        assertEquals("14:30", PrayerTimeCalculator.formatInstant(utcInstant, SupportedCities.COLOMBO.zoneId, true))
        assertEquals("12:00", PrayerTimeCalculator.formatInstant(utcInstant, SupportedCities.VITEBSK.zoneId, true))
    }

    @Test
    fun `format countdown produces tabular hh mm ss`() {
        assertEquals("02:05:09", PrayerTimeCalculator.formatCountdown(Duration.ofSeconds(2 * 3600 + 5 * 60 + 9)))
        assertEquals("00:00:00", PrayerTimeCalculator.formatCountdown(Duration.ofSeconds(-5)))
    }
}
