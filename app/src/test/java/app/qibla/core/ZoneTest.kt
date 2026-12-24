package app.qibla.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoneTest {
    @Test fun onlyAwayFromMakkah() {
        fun applies(lat: Double, lon: Double) = Zone.hanafiApplies(Geo.inverse(LatLon(lat, lon), Geo.KAABA).distance)
        assertTrue(applies(52.52, 13.405)); assertTrue(applies(21.4858, 39.1925)) // Berlin, Jeddah
        assertFalse(applies(21.4133, 39.8933)) // Mina
    }
}
