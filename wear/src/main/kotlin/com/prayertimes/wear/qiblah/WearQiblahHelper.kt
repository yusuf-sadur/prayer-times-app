package com.prayertimes.wear.qiblah

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import com.prayertimes.core.engine.QiblahCalculator
import com.prayertimes.core.model.CityConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class WearQiblahLocation(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double,
    val sourceLabel: String,
    val isLiveGps: Boolean,
)

data class WearCompassReading(
    val trueHeadingDeg: Float = 0f,
    val needsCalibration: Boolean = false,
    val magneticInterference: Boolean = false,
    val isTilted: Boolean = false,
    val hasSensor: Boolean = true,
)

object WearQiblahLocationHelper {
    private const val PREFS = "wear_qiblah_cache"
    private const val KEY_HAS = "has_cache"
    private const val KEY_LAT = "last_lat"
    private const val KEY_LON = "last_lon"
    private const val KEY_ALT = "last_alt"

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

    fun initialOrCached(context: Context, selectedCity: CityConfig): WearQiblahLocation {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_HAS, false)) {
            val lat = prefs.getString(KEY_LAT, null)?.toDoubleOrNull()
            val lon = prefs.getString(KEY_LON, null)?.toDoubleOrNull()
            val alt = prefs.getString(KEY_ALT, null)?.toDoubleOrNull() ?: 10.0
            if (lat != null && lon != null) {
                return WearQiblahLocation(lat, lon, alt, "GPS", isLiveGps = true)
            }
        }
        return WearQiblahLocation(
            latitude = selectedCity.latitude,
            longitude = selectedCity.longitude,
            altitudeMeters = 10.0,
            sourceLabel = selectedCity.displayName,
            isLiveGps = false,
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchOneShotOrFallback(
        context: Context,
        selectedCity: CityConfig,
    ): WearQiblahLocation {
        if (!hasLocationPermission(context)) {
            return initialOrCached(context, selectedCity)
        }
        val lm = context.getSystemService(LocationManager::class.java)
            ?: return initialOrCached(context, selectedCity)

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
            val fresh = withTimeoutOrNull(4_000L) {
                awaitCurrentLocation(context, lm, provider)
            }
            if (fresh != null) {
                saveCached(context, fresh)
                return WearQiblahLocation(
                    latitude = fresh.latitude,
                    longitude = fresh.longitude,
                    altitudeMeters = fresh.altitude,
                    sourceLabel = "Live GPS",
                    isLiveGps = true,
                )
            }
        }

        val bestLast = listOfNotNull(
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    lm.getLastKnownLocation(LocationManager.FUSED_PROVIDER)
                } else null
            }.getOrNull(),
            runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull(),
            runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull(),
        ).maxByOrNull { it.time }

        if (bestLast != null) {
            saveCached(context, bestLast)
            return WearQiblahLocation(
                latitude = bestLast.latitude,
                longitude = bestLast.longitude,
                altitudeMeters = bestLast.altitude,
                sourceLabel = "GPS",
                isLiveGps = true,
            )
        }

        return initialOrCached(context, selectedCity)
    }

    @SuppressLint("MissingPermission")
    private suspend fun awaitCurrentLocation(
        context: Context,
        lm: LocationManager,
        provider: String,
    ): Location? = suspendCancellableCoroutine { cont ->
        val signal = CancellationSignal()
        cont.invokeOnCancellation { signal.cancel() }
        try {
            lm.getCurrentLocation(
                provider,
                signal,
                ContextCompat.getMainExecutor(context),
            ) { location ->
                if (cont.isActive) cont.resume(location)
            }
        } catch (_: Exception) {
            if (cont.isActive) cont.resume(null)
        }
    }

    private fun saveCached(context: Context, loc: Location) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_HAS, true)
            .putString(KEY_LAT, loc.latitude.toString())
            .putString(KEY_LON, loc.longitude.toString())
            .putString(KEY_ALT, loc.altitude.toString())
            .apply()
    }
}

class WearQiblahCompassController(
    context: Context,
    private val onReading: (WearCompassReading) -> Unit,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val rotationSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val magneticSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private var declinationDeg: Float = 0f
    private var smoothedHeading: Double? = null
    private var rotationNeedsCal = false
    private var magNeedsCal = false
    private var magneticInterference = false
    private var registered = false

    fun updateLocation(latitude: Double, longitude: Double, altitudeMeters: Double) {
        declinationDeg = GeomagneticField(
            latitude.toFloat(),
            longitude.toFloat(),
            altitudeMeters.toFloat(),
            System.currentTimeMillis(),
        ).declination
    }

    fun start() {
        if (registered) return
        val sensor = rotationSensor
        if (sensorManager == null || sensor == null) {
            onReading(WearCompassReading(hasSensor = false))
            return
        }
        smoothedHeading = null
        registered = sensorManager.registerListener(
            this,
            sensor,
            SensorManager.SENSOR_DELAY_UI,
        )
        magneticSensor?.let { mag ->
            sensorManager.registerListener(this, mag, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        if (!registered) return
        sensorManager?.unregisterListener(this)
        registered = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_MAGNETIC_FIELD -> {
                magNeedsCal = event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                    event.accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
                val bx = event.values[0]
                val by = event.values[1]
                val bz = event.values[2]
                val strength = kotlin.math.sqrt(bx * bx + by * by + bz * bz)
                magneticInterference = strength < 22f || strength > 70f
            }
            Sensor.TYPE_ROTATION_VECTOR -> {
                rotationNeedsCal = event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                    event.accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW

                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                val pitchDeg = kotlin.math.abs(Math.toDegrees(orientationAngles[1].toDouble()))
                val rollDeg = kotlin.math.abs(Math.toDegrees(orientationAngles[2].toDouble()))
                val isTilted = pitchDeg > 35.0 || rollDeg > 35.0

                val magneticDeg = Math.toDegrees(orientationAngles[0].toDouble())
                val trueDeg = QiblahCalculator.normalizeBearing(magneticDeg + declinationDeg)

                val prev = smoothedHeading
                val next = if (prev == null) {
                    trueDeg
                } else {
                    val diff = QiblahCalculator.signedAngleDiff(prev, trueDeg)
                    QiblahCalculator.normalizeBearing(prev + diff * 0.16)
                }
                smoothedHeading = next

                onReading(
                    WearCompassReading(
                        trueHeadingDeg = next.toFloat(),
                        needsCalibration = rotationNeedsCal || magNeedsCal,
                        magneticInterference = magneticInterference,
                        isTilted = isTilted,
                        hasSensor = true,
                    ),
                )
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        val low = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
            accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
        when (sensor?.type) {
            Sensor.TYPE_ROTATION_VECTOR -> rotationNeedsCal = low
            Sensor.TYPE_MAGNETIC_FIELD -> magNeedsCal = low
        }
    }
}
