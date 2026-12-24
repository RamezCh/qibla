package app.qibla.core

import kotlin.math.abs
import kotlin.math.min

/**
 * Counts how much the phone has been turned around each of its own axes, for calibrating the compass. Android does the
 * calibration itself, all the time; it only needs to see the phone in many positions.
 */
class Motion {
    private val turned = DoubleArray(3) // degrees around x, y and z
    private var last = Double.NaN

    /** 0 to 1 for turning left and right, tipping up and down, and rolling over. */
    val progress: List<Float> get() = listOf(turned[2], turned[0], turned[1]).map { min(1.0, it / GOAL).toFloat() }
    val done get() = turned.all { it >= GOAL }

    fun reset() { turned.fill(0.0); last = Double.NaN }

    /** [w] is the turning rate in radians per second. */
    fun onGyro(seconds: Double, w: DoubleArray) {
        val dt = seconds - last
        last = seconds
        if (!(dt > 0 && dt < 0.5)) return
        for (i in 0..2) { val rate = abs(w[i]) / DEG; if (rate > MIN_RATE) turned[i] += rate * dt }
    }

    private companion object {
        const val GOAL = 600.0 // about two rounds: a quarter turn to each side and back is 360 degrees
        const val MIN_RATE = 20.0 // slower than this is an unsteady hand
    }
}
