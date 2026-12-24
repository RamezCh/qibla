package app.qibla.core

import kotlin.math.exp

/** One moment of sensor input. Headings are degrees clockwise; [compass] is already relative to true north. */
data class Tick(
    val seconds: Double, val compass: Double?, val gyroYaw: Double?, val sample: CompassSample?,
    val tilt: Double = 0.0, val settled: Boolean = true,
)

enum class Source { COMPASS, HELD, ALIGNED }

data class Tracked(val heading: Double?, val reading: Reading, val source: Source)

/**
 * Follows the phone's heading. While the compass is good it learns the offset between the compass and the
 * gyroscope. If the compass is then disturbed, the gyroscope carries that offset for a limited time.
 */
class Tracker {
    private class Anchor(var offset: Double, var seconds: Double, val error: Double)

    private var learned: Anchor? = null
    private var aligned: Anchor? = null
    /** The compass has swung away from the gyroscope and has not come back. */
    private var disputed = false

    /** The phone is known to point at [trueHeading] right now, from the sun, the moon or the map. */
    fun align(trueHeading: Double, gyroYaw: Double, seconds: Double, error: Double) {
        aligned = Anchor(norm360(trueHeading - gyroYaw), seconds, error)
    }

    /** Forget everything learned, for example after the sensors were off. */
    fun reset() { learned = null; aligned = null; disputed = false }

    fun clearAlignment() { aligned = null }

    fun update(t: Tick, field: MagneticField, bearingError: Double, modelCurrent: Boolean): Tracked {
        aligned?.let { a ->
            if (t.gyroYaw == null) return@let
            return Tracked(norm360(t.gyroYaw + a.offset), Quality.carried(a.error, t.seconds - a.seconds, bearingError, t.settled, t.tilt), Source.ALIGNED)
        }
        // A disputed compass stays disputed: time passing does not make it right.
        if (!disputed) learned?.let { if (t.seconds - it.seconds > Quality.HOLD_SECONDS) learned = null }
        val offset = if (t.compass != null && t.gyroYaw != null) norm360(t.compass - t.gyroYaw) else null
        val drift = learned?.let { l -> offset?.let { turn(l.offset, it) } }
        val reading = Quality.compass(t.sample?.copy(gyroDisagreement = drift), field, bearingError, modelCurrent)

        if (drift != null) disputed = kotlin.math.abs(drift) > Quality.MAX_GYRO_DISAGREEMENT

        if (reading.level == Level.GOOD && offset != null) {
            val l = learned
            // Follow slowly, so a sudden swing of the compass shows up as a disagreement.
            val k = if (l == null) 1.0 else 1 - exp(-(t.seconds - l.seconds).coerceAtLeast(0.0) / LEARN_SECONDS)
            learned = Anchor(norm360((l?.offset ?: offset) + k * (drift ?: 0.0)), t.seconds, reading.error)
        }
        val l = learned
        if (reading.problem == Problem.INTERFERENCE && l != null && t.gyroYaw != null) {
            val held = Quality.carried(l.error, t.seconds - l.seconds, bearingError, t.settled, t.tilt)
            if (held.level != Level.BAD) {
                // Usable, but never green: the compass itself is disturbed.
                return Tracked(norm360(t.gyroYaw + l.offset), Reading(Level.FAIR, held.error, Problem.INTERFERENCE), Source.HELD)
            }
        }
        return Tracked(t.compass, reading, Source.COMPASS)
    }

    private companion object { const val LEARN_SECONDS = 20.0 }
}
