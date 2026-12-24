package app.qibla.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InertialTest {
    private val flat = doubleArrayOf(0.0, 0.0, 9.81)

    /** The field seen by a flat phone with this magnetic heading. */
    private fun field(heading: Double) = doubleArrayOf(-19 * sin(heading * DEG), 19 * cos(heading * DEG), -46.0)
    private fun near(e: Double, a: Double?, tol: Double) = assertTrue("expected $e got $a", a != null && abs(turn(e, a)) <= tol)

    @Test fun turningRightIncreasesYawAndMatchesTheCompass() {
        val s = Inertial(); s.onAccel(0.0, flat); s.onMag(0.0, field(20.0)); s.onGyro(0.0, DoubleArray(3))
        val start = s.yaw!!
        near(20.0, s.directHeading, 1e-6)
        assertEquals(67.56, s.dip!!, 0.1); assertEquals(0.0, s.tilt!!, 1e-6)
        val w = doubleArrayOf(0.0, 0.0, -45 * DEG) // clockwise seen from above
        for (i in 1..100) { val t = i * 0.02; s.onGyro(t, w); s.onAccel(t, flat); s.onMag(t, field(20 + 45 * t)) }
        near(start + 90, s.yaw, 0.01); near(110.0, s.directHeading, 0.01)
    }

    @Test fun aMagnetDoesNotMoveTheYaw() {
        val s = Inertial(); s.onAccel(0.0, flat); s.onGyro(0.0, DoubleArray(3))
        val start = s.yaw!!
        for (i in 1..3000) { val t = i * 0.02; s.onGyro(t, DoubleArray(3), doubleArrayOf(0.0, 0.0, 0.1)); s.onAccel(t, flat); s.onMag(t, doubleArrayOf(40.0, 30.0, -80.0)) }
        near(start, s.yaw, 0.01)
    }

    @Test fun learnsTheZeroOffsetWhileStillThenHoldsForTwoMinutes() {
        val s = Inertial(); val b = doubleArrayOf(0.01, -0.012, 0.015)
        fun run(from: Int, to: Int) { for (i in from..to) { val t = i * 0.02; s.onAccel(t, flat)
            s.onGyro(t, DoubleArray(3) { b[it] + 0.002 * sin(i * (1.3 + it)) }) } }
        run(0, 150); assertTrue(s.settled)
        val start = s.yaw!!
        run(151, 6150); near(start, s.yaw, 0.5)
    }

    @Test fun handTurningIsNotMistakenForAnOffset() {
        val s = Inertial(); s.onAccel(0.0, flat)
        for (i in 0..500) s.onGyro(i * 0.02, doubleArrayOf(0.02 * sin(i * 0.9), 0.0, -0.04 + 0.02 * sin(i * 0.7)))
        assertTrue(!s.settled)
    }

    @Test fun aSlowSteadyTurnIsCountedInFull() {
        // 1.5 degrees per second, smoother than a hand, on a phone that reports its offset.
        for (reported in listOf(doubleArrayOf(0.004, 0.0, -0.003), null)) {
            val b = reported ?: DoubleArray(3)
            val s = Inertial(); s.onAccel(0.0, flat)
            for (i in 0..150) { s.onAccel(i * 0.02, flat); s.onGyro(i * 0.02, b, reported) } // lying still first
            val start = s.yaw!!
            for (i in 151..1150) { s.onAccel(i * 0.02, flat); s.onGyro(i * 0.02, doubleArrayOf(b[0], b[1], b[2] - 1.5 * DEG), reported) }
            near(start + 30, s.yaw, 0.1)
        }
    }

    @Test fun tippingThePhoneKeepsItsHeading() {
        val s = Inertial(); s.onAccel(0.0, flat); s.onGyro(0.0, DoubleArray(3))
        val start = s.yaw!!
        for (i in 1..50) { val t = i * 0.02; val a = 30 * DEG * t // lift the top edge by 30 degrees
            s.onGyro(t, doubleArrayOf(30 * DEG, 0.0, 0.0)); s.onAccel(t, doubleArrayOf(0.0, 9.81 * sin(a), 9.81 * cos(a))) }
        near(start, s.yaw, 0.05); assertEquals(30.0, s.tilt!!, 0.05)
    }
}
