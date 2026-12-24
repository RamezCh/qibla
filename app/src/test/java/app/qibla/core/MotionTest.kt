package app.qibla.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    private fun Motion.turn(from: Double, axis: Int, degreesPerSecond: Double, seconds: Double) {
        for (i in 0..(seconds * 50).toInt()) onGyro(from + i * 0.02, DoubleArray(3) { if (it == axis) degreesPerSecond * DEG * (if (i / 50 % 2 == 0) 1 else -1) else 0.0 })
    }

    @Test fun eachAxisCountsOnItsOwn() {
        val m = Motion(); m.turn(0.0, 2, 90.0, 7.0)
        assertEquals(1f, m.progress[0], 0f); assertEquals(0f, m.progress[1], 0f); assertTrue(!m.done)
        m.turn(8.0, 0, 90.0, 7.0); m.turn(16.0, 1, 90.0, 7.0); assertTrue(m.done)
        m.reset(); assertEquals(listOf(0f, 0f, 0f), m.progress)
    }

    @Test fun anUnsteadyHandDoesNotCount() { val m = Motion(); m.turn(0.0, 2, 10.0, 200.0); assertEquals(0f, m.progress[0], 0f) }
}
