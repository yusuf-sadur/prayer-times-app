package com.prayertimes.core.engine

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class QiblahInfo(
    val bearingDeg: Double,
    val distanceKm: Double,
    val cardinal: String,
    val isAtKaaba: Boolean,
) {
    val roundedBearingDeg: Int
        get() = ((bearingDeg.roundToInt()) % 360 + 360) % 360
}

/**
 * Pure-Kotlin spherical trigonometry calculator for the exact true-north Qiblah
 * bearing (great-circle forward azimuth) and distance to the Holy Kaaba.
 */
object QiblahCalculator {
    const val KAABA_LATITUDE = 21.422487
    const val KAABA_LONGITUDE = 39.826206
    private const val EARTH_RADIUS_KM = 6371.0088
    private const val AT_KAABA_THRESHOLD_KM = 0.05

    private val cardinals16 = arrayOf(
        "N", "NNE", "NE", "ENE",
        "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW",
        "W", "WNW", "NW", "NNW",
    )

    fun calculate(latitudeDeg: Double, longitudeDeg: Double): QiblahInfo {
        val distanceKm = distanceToKaabaKm(latitudeDeg, longitudeDeg)
        val isAtKaaba = distanceKm < AT_KAABA_THRESHOLD_KM
        val bearing = if (isAtKaaba) 0.0 else initialBearingDeg(latitudeDeg, longitudeDeg)
        return QiblahInfo(
            bearingDeg = bearing,
            distanceKm = distanceKm,
            cardinal = cardinalDirection(bearing),
            isAtKaaba = isAtKaaba,
        )
    }

    /**
     * Exact great-circle forward azimuth from (`lat`, `lon`) to the Kaaba in degrees `[0, 360)`.
     *
     * Formula:
     *   Δλ = lonKaaba - lonUser
     *   θ = atan2(sin(Δλ), cos(latUser) * tan(latKaaba) - sin(latUser) * cos(Δλ))
     */
    fun initialBearingDeg(latitudeDeg: Double, longitudeDeg: Double): Double {
        val latUser = Math.toRadians(latitudeDeg.coerceIn(-90.0, 90.0))
        val latKaaba = Math.toRadians(KAABA_LATITUDE)
        val deltaLon = Math.toRadians(normalizeDeltaLon(KAABA_LONGITUDE - longitudeDeg))

        val y = sin(deltaLon)
        val x = cos(latUser) * tan(latKaaba) - sin(latUser) * cos(deltaLon)
        if (hypot(x, y) < 1e-12) return 0.0

        val thetaDeg = Math.toDegrees(atan2(y, x))
        return normalizeBearing(thetaDeg)
    }

    /**
     * Haversine great-circle distance from (`lat`, `lon`) to the Kaaba in kilometers.
     */
    fun distanceToKaabaKm(latitudeDeg: Double, longitudeDeg: Double): Double {
        val lat1 = Math.toRadians(latitudeDeg.coerceIn(-90.0, 90.0))
        val lat2 = Math.toRadians(KAABA_LATITUDE)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(normalizeDeltaLon(KAABA_LONGITUDE - longitudeDeg))

        val sinHalfLat = sin(dLat / 2.0)
        val sinHalfLon = sin(dLon / 2.0)
        val a = (sinHalfLat * sinHalfLat + cos(lat1) * cos(lat2) * sinHalfLon * sinHalfLon)
            .coerceIn(0.0, 1.0)
        return 2.0 * EARTH_RADIUS_KM * asin(sqrt(a))
    }

    fun normalizeBearing(deg: Double): Double {
        val mod = deg % 360.0
        return if (mod < 0.0) mod + 360.0 else mod
    }

    /**
     * Shortest signed angular delta from [fromDeg] to [toDeg] in `(-180, 180]`.
     * Prevents 359° -> 0° wraparound jumps during low-pass filtering and alignment checks.
     */
    fun signedAngleDiff(fromDeg: Double, toDeg: Double): Double {
        var diff = (toDeg - fromDeg) % 360.0
        if (diff > 180.0) diff -= 360.0
        if (diff <= -180.0) diff += 360.0
        return diff
    }

    fun isAligned(
        headingDeg: Double,
        targetBearingDeg: Double,
        toleranceDeg: Double = 3.0,
    ): Boolean = abs(signedAngleDiff(headingDeg, targetBearingDeg)) <= toleranceDeg

    fun cardinalDirection(bearingDeg: Double): String {
        val normalized = normalizeBearing(bearingDeg)
        val index = ((normalized + 11.25) / 22.5).toInt() % 16
        return cardinals16[index]
    }

    private fun normalizeDeltaLon(deltaDeg: Double): Double {
        var d = deltaDeg % 360.0
        if (d > 180.0) d -= 360.0
        if (d < -180.0) d += 360.0
        return d
    }
}
