package app.qibla.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import app.qibla.core.CompassSample
import app.qibla.core.DEG
import app.qibla.core.Inertial
import app.qibla.core.Motion
import app.qibla.core.Tick
import app.qibla.core.norm360
import app.qibla.core.turn
import kotlin.math.abs

/** Combines the phone's sensors into ticks. The compass value in each tick is relative to magnetic north. */
class HeadingSensors(context: Context, private val onTick: (Tick) -> Unit) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotation = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val magnet = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val accel = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyro = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE_UNCALIBRATED)
        ?: manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    val hasCompass = rotation != null && magnet != null
    val hasGyroscope = gyro != null

    private val r = FloatArray(9)
    private val angles = FloatArray(3)
    private var inertial = Inertial()
    val motion = Motion()
    private var calibrated = true
    private val display = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).getDisplay(Display.DEFAULT_DISPLAY)

    /**
     * Sensors measure from the device's own top edge, but directions are shown from the top of the screen. The two differ
     * on tablets and unfolded phones, where Android may turn the screen even though the app asks for portrait.
     */
    private fun toScreen(heading: Double) = norm360(heading + 90.0 * (display?.rotation ?: 0))

    fun start() {
        inertial = Inertial()
        val rate = SensorManager.SENSOR_DELAY_GAME
        listOfNotNull(accel, gyro).forEach { manager.registerListener(this, it, rate) }
        if (hasCompass) {
            manager.registerListener(this, magnet, rate)
            manager.registerListener(this, rotation, rate)
        }
    }

    fun stop() = manager.unregisterListener(this)

    override fun onSensorChanged(e: SensorEvent) {
        val t = e.timestamp / 1e9
        fun v(from: Int = 0) = DoubleArray(3) { e.values[from + it].toDouble() }
        when (e.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                inertial.onAccel(t, v())
                if (!hasCompass) onTick(Tick(t, null, inertial.yaw?.let(::toScreen), null, inertial.tilt ?: 0.0, inertial.settled, inertial.breaks))
            }
            Sensor.TYPE_GYROSCOPE_UNCALIBRATED -> { inertial.onGyro(t, v(), v(3)); motion.onGyro(t, v()) }
            Sensor.TYPE_GYROSCOPE -> { inertial.onGyro(t, v()); motion.onGyro(t, v()) }
            Sensor.TYPE_MAGNETIC_FIELD -> inertial.onMag(t, v())
            Sensor.TYPE_ROTATION_VECTOR -> onRotation(t, e.values)
        }
    }

    private fun onRotation(t: Double, values: FloatArray) {
        SensorManager.getRotationMatrixFromVector(r, if (values.size > 4) values.copyOf(4) else values)
        SensorManager.getOrientation(r, angles)
        val heading = norm360(angles[0] / DEG)
        val strength = inertial.strength ?: return
        val dip = inertial.dip ?: return
        val tilt = inertial.tilt ?: return
        val direct = inertial.directHeading ?: return
        onTick(Tick(t, toScreen(heading), inertial.yaw?.let(::toScreen), CompassSample(
            strength = strength, dip = dip, tilt = tilt,
            reportedError = values.getOrNull(4)?.takeIf { it > 0 }?.let { it / DEG },
            calibrated = calibrated, gyroDisagreement = null, lag = abs(turn(direct, heading)),
        ), tilt, inertial.settled, inertial.breaks))
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) calibrated = accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
    }
}
