package app.qibla.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SteadyPlaceTest {
    private val a = LatLon(52.5200, 13.4050)
    private val b = LatLon(52.5222, 13.4050) // about 245 m away
    private fun moves(fixes: List<Fix>): Pair<Int, Fix> {
        val s = SteadyPlace(); var n = 0; var last: Fix? = null
        for (f in fixes) { val r = s.offer(f); if (last != null && r.at != last.at) n++; last = r }
        return n to last!!
    }

    @Test fun staysPutWhenTwoPlacesAlternate() {
        val (n, end) = moves((0..300).map { Fix(if (it % 2 == 0) a else b, if (it % 2 == 0) 20.0 else 18.0, it * 2.0) })
        assertEquals(0, n); assertEquals(a, end.at)
        assertTrue(end.error > 200) // and it admits the doubt
    }

    @Test fun doesNotKeepFlippingBetweenBursts() {
        // Ten minutes of 20 seconds here, 20 seconds there.
        val (n, _) = moves((0..300).map { Fix(if (it / 10 % 2 == 0) a else b, 20.0, it * 2.0) })
        assertTrue("moved $n times", n <= 1)
    }

    @Test fun takesABetterReportAndIgnoresAWorseOne() {
        val s = SteadyPlace()
        s.offer(Fix(b, 400.0, 0.0))
        assertEquals(a, s.offer(Fix(a, 10.0, 2.0)).at)
        assertEquals(a, s.offer(Fix(b, 400.0, 4.0)).at)
        assertEquals(10.0, s.offer(Fix(a, 12.0, 6.0)).error, 0.0)
    }

    @Test fun followsRealTravel() {
        val s = SteadyPlace(); var last: Fix? = null; var end = a
        for (i in 0..60) { end = LatLon(a.lat + i * 0.0004, a.lon); last = s.offer(Fix(end, 10.0, i * 2.0)) } // about 80 km/h
        assertTrue(Geo.inverse(last!!.at, end).distance < 300)
        for (i in 61..80) last = s.offer(Fix(end, 10.0, i * 2.0))
        assertTrue(Geo.inverse(last!!.at, end).distance < 40)
    }

    @Test fun startsAgainAfterABreak() {
        val s = SteadyPlace(); s.offer(Fix(a, 5.0, 0.0))
        assertEquals(b, s.offer(Fix(b, 50.0, 100.0)).at)
    }
}
