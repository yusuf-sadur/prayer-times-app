package com.prayertimes.app.qiblah

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import com.prayertimes.core.engine.QiblahCalculator

data class CompassReading(
    val trueHeadingDeg: Float = 0f,
    val needsCalibration: Boolean = false,
    val magneticInterference: Boolean = false,
    val magneticStrengthUt: Float = 0f,
    val isTilted: Boolean = false,
    val declinationDeg: Float = 0f,
    val hasSensor: Boolean = true,
)

/**
 * Battery-friendly true-north compass listener backed by `TYPE_ROTATION_VECTOR`
 * with `GeomagneticField` magnetic declination correction and wraparound-safe
 * low-pass smoothing. Strictly started on `ON_RESUME` and stopped on `ON_PAUSE`.
 */
class QiblahCompassController(
    private val context: Context,
    private val onReading: (CompassReading) -> Unit,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val rotationSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val magneticSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    private var declinationDeg: Float = 0f
    private var smoothedHeading: Double? = null
    private var rotationNeedsCal: Boolean = false
    private var magNeedsCal: Boolean = false
    private var magneticStrengthUt: Float = 0f
    private var magneticInterference: Boolean = false
    private var registered = false

    fun updateLocation(latitude: Double, longitude: Double, altitudeMeters: Double) {
        val field = GeomagneticField(
            latitude.toFloat(),
            longitude.toFloat(),
            altitudeMeters.toFloat(),
            System.currentTimeMillis(),
        )
        declinationDeg = field.declination
    }

    fun start() {
        if (registered) return
        val sensor = rotationSensor
        if (sensorManager == null || sensor == null) {
            onReading(CompassReading(hasSensor = false))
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
                magneticStrengthUt = strength
                // Earth's normal surface geomagnetic field is ~22–67 μT
                magneticInterference = strength < MIN_EARTH_UT || strength > MAX_EARTH_UT
            }
            Sensor.TYPE_ROTATION_VECTOR -> {
                rotationNeedsCal = event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                    event.accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW

                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                val displayRotation = currentDisplayRotation()
                when (displayRotation) {
                    Surface.ROTATION_90 -> SensorManager.remapCoordinateSystem(
                        rotationMatrix,
                        SensorManager.AXIS_Y,
                        SensorManager.AXIS_MINUS_X,
                        remappedMatrix,
                    )
                    Surface.ROTATION_180 -> SensorManager.remapCoordinateSystem(
                        rotationMatrix,
                        SensorManager.AXIS_MINUS_X,
                        SensorManager.AXIS_MINUS_Y,
                        remappedMatrix,
                    )
                    Surface.ROTATION_270 -> SensorManager.remapCoordinateSystem(
                        rotationMatrix,
                        SensorManager.AXIS_MINUS_Y,
                        SensorManager.AXIS_X,
                        remappedMatrix,
                    )
                    else -> System.arraycopy(rotationMatrix, 0, remappedMatrix, 0, 9)
                }

                SensorManager.getOrientation(remappedMatrix, orientationAngles)
                val pitchDeg = kotlin.math.abs(Math.toDegrees(orientationAngles[1].toDouble()))
                val rollDeg = kotlin.math.abs(Math.toDegrees(orientationAngles[2].toDouble()))
                val isTilted = pitchDeg > MAX_FLAT_TILT_DEG || rollDeg > MAX_FLAT_TILT_DEG

                val magneticDeg = Math.toDegrees(orientationAngles[0].toDouble())
                val trueDeg = QiblahCalculator.normalizeBearing(magneticDeg + declinationDeg)

                val prev = smoothedHeading
                val next = if (prev == null) {
                    trueDeg
                } else {
                    val diff = QiblahCalculator.signedAngleDiff(prev, trueDeg)
                    QiblahCalculator.normalizeBearing(prev + diff * SMOOTHING_ALPHA)
                }
                smoothedHeading = next

                onReading(
                    CompassReading(
                        trueHeadingDeg = next.toFloat(),
                        needsCalibration = rotationNeedsCal || magNeedsCal,
                        magneticInterference = magneticInterference,
                        magneticStrengthUt = magneticStrengthUt,
                        isTilted = isTilted,
                        declinationDeg = declinationDeg,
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

    @Suppress("DEPRECATION")
    private fun currentDisplayRotation(): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display?.rotation ?: Surface.ROTATION_0
            } else {
                context.getSystemService(WindowManager::class.java)?.defaultDisplay?.rotation
                    ?: Surface.ROTATION_0
            }
        } catch (_: Exception) {
            Surface.ROTATION_0
        }
    }

    companion object {
        private const val SMOOTHING_ALPHA = 0.16
        private const val MIN_EARTH_UT = 22f
        private const val MAX_EARTH_UT = 70f
        private const val MAX_FLAT_TILT_DEG = 35.0
    }
}
