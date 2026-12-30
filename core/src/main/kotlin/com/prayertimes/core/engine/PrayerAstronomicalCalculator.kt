package com.prayertimes.core.engine

import com.prayertimes.core.model.CalculationMethod
import com.prayertimes.core.model.CityConfig
import com.prayertimes.core.model.DailyPrayerTimes
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure-Kotlin, zero-dependency astronomical prayer time calculator based on
 * NOAA / Jean Meeus solar position equations (same core math used by Adhan,
 * PrayTimes, and national Islamic authorities worldwide).
 *
 * Sri Lanka (`ACJU_PDF`) and Belarus (`ISLAM_BY_HTML`) continue using their
 * exact official bundled & synced schedules.
 */
object PrayerAstronomicalCalculator {

    private const val SUNRISE_SUNSET_ZENITH_ANGLE = 0.833 // refraction + solar radius

    fun generateRange(
        city: CityConfig,
        start: LocalDate,
        end: LocalDate,
    ): List<DailyPrayerTimes> {
        val result = ArrayList<DailyPrayerTimes>()
        var date = start
        while (!date.isAfter(end)) {
            result.add(calculateDay(city, date))
            date = date.plusDays(1)
        }
        return result
    }

    fun calculateDay(
        city: CityConfig,
        date: LocalDate,
        method: CalculationMethod = city.asrSafeMethod(),
    ): DailyPrayerTimes {
        val zoneId = runCatching { ZoneId.of(city.zoneId) }.getOrElse { ZoneId.of("UTC") }
        val tzOffsetHours = zoneId.rules.getOffset(date.atStartOfDay(zoneId).toInstant())
            .totalSeconds / 3600.0

        val jd = julianDate(date.year, date.monthValue, date.dayOfMonth) - city.longitude / (15.0 * 24.0)

        val dhuhrBase = computeMidDay(jd, tzOffsetHours, city.longitude)
        val sunriseHours = computeTime(jd, city.latitude, city.longitude, tzOffsetHours, SUNRISE_SUNSET_ZENITH_ANGLE, rising = true)
        val sunsetHours = computeTime(jd, city.latitude, city.longitude, tzOffsetHours, SUNRISE_SUNSET_ZENITH_ANGLE, rising = false)

        val fajrHours = computeTime(jd, city.latitude, city.longitude, tzOffsetHours, method.fajrAngle, rising = true)
            .let { if (it.isNaN()) safeHighLatFajr(sunriseHours, sunsetHours, method.fajrAngle) else it }

        val asrHours = computeAsr(jd, city.latitude, city.longitude, tzOffsetHours, method.hanafiAsr)

        val ishaHours = if (method.ishaIntervalMinutes != null) {
            sunsetHours + method.ishaIntervalMinutes / 60.0
        } else {
            val angle = method.ishaAngle ?: 17.0
            computeTime(jd, city.latitude, city.longitude, tzOffsetHours, angle, rising = false)
                .let { if (it.isNaN()) safeHighLatIsha(sunriseHours, sunsetHours, angle) else it }
        }

        // Apply slight safety/high-latitude sanity checks for extreme northern/southern latitudes
        val nightDuration = fixHour(sunriseHours + 24.0 - sunsetHours)
        val maxFajrPortion = (method.fajrAngle / 60.0) * nightDuration
        val finalFajr = if (fajrHours.isNaN() || fixHour(sunriseHours - fajrHours) > maxFajrPortion + 2.5) {
            sunriseHours - maxFajrPortion
        } else {
            fajrHours
        }
        val finalIsha = if (method.ishaIntervalMinutes != null) {
            ishaHours
        } else {
            val angle = method.ishaAngle ?: 17.0
            val maxIshaPortion = (angle / 60.0) * nightDuration
            if (ishaHours.isNaN() || fixHour(ishaHours - sunsetHours) > maxIshaPortion + 2.5) {
                sunsetHours + maxIshaPortion
            } else {
                ishaHours
            }
        }

        val dhuhrAdjusted = dhuhrBase + method.dhuhrOffsetMinutes / 60.0

        return DailyPrayerTimes(
            cityId = city.id,
            dateIso = date.toString(),
            fajr = formatHours(finalFajr),
            sunrise = formatHours(sunriseHours),
            dhuhr = formatHours(dhuhrAdjusted),
            asr = formatHours(asrHours),
            maghrib = formatHours(sunsetHours),
            isha = formatHours(finalIsha),
        )
    }

    private fun safeHighLatFajr(sunrise: Double, sunset: Double, fajrAngle: Double): Double {
        val night = fixHour(sunrise + 24.0 - sunset)
        return sunrise - (fajrAngle / 60.0) * night
    }

    private fun safeHighLatIsha(sunrise: Double, sunset: Double, ishaAngle: Double): Double {
        val night = fixHour(sunrise + 24.0 - sunset)
        return sunset + (ishaAngle / 60.0) * night
    }

    private fun computeMidDay(jd: Double, tzOffset: Double, longitude: Double): Double {
        val eqTime = sunPosition(jd + 0.5).second
        return fixHour(12.0 + tzOffset - longitude / 15.0 - eqTime)
    }

    private fun computeTime(
        jd: Double,
        lat: Double,
        lon: Double,
        tzOffset: Double,
        angleDeg: Double,
        rising: Boolean,
    ): Double {
        val approxOffset = if (rising) 0.25 else 0.75
        val (decl, eqTime) = sunPosition(jd + approxOffset)
        val midDay = fixHour(12.0 + tzOffset - lon / 15.0 - eqTime)

        val latRad = Math.toRadians(lat)
        val declRad = Math.toRadians(decl)
        val num = -sin(Math.toRadians(angleDeg)) - sin(latRad) * sin(declRad)
        val den = cos(latRad) * cos(declRad)
        if (abs(den) < 1e-10) return Double.NaN
        val cosH = num / den
        if (cosH < -1.0 || cosH > 1.0) return Double.NaN
        val t = Math.toDegrees(acos(cosH)) / 15.0
        return midDay + if (rising) -t else t
    }

    private fun computeAsr(
        jd: Double,
        lat: Double,
        lon: Double,
        tzOffset: Double,
        hanafi: Boolean,
    ): Double {
        val (decl, eqTime) = sunPosition(jd + 0.54)
        val midDay = fixHour(12.0 + tzOffset - lon / 15.0 - eqTime)
        val factor = if (hanafi) 2.0 else 1.0
        val angle = -Math.toDegrees(atan(1.0 / (factor + tan(Math.toRadians(abs(lat - decl))))))
        val latRad = Math.toRadians(lat)
        val declRad = Math.toRadians(decl)
        val num = -sin(Math.toRadians(angle)) - sin(latRad) * sin(declRad)
        val den = cos(latRad) * cos(declRad)
        if (abs(den) < 1e-10) return midDay + 3.5
        val cosH = (num / den).coerceIn(-1.0, 1.0)
        val t = Math.toDegrees(acos(cosH)) / 15.0
        return midDay + t
    }

    /**
     * Returns Pair(declinationDegrees, equationOfTimeHours) using NOAA/Meeus equations.
     */
    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sin(Math.toRadians(g)) + 0.020 * sin(Math.toRadians(2 * g)))

        val e = 23.439 - 0.00000036 * d
        val ra = Math.toDegrees(
            atan2(
                cos(Math.toRadians(e)) * sin(Math.toRadians(l)),
                cos(Math.toRadians(l)),
            ),
        ) / 15.0
        val eqTime = q / 15.0 - fixHour(ra)
        val decl = Math.toDegrees(asin(sin(Math.toRadians(e)) * sin(Math.toRadians(l))))
        return decl to eqTime
    }

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun fixAngle(a: Double): Double {
        var res = a % 360.0
        if (res < 0) res += 360.0
        return res
    }

    private fun fixHour(h: Double): Double {
        var res = h % 24.0
        if (res < 0) res += 24.0
        return res
    }

    private fun formatHours(rawHours: Double): String {
        val totalMinutes = (fixHour(rawHours) * 60.0).roundToInt() % (24 * 60)
        val hh = totalMinutes / 60
        val mm = totalMinutes % 60
        return "%02d:%02d".format(hh, mm)
    }

    private fun CityConfig.asrSafeMethod(): CalculationMethod =
        CalculationMethod.byId(calculationMethodId)
            ?: CalculationMethod.forCountryCode(countryCode)
}
