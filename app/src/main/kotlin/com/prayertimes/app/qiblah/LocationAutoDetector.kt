package com.prayertimes.app.qiblah

import android.content.Context
import android.location.Geocoder
import android.os.Build
import com.prayertimes.core.model.CityConfig
import com.prayertimes.core.model.SupportedCities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.util.Locale
import kotlin.coroutines.resume

/**
 * One-shot GPS + Geocoder auto-detection helper.
 * Detects the user's current city, country, ISO country code, and timezone
 * with zero background tracking. Automatically selects official ACJU (Sri Lanka)
 * or Islam.by (Belarus) when in those countries, and the official regional
 * astronomical calculation method everywhere else on Earth.
 */
object LocationAutoDetector {

    suspend fun detectCity(
        context: Context,
        fallbackCity: CityConfig,
    ): CityConfig? = withContext(Dispatchers.IO) {
        if (!QiblahLocationHelper.hasLocationPermission(context)) return@withContext null
        val fix = QiblahLocationHelper.fetchOneShotOrFallback(context, fallbackCity)
        if (!fix.isLiveGps) return@withContext null

        val address = reverseGeocode(context, fix.latitude, fix.longitude)
        val cityName = address?.locality
            ?: address?.subAdminArea
            ?: address?.adminArea
            ?: "Current Location"
        val countryName = address?.countryName ?: ""
        val countryCode = address?.countryCode ?: ""
        val zoneId = ZoneId.systemDefault().id

        SupportedCities.forAutoDetectedLocation(
            cityName = cityName,
            countryName = countryName,
            countryCode = countryCode,
            latitude = fix.latitude,
            longitude = fix.longitude,
            zoneId = zoneId,
        )
    }

    @Suppress("DEPRECATION")
    private suspend fun reverseGeocode(
        context: Context,
        lat: Double,
        lon: Double,
    ) = runCatching {
        if (!Geocoder.isPresent()) return@runCatching null
        val geocoder = Geocoder(context, Locale.ENGLISH)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                geocoder.getFromLocation(lat, lon, 1) { list ->
                    if (cont.isActive) cont.resume(list.firstOrNull())
                }
            }
        } else {
            geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
        }
    }.getOrNull()
}
