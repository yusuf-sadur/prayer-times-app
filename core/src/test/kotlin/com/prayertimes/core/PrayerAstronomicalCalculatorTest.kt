package com.prayertimes.core

import com.prayertimes.core.engine.PrayerAstronomicalCalculator
import com.prayertimes.core.model.CalculationMethod
import com.prayertimes.core.model.PrayerType
import com.prayertimes.core.model.SupportedCities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

class PrayerAstronomicalCalculatorTest {

    @Test
    fun `all preset worldwide cities produce strictly ordered times`() {
        val date = LocalDate.of(2026, 6, 21)
        for (city in SupportedCities.all) {
            val day = PrayerAstronomicalCalculator.calculateDay(city, date)
            val fajr = day.timeFor(PrayerType.FAJR)
            val sunrise = day.timeFor(PrayerType.SUNRISE)
            val dhuhr = day.timeFor(PrayerType.DHUHR)
            val asr = day.timeFor(PrayerType.ASR)
            val maghrib = day.timeFor(PrayerType.MAGHRIB)
            val isha = day.timeFor(PrayerType.ISHA)

            assertTrue("${city.id} Fajr < Sunrise: $fajr vs $sunrise", fajr.isBefore(sunrise))
            assertTrue("${city.id} Sunrise < Dhuhr: $sunrise vs $dhuhr", sunrise.isBefore(dhuhr))
            assertTrue("${city.id} Dhuhr < Asr: $dhuhr vs $asr", dhuhr.isBefore(asr))
            assertTrue("${city.id} Asr < Maghrib: $asr vs $maghrib", asr.isBefore(maghrib))
            // Isha may wrap past midnight in extreme northern summer; skip strict same-day check if after 23:59
            if (isha.isAfter(LocalTime.of(12, 0))) {
                assertTrue("${city.id} Maghrib < Isha: $maghrib vs $isha", maghrib.isBefore(isha))
            }
        }
    }

    @Test
    fun `makkah uses umm al qura 90 minute isha interval`() {
        val makkah = SupportedCities.byId("makkah")
        val day = PrayerAstronomicalCalculator.calculateDay(makkah, LocalDate.of(2026, 12, 30))
        val maghrib = day.timeFor(PrayerType.MAGHRIB)
        val isha = day.timeFor(PrayerType.ISHA)
        val diffMin = Duration.between(maghrib, isha).toMinutes()
        assertEquals(90L, diffMin)
    }

    @Test
    fun `auto detect preserves official sources for Sri Lanka and Belarus`() {
        val lk = SupportedCities.forAutoDetectedLocation(
            cityName = "Kandy",
            countryName = "Sri Lanka",
            countryCode = "LK",
            latitude = 7.2906,
            longitude = 80.6337,
            zoneId = "Asia/Colombo",
        )
        assertEquals(SupportedCities.COLOMBO.id, lk.id)

        val by = SupportedCities.forAutoDetectedLocation(
            cityName = "Minsk",
            countryName = "Belarus",
            countryCode = "BY",
            latitude = 53.9006,
            longitude = 27.5590,
            zoneId = "Europe/Minsk",
        )
        assertEquals(SupportedCities.VITEBSK.id, by.id)

        val jp = SupportedCities.forAutoDetectedLocation(
            cityName = "Osaka",
            countryName = "Japan",
            countryCode = "JP",
            latitude = 34.6937,
            longitude = 135.5023,
            zoneId = "Asia/Tokyo",
        )
        assertEquals(SupportedCities.AUTO_CITY_ID, jp.id)
        assertEquals(CalculationMethod.MWL.id, jp.calculationMethodId)
    }
}
