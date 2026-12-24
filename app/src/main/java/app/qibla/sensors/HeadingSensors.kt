package app.qibla.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import app.qibla.core.CompassSample
import app.qibla.core.DEG
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.sqrt

/** Raw values from the phone. [magneticHeading] is relative to magnetic north. */
data class SensorTick(val seconds: Double, val magneticHeading: Double?, val gyroYaw: Double?, val sample: CompassSample?)

class HeadingSensors(context: Context, private val onTick: (SensorTick) -> Unit) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotation = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val game = manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val magnet = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    val hasCompass = rotation != null && magnet != null
    val hasGyroscope = game != null && manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null

    private val r = FloatArray(9)
    private val angles = FloatArray(3)
    private var field: FloatArray? = null
    private var gyroYaw: Double? = null
    private var calibrated = true

    fun start() {
        val rate = SensorManager.SENSOR_DELAY_GAME
        if (hasCompass) {
            manager.registerListener(this, rotation, rate)
            manager.registerListener(this, magnet, rate)
        } else onTick(SensorTick(0.0, null, null, null))
        if (hasGyroscope) manager.registerListener(this, game, rate)
    }

    fun stop() {
        manager.unregisterListener(this)
        field = null; gyroYaw = null
    }

    override fun onSensorChanged(e: SensorEvent) {
        val seconds = e.timestamp / 1e9
        when (e.sensor.type) {
            Sensor.TYPE_MAGNETIC_FIELD -> {
                // Smooth the noise, but follow a magnet within a fraction of a second.
                val f = field
                if (f == null) field = e.values.copyOf(3) else for (i in 0..2) f[i] += 0.15f * (e.values[i] - f[i])
            }
            Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                gyroYaw = yaw(e.values)
                if (!hasCompass) onTick(SensorTick(seconds, null, gyroYaw, null))
            }
            Sensor.TYPE_ROTATION_VECTOR -> {
                val heading = yaw(e.values)
                val m = field ?: return
                // The last row of the matrix is "up" in phone coordinates.
                val strength = sqrt((m[0] * m[0] + m[1] * m[1] + m[2] * m[2]).toDouble())
                if (strength < 1e-3) return
                val up = (m[0] * r[6] + m[1] * r[7] + m[2] * r[8]) / strength
                val reported = e.values.getOrNull(4)?.takeIf { it > 0 }?.let { it / DEG }
                onTick(SensorTick(seconds, heading, gyroYaw, CompassSample(
                    strength = strength,
                    dip = asin((-up).coerceIn(-1.0, 1.0)) / DEG,
                    tilt = acos(r[8].toDouble().coerceIn(-1.0, 1.0)) / DEG,
                    reportedError = reported,
                    calibrated = calibrated,
                    gyroDisagreement = null,
                )))
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) calibrated = accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
    }

    private fun yaw(v: FloatArray): Double {
        SensorManager.getRotationMatrixFromVector(r, if (v.size > 4) v.copyOf(4) else v)
        SensorManager.getOrientation(r, angles)
        return app.qibla.core.norm360(angles[0] / DEG)
    }
}
