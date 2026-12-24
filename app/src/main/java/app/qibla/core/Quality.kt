package app.qibla.core

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

enum class Level { GOOD, FAIR, BAD }

enum class Problem { NONE, NO_COMPASS, NOT_FLAT, INTERFERENCE, NEEDS_CALIBRATION, FIELD_TOO_WEAK, NEAR_KAABA, MODEL_EXPIRED }

/** [error] is an estimate in degrees, never a guarantee. */
data class Reading(val level: Level, val error: Double, val problem: Problem)

/** What the sensors say right now. Strength in microtesla, angles in degrees. */
data class CompassSample(
    val strength: Double,
    val dip: Double,
    val tilt: Double,
    /** Android's own heading error estimate, or null when the phone does not report one. */
    val reportedError: Double?,
    val calibrated: Boolean,
    /** How far the compass has moved against the gyroscope since the last good reading, or null. */
    val gyroDisagreement: Double?,
    /** How far Android's smoothed heading still is from the raw magnetic one. It lags after a magnet is removed. */
    val lag: Double = 0.0,
)

// Starting limits. They still have to be tuned on a real phone.
object Quality {
    const val MAX_TILT = 35.0
    const val GOOD_ERROR = 8.0
    const val FAIR_ERROR = 15.0
    const val MAX_GYRO_DISAGREEMENT = 8.0
    const val SENSOR_FLOOR = 5.0
    const val ALIGNED = 3.0

    /** How long a direction carried by the gyroscope may be used, and how fast its error is assumed to grow. */
    const val HOLD_SECONDS = 120.0
    const val DRIFT_PER_MINUTE = 1.5
    const val UNSETTLED_DRIFT_PER_MINUTE = 6.0
    const val MAX_LAG = 10.0

    fun compass(s: CompassSample?, expected: MagneticField, bearingError: Double, modelCurrent: Boolean): Reading {
        if (s == null) return Reading(Level.BAD, 180.0, Problem.NO_COMPASS)
        if (bearingError > FAIR_ERROR) return Reading(Level.BAD, bearingError, Problem.NEAR_KAABA)
        if (s.tilt > MAX_TILT) return Reading(Level.BAD, 180.0, Problem.NOT_FLAT)

        // The disturbance we can see is the difference in the horizontal and vertical parts of the field. The
        // sideways part, which is what turns the compass, cannot be seen, so assume it is about as large.
        val h = s.strength * cos(s.dip * DEG)
        val v = s.strength * sin(s.dip * DEG)
        val dh = h - expected.horizontal; val dv = v - expected.vertical
        val sideways = sqrt((dh * dh + dv * dv) / 2)
        val disturbance = atan(sideways / max(minOf(h, expected.horizontal), 0.1)) / DEG

        val gyro = abs(s.gyroDisagreement ?: 0.0)
        val error = sqrt(
            sq(max(SENSOR_FLOOR, s.reportedError ?: 0.0)) + sq(disturbance) +
                sq(expected.declinationError) + sq(bearingError),
        ).let { max(it, max(gyro, s.lag)) }

        val problem = when {
            expected.horizontal < 6.0 -> Problem.FIELD_TOO_WEAK
            gyro > MAX_GYRO_DISAGREEMENT || disturbance > GOOD_ERROR || s.lag > MAX_LAG -> Problem.INTERFERENCE
            !s.calibrated -> Problem.NEEDS_CALIBRATION
            !modelCurrent -> Problem.MODEL_EXPIRED
            bearingError > GOOD_ERROR -> Problem.NEAR_KAABA
            error > GOOD_ERROR -> Problem.NEEDS_CALIBRATION
            else -> Problem.NONE
        }
        val level = when {
            error > FAIR_ERROR || gyro > MAX_GYRO_DISAGREEMENT || problem == Problem.FIELD_TOO_WEAK -> Level.BAD
            problem != Problem.NONE -> Level.FAIR
            else -> Level.GOOD
        }
        return Reading(level, error, problem)
    }

    /** Quality of a direction set by the sun, moon or map and carried by the gyroscope since. */
    fun carried(alignmentError: Double, ageSeconds: Double, bearingError: Double, settled: Boolean = true, tilt: Double = 0.0): Reading {
        if (tilt > MAX_TILT) return Reading(Level.BAD, 180.0, Problem.NOT_FLAT)
        val drift = if (settled) DRIFT_PER_MINUTE else UNSETTLED_DRIFT_PER_MINUTE
        if (bearingError > FAIR_ERROR) return Reading(Level.BAD, bearingError, Problem.NEAR_KAABA)
        val error = sqrt(sq(alignmentError) + sq(drift * ageSeconds / 60) + sq(bearingError))
        val level = when {
            ageSeconds > HOLD_SECONDS || error > FAIR_ERROR -> Level.BAD
            error > GOOD_ERROR -> Level.FAIR
            else -> Level.GOOD
        }
        return Reading(level, error, if (bearingError > GOOD_ERROR) Problem.NEAR_KAABA else Problem.NONE)
    }

    /** The green state: only ever on a good reading. */
    fun aligned(r: Reading, turn: Double) = r.level == Level.GOOD && abs(turn) <= ALIGNED

    private fun sq(x: Double) = x * x
}
