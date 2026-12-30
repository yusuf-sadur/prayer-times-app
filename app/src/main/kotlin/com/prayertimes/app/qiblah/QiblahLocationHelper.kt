package com.prayertimes.app.qiblah

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import com.prayertimes.core.model.CityConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class QiblahLocation(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double,
    val sourceLabel: String,
    val isLiveGps: Boolean,
)

object QiblahLocationHelper {
    private const val PREFS = "qiblah_location_cache"
    private const val KEY_LAT = "last_lat"
    private const val KEY_LON = "last_lon"
    private const val KEY_ALT = "last_alt"
    private const val KEY_HAS = "has_cache"

    fun hasLocationPermission(context: Context): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    fun initialFallback(context: Context, selectedCity: CityConfig): QiblahLocation {
        val cached = loadCached(context)
        if (cached != null) return cached
        return QiblahLocation(
            latitude = selectedCity.latitude,
            longitude = selectedCity.longitude,
            altitudeMeters = 10.0,
            sourceLabel = "Selected city · ${selectedCity.displayName}",
            isLiveGps = false,
        )
    }

    /**
     * Performs a single one-shot balanced location lookup (last-known first, then
     * one-shot `getCurrentLocation` with timeout). Never registers continuous GPS tracking.
     */
    @SuppressLint("MissingPermission")
    suspend fun fetchOneShotOrFallback(
        context: Context,
        selectedCity: CityConfig,
    ): QiblahLocation {
        if (!hasLocationPermission(context)) {
            return initialFallback(context, selectedCity)
        }

        val lm = context.getSystemService(LocationManager::class.java)
            ?: return initialFallback(context, selectedCity)

        // Try one-shot current fix first with a short timeout so battery impact is minimal
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                runCatching { lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false)
            ) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
            if (runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
                add(LocationManager.GPS_PROVIDER)
            }
        }

        for (provider in providers) {
            val fresh = withTimeoutOrNull(4_500L) {
                awaitCurrentLocation(context, lm, provider)
            }
            if (fresh != null) {
                saveCached(context, fresh)
                return QiblahLocation(
                    latitude = fresh.latitude,
                    longitude = fresh.longitude,
                    altitudeMeters = fresh.altitude,
                    sourceLabel = "Live GPS",
                    isLiveGps = true,
                )
            }
        }

        // Fall back to freshest last-known fix if one-shot timed out indoors
        val bestLastKnown = listOfNotNull(
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    lm.getLastKnownLocation(LocationManager.FUSED_PROVIDER)
                } else null
            }.getOrNull(),
            runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull(),
            runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull(),
        ).maxByOrNull { it.time }

        if (bestLastKnown != null) {
            saveCached(context, bestLastKnown)
            return QiblahLocation(
                latitude = bestLastKnown.latitude,
                longitude = bestLastKnown.longitude,
                altitudeMeters = bestLastKnown.altitude,
                sourceLabel = "Cached GPS",
                isLiveGps = true,
            )
        }

        return initialFallback(context, selectedCity)
    }

    @SuppressLint("MissingPermission")
    private suspend fun awaitCurrentLocation(
        context: Context,
        lm: LocationManager,
        provider: String,
    ): Location? = suspendCancellableCoroutine { cont ->
        val cancelSignal = CancellationSignal()
        cont.invokeOnCancellation { cancelSignal.cancel() }
        try {
            lm.getCurrentLocation(
                provider,
                cancelSignal,
                ContextCompat.getMainExecutor(context),
            ) { location ->
                if (cont.isActive) cont.resume(location)
            }
        } catch (_: Exception) {
            if (cont.isActive) cont.resume(null)
        }
    }

    private fun saveCached(context: Context, location: Location) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_HAS, true)
            .putString(KEY_LAT, location.latitude.toString())
            .putString(KEY_LON, location.longitude.toString())
            .putString(KEY_ALT, location.altitude.toString())
            .apply()
    }

    private fun loadCached(context: Context): QiblahLocation? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_HAS, false)) return null
        val lat = prefs.getString(KEY_LAT, null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString(KEY_LON, null)?.toDoubleOrNull() ?: return null
        val alt = prefs.getString(KEY_ALT, null)?.toDoubleOrNull() ?: 10.0
        return QiblahLocation(
            latitude = lat,
            longitude = lon,
            altitudeMeters = alt,
            sourceLabel = "Cached GPS",
            isLiveGps = true,
        )
    }
}
