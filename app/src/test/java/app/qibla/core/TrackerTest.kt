package app.qibla.core

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackerTest {
    private val field = Magnetic.field(LatLon(52.52, 13.405), 0.0, 2026.98)
    private val clean = CompassSample(field.strength, field.dip, 2.0, null, true, null)
    private fun Tracker.at(s: Double, compass: Double?, yaw: Double?, sample: CompassSample? = clean) =
        update(Tick(s, compass, yaw, sample), field, 0.0, true)

    @Test fun turningThePhoneIsNotInterference() {
        val t = Tracker()
        for (i in 0..200) assertEquals(Level.GOOD, t.at(i * 0.05, norm360(100.0 + i), norm360(40.0 + i)).reading.level)
    }

    @Test fun holdsTheDirectionWhenTheCompassSwingsThenGivesUp() {
        val t = Tracker()
        for (i in 0..100) t.at(i * 0.05, 100.0, 40.0)
        // The field strength looks normal, but the compass moved 30 degrees and the gyroscope did not.
        for (i in 101..400) {
            val r = t.at(i * 0.05, 130.0, 40.0)
            assertEquals(Source.HELD, r.source)
            assertTrue(abs(turn(100.0, r.heading!!)) < 1)
            assertTrue(!Quality.aligned(r.reading, 0.0))
        }
        val late = t.at(200.0, 130.0, 40.0)
        assertEquals(Source.COMPASS, late.source); assertEquals(Level.BAD, late.reading.level)
        assertEquals(Level.GOOD, t.at(201.0, 101.0, 40.0).reading.level) // the magnet is gone
    }

    @Test fun alignmentIgnoresTheMagnetAndExpires() {
        val t = Tracker()
        t.align(200.0, 10.0, 0.0, 3.0)
        val broken = clean.copy(strength = 300.0)
        val r = t.at(5.0, 17.0, 50.0, broken)
        assertEquals(240.0, r.heading!!, 1e-9); assertEquals(Level.GOOD, r.reading.level)
        assertEquals(Level.BAD, t.at(121.0, 17.0, 50.0, broken).reading.level)
    }

    @Test fun missingSensors() {
        val t = Tracker()
        assertEquals(Problem.NO_COMPASS, t.at(0.0, null, 5.0, null).reading.problem)
        assertEquals(Level.GOOD, t.at(1.0, 90.0, null).reading.level) // no gyroscope: compass only
    }
}
