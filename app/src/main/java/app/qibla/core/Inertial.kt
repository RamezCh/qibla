package app.qibla.core

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Follows the phone's rotation from the raw gyroscope and accelerometer only. Android's own "game" rotation vector
 * is documented as magnet-free, but the stock version corrects the gyroscope with the compass, so a magnet drags it.
 *
 * All vectors are in phone coordinates (x right, y to the top edge, z out of the screen).
 */
class Inertial {
    private var up: DoubleArray? = null
    private var ref = doubleArrayOf(0.0, 1.0, 0.0) // a fixed horizontal direction; yaw is measured from it
    private var mag: DoubleArray? = null
    private var gyroTime = Double.NaN
    private var accelTime = Double.NaN
    private var magTime = Double.NaN
    private var bias: DoubleArray? = null
    private var maxStep = MAX_BIAS
    private var windowUp: DoubleArray? = null
    private var gravity: DoubleArray? = null // smoothed, without the gyroscope

    // Stillness window, used to measure the gyroscope's zero offset.
    private var windowStart = Double.NaN
    private var count = 0
    private val sum = DoubleArray(3)
    private val low = DoubleArray(3)
    private val high = DoubleArray(3)

    /** The gyroscope's zero offset has been measured while the phone lay still, so it drifts little. */
    var settled = false
        private set

    /** Goes up when gyroscope readings went missing: a turn in between was not seen, so earlier yaw values no longer fit. */
    var breaks = 0
        private set

    /** Clockwise yaw of the phone's top edge from an arbitrary start, or null before the sensors have reported. */
    val yaw: Double? get() = if (gyroTime.isNaN()) null else up?.let { headingFrom(ref, it) }

    val tilt: Double? get() = up?.let { acos(it[2].coerceIn(-1.0, 1.0)) / DEG }

    val strength: Double? get() = mag?.let(::len)

    val dip: Double? get() {
        val m = mag ?: return null
        val u = up ?: return null
        val l = len(m)
        return if (l < 1e-3) null else -asin((dot(m, u) / l).coerceIn(-1.0, 1.0)) / DEG
    }

    /** Heading from magnetic north using only the magnetic sensor and gravity, with almost no delay. */
    val directHeading: Double? get() {
        val m = mag ?: return null
        val u = up ?: return null
        val north = axpy(m, -dot(m, u), u)
        return if (len(north) < 1e-3) null else headingFrom(unit(north), u)
    }

    /** [reportedBias] is the system's estimate; only the first is used, because later ones may follow the compass. */
    fun onGyro(seconds: Double, w: DoubleArray, reportedBias: DoubleArray? = null) {
        val b = bias ?: (reportedBias ?: DoubleArray(3)).copyOf().also {
            bias = it
            // The phone already knows its offset roughly, so anything far from it is a slow turn, not an offset.
            if (len(it) > 0) maxStep = BIAS_STEP
        }
        learnBias(seconds, w)
        val dt = seconds - gyroTime
        gyroTime = seconds
        if (dt > MAX_GAP) breaks++
        if (!(dt > 0 && dt <= MAX_GAP)) return
        val r = DoubleArray(3) { -(w[it] - b[it]) * dt } // the world turns opposite to the phone
        up = up?.let { rotate(it, r) }
        ref = rotate(ref, r)
        mag = mag?.let { rotate(it, r) }
        level()
    }

    fun onAccel(seconds: Double, a: DoubleArray) {
        val l = len(a)
        if (l < 1.0) return
        val u = up
        val dt = seconds - accelTime
        accelTime = seconds
        gravity = gravity?.let { mix(it, unit(a), dt, 0.3) } ?: unit(a)
        // Ignore pushes and shakes; with a gyroscope the old direction is still good.
        val time = if (gyroTime.isNaN()) 0.2 else if (abs(l - 9.81) > 1.5) 10.0 else 1.0
        up = if (u == null) unit(a) else unit(mix(u, unit(a), dt, time))
        level()
    }

    fun onMag(seconds: Double, m: DoubleArray) {
        val dt = seconds - magTime
        magTime = seconds
        mag = mag?.let { mix(it, m, dt, 0.15) } ?: m.copyOf()
    }

    private fun learnBias(t: Double, w: DoubleArray) {
        if (windowStart.isNaN() || t < windowStart) { windowStart = t; count = 0 }
        if (count == 0) { sum.fill(0.0); w.copyInto(low); w.copyInto(high); windowUp = gravity }
        count++
        for (i in 0..2) { sum[i] += w[i]; low[i] = minOf(low[i], w[i]); high[i] = maxOf(high[i], w[i]) }
        if ((0..2).any { high[it] - low[it] > STILL_SPREAD || abs(w[it]) > MAX_BIAS }) { windowStart = t; count = 0; return }
        if (t - windowStart < STILL_SECONDS || count < 20) return
        val b = bias!!
        val leaned = windowUp?.let { a -> gravity?.let { len(axpy(a, -1.0, it)) } } ?: 0.0
        if (leaned > 0.01 || (0..2).any { abs(sum[it] / count - b[it]) > maxStep }) { windowStart = t; count = 0; return }
        maxStep = BIAS_STEP
        for (i in 0..2) b[i] = sum[i] / count
        settled = true
        windowStart = t; count = 0
    }

    private fun level() {
        val u = up ?: return
        val flat = axpy(ref, -dot(ref, u), u)
        ref = if (len(flat) > 1e-6) unit(flat) else unit(axpy(doubleArrayOf(1.0, 0.0, 0.0), -u[0], u))
    }

    private fun headingFrom(north: DoubleArray, u: DoubleArray): Double {
        val east = cross(north, u)
        return norm360(atan2(east[1], north[1]) / DEG)
    }

    private fun mix(old: DoubleArray, new: DoubleArray, dt: Double, time: Double): DoubleArray {
        val k = if (dt > 0) 1 - exp(-dt / time) else if (dt.isNaN()) 1.0 else 0.0
        return DoubleArray(3) { old[it] + k * (new[it] - old[it]) }
    }

    private fun rotate(v: DoubleArray, r: DoubleArray): DoubleArray {
        val angle = len(r)
        if (angle < 1e-12) return v
        val k = DoubleArray(3) { r[it] / angle }
        val c = cos(angle); val s = sin(angle); val kv = cross(k, v); val d = dot(k, v) * (1 - c)
        return DoubleArray(3) { v[it] * c + kv[it] * s + k[it] * d }
    }

    private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    private fun len(a: DoubleArray) = sqrt(dot(a, a))
    private fun unit(a: DoubleArray) = len(a).let { l -> DoubleArray(3) { a[it] / l } }
    private fun axpy(a: DoubleArray, k: Double, b: DoubleArray) = DoubleArray(3) { a[it] + k * b[it] }
    private fun cross(a: DoubleArray, b: DoubleArray) =
        doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

    private companion object {
        const val MAX_GAP = 0.25
        const val STILL_SECONDS = 2.0
        const val STILL_SPREAD = 0.02 // rad/s; a hand-held phone shakes more than this
        const val MAX_BIAS = 0.05
        const val BIAS_STEP = 0.01
    }
}
