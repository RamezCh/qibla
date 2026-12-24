package app.qibla.core

import kotlin.math.exp

/** One moment of sensor input. Headings are degrees clockwise; [compass] is already relative to true north. */
data class Tick(
    val seconds: Double, val compass: Double?, val gyroYaw: Double?, val sample: CompassSample?,
    val tilt: Double = 0.0, val settled: Boolean = true,
    /** See [Inertial.breaks]. */
    val breaks: Int = 0,
)

enum class Source { COMPASS, HELD, ALIGNED }

data class Tracked(
    val heading: Double?, val reading: Reading, val source: Source,
    /** The compass on its own, for the double check while an alignment is in use. */
    val compass: Reading = reading, val compassDifference: Double? = null, val ageSeconds: Double = 0.0,
)

/**
 * Follows the phone's heading. While the compass is good it learns the offset between the compass and the
 * gyroscope. If the compass is then disturbed, the gyroscope carries that offset for a limited time.
 */
class Tracker {
    private class Anchor(var offset: Double, var seconds: Double, val error: Double, val breaks: Int)

    private var learned: Anchor? = null
    private var aligned: Anchor? = null
    /** The compass has swung away from the gyroscope and has not come back. */
    private var disputed = false

    /** The phone is known to point at [trueHeading] right now, from the sun, the moon or the map. Returns how far this is from an earlier alignment. */
    fun align(trueHeading: Double, gyroYaw: Double, seconds: Double, error: Double, breaks: Int = 0): Double? {
        val before = aligned?.takeIf { it.breaks == breaks && seconds - it.seconds <= Quality.HOLD_SECONDS }
        val difference = before?.let { turn(norm360(gyroYaw + it.offset), trueHeading) }
        aligned = Anchor(norm360(trueHeading - gyroYaw), seconds, error, breaks)
        return difference
    }

    /** Forget everything learned, for example after the sensors were off. */
    fun reset() { learned = null; aligned = null; disputed = false }

    /** Calibrating may move the compass, so what was learned before no longer counts as a check on it. */
    fun forgetCompass() { learned = null; disputed = false }

    fun clearAlignment() { aligned = null }

    fun update(t: Tick, field: MagneticField, bearingError: Double, modelCurrent: Boolean, useAlignment: Boolean = true): Tracked {
        if (learned?.breaks?.let { it != t.breaks } == true) forgetCompass()
        val c = compass(t, field, bearingError, modelCurrent)
        val a = aligned?.takeIf { useAlignment } ?: return c
        val heading = norm360((t.gyroYaw ?: return c) + a.offset)
        val age = if (a.breaks == t.breaks) t.seconds - a.seconds else Double.MAX_VALUE
        val apart = t.compass?.let { turn(heading, it) }
        val r = Quality.carried(a.error, age, bearingError, t.settled, t.tilt)
        // Two trustworthy readings that contradict each other: one is wrong, so neither may show green.
        val contradicted = r.level == Level.GOOD && c.compass.level == Level.GOOD && kotlin.math.abs(apart ?: 0.0) > CONTRADICTION
        return Tracked(heading, if (contradicted) r.copy(level = Level.FAIR) else r, Source.ALIGNED, c.compass, apart, age)
    }

    private fun compass(t: Tick, field: MagneticField, bearingError: Double, modelCurrent: Boolean): Tracked {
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
            learned = Anchor(norm360((l?.offset ?: offset) + k * (drift ?: 0.0)), t.seconds, reading.error, t.breaks)
        }
        val l = learned
        if (reading.problem == Problem.INTERFERENCE && l != null && t.gyroYaw != null) {
            val held = Quality.carried(l.error, t.seconds - l.seconds, bearingError, t.settled, t.tilt)
            if (held.level != Level.BAD) {
                // Usable, but never green: the compass itself is disturbed.
                return Tracked(norm360(t.gyroYaw + l.offset), Reading(Level.FAIR, held.error, Problem.INTERFERENCE), Source.HELD, reading)
            }
        }
        return Tracked(t.compass, reading, Source.COMPASS)
    }

    private companion object { const val LEARN_SECONDS = 20.0; const val CONTRADICTION = 20.0 }
}
