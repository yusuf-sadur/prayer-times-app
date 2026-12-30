package com.prayertimes.core.engine

import com.prayertimes.core.model.HijriDateInfo
import java.time.DateTimeException
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import kotlin.math.floor

object HijriCalendarConverter {

    private val monthNamesEn = arrayOf(
        "",
        "Muharram",
        "Safar",
        "Rabi' al-Awwal",
        "Rabi' al-Thani",
        "Jumada al-Ula",
        "Jumada al-Akhirah",
        "Rajab",
        "Sha'ban",
        "Ramadan",
        "Shawwal",
        "Dhu al-Qi'dah",
        "Dhu al-Hijjah",
    )

    private val monthNamesAr = arrayOf(
        "",
        "محرم",
        "صفر",
        "ربيع الأول",
        "ربيع الثاني",
        "جمادى الأولى",
        "جمادى الآخرة",
        "رجب",
        "شعبان",
        "رمضان",
        "شوال",
        "ذو القعدة",
        "ذو الحجة",
    )

    fun fromGregorian(date: LocalDate): HijriDateInfo {
        return try {
            val hijri = HijrahDate.from(date)
            val year = hijri.get(ChronoField.YEAR)
            val month = hijri.get(ChronoField.MONTH_OF_YEAR)
            val day = hijri.get(ChronoField.DAY_OF_MONTH)
            HijriDateInfo(
                day = day,
                month = month,
                year = year,
                monthNameEn = monthNamesEn[month],
                monthNameAr = monthNamesAr[month],
            )
        } catch (_: DateTimeException) {
            fallbackTabularHijri(date)
        }
    }

    /**
     * Kuwaiti tabular Islamic calendar fallback if a date lies outside the JVM's
     * built-in HijrahChronology (Umm al-Qura) range.
     */
    private fun fallbackTabularHijri(date: LocalDate): HijriDateInfo {
        val jd = date.toEpochDay() + 2440588.0
        val l0 = jd - 1948440.0 + 10632.0
        val n = floor((l0 - 1.0) / 10631.0)
        val l1 = l0 - 10631.0 * n + 354.0
        val j = (floor((10985.0 - l1) / 5316.0)) * (floor((50.0 * l1) / 17719.0)) +
            (floor(l1 / 5670.0)) * (floor((43.0 * l1) / 15238.0))
        val l2 = l1 - (floor((30.0 - j) / 15.0)) * (floor((17719.0 * j) / 50.0)) -
            (floor(j / 16.0)) * (floor((15238.0 * j) / 43.0)) + 29.0
        val month = floor((24.0 * l2) / 709.0).toInt().coerceIn(1, 12)
        val day = (l2 - floor((709.0 * month) / 24.0)).toInt().coerceIn(1, 30)
        val year = (30.0 * n + j - 30.0).toInt()
        return HijriDateInfo(
            day = day,
            month = month,
            year = year,
            monthNameEn = monthNamesEn[month],
            monthNameAr = monthNamesAr[month],
        )
    }
}
