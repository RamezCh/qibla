package app.qibla.core

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    private fun angle(expected: Double, actual: Double, tol: Double, msg: String = "") =
        assertTrue("$msg expected $expected got $actual", abs(turn(expected, actual)) <= tol)

    @Test fun geodesicMatchesPublishedVincentyExample() {
        // Geoscience Australia's Flinders Peak to Buninyong example.
        val r = Geo.inverse(LatLon(-37.95103341666667, 144.42486788888888), LatLon(-37.65282113888889, 143.92649552777777))
        angle(306.86815833, r.azimuth, 1e-4)
        assertEquals(54972.271, r.distance, 0.05)
    }

    @Test fun qiblaSpecialPlaces() {
        angle(180.0, Geo.qibla(LatLon(40.0, 39.8262)).azimuth, 1e-6)
        angle(0.0, Geo.qibla(LatLon(-10.0, 39.8262)).azimuth, 1e-6)
        // Either side of the date line must agree.
        angle(Geo.qibla(LatLon(10.0, 179.9999)).azimuth, Geo.qibla(LatLon(10.0, -179.9999)).azimuth, 0.01)
        // From the south pole every direction is north; the Kaaba lies along its own meridian.
        angle(39.8262, Geo.qibla(LatLon(-89.9999999, 0.0)).azimuth, 0.01)
        assertEquals(0.0, Geo.qibla(Geo.KAABA).distance, 0.0)
        assertTrue(Geo.qibla(LatLon(-21.4225, -140.1738)).azimuth.isFinite()) // antipode
        // 100 m north of the Kaaba
        val near = Geo.qibla(LatLon(21.4225 + 100 / 110700.0, 39.8262))
        angle(180.0, near.azimuth, 1e-6); assertEquals(100.0, near.distance, 0.5)
    }

    @Test fun locationErrorMattersOnlyNearTheKaaba() {
        assertTrue(Geo.bearingUncertainty(4_000_000.0, 5000.0) < 0.1)
        assertTrue(Geo.bearingUncertainty(100.0, 30.0) > 15)
        assertEquals(180.0, Geo.bearingUncertainty(10.0, 30.0), 0.0)
    }

    @Test fun magneticModelMatchesEveryNoaaTestValue() {
        val rows = javaClass.getResource("/wmm2025_test_values.txt")!!.readText().lines()
            .filter { it.isNotBlank() && !it.startsWith("#") }.map { l -> l.trim().split(Regex("\\s+")).map { it.toDouble() } }
        assertTrue(rows.size >= 100)
        for (r in rows) {
            val f = Magnetic.field(LatLon(r[2], r[3]), r[1], r[0])
            angle(r[4], f.declination, 0.011, "D $r"); angle(r[5], f.dip, 0.011, "I $r")
            assertEquals("H $r", r[6] / 1000, f.horizontal, 0.0002)
            assertEquals("F $r", r[10] / 1000, f.strength, 0.0002)
        }
    }

    @Test fun modelDates() {
        assertEquals(2025.0, Magnetic.decimalYear(1735689600000), 1e-9)
        assertTrue(Magnetic.isCurrent(2026.98)); assertTrue(!Magnetic.isCurrent(2030.0))
    }

    private fun ms(jd: Double) = ((jd - 2440587.5) * 86400000).toLong()

    private fun sky(at: LatLon, moon: Boolean, vararg rows: Triple<Double, Double, Double>) = rows.forEach { (jd, az, alt) ->
        val p = if (moon) Sky.moon(at, ms(jd)) else Sky.sun(at, ms(jd))
        assertEquals("alt $jd", alt, p.altitude, 0.03)
        angle(az, p.azimuth, 0.03 / kotlin.math.cos(alt * DEG), "az $jd")
    }

    @Test fun sunAndMoonMatchJplHorizons() {
        val sydney = LatLon(-33.8688, 151.2093); val berlin = LatLon(52.52, 13.405)
        sky(sydney, false, Triple(2461398.0, 209.372251, -26.593771), Triple(2461400.25, 125.622739, -8.422036),
            Triple(2461583.125, 123.766072, -72.843102), Triple(2462500.75, 264.677347, 36.441572))
        sky(sydney, true, Triple(2461398.0, 19.256785, 24.841498), Triple(2461400.25, 324.457536, 23.556001),
            Triple(2461583.125, 73.823692, 17.169532), Triple(2462500.75, 231.125683, -22.197410))
        sky(berlin, true, Triple(2461398.0, 20.092422, -8.463499), Triple(2461400.25, 66.222675, 9.344110),
            Triple(2461583.125, 331.773508, -31.991235), Triple(2462500.75, 172.861934, 19.825569))
        assertEquals(0.9935, Sky.moonIllumination(ms(2461398.0)), 0.005)
        assertEquals(0.5516, Sky.moonIllumination(ms(2461583.125)), 0.01)
    }

    private val field = Magnetic.field(LatLon(52.52, 13.405), 0.0, 2026.98)
    private fun sample(strength: Double = field.strength, dip: Double = field.dip, tilt: Double = 3.0,
        calibrated: Boolean = true, gyro: Double? = 0.0) = CompassSample(strength, dip, tilt, null, calibrated, gyro)
    private fun read(s: CompassSample?, bearing: Double = 0.0, current: Boolean = true) = Quality.compass(s, field, bearing, current)

    @Test fun cleanReadingIsGood() {
        val r = read(sample()); assertEquals(Level.GOOD, r.level)
        assertTrue(r.error >= Quality.SENSOR_FLOOR)
        assertTrue(Quality.aligned(r, 2.0)); assertTrue(!Quality.aligned(r, 4.0))
    }

    @Test fun greenNeverAppearsOnABadReading() {
        val bad = listOf(
            null, sample(strength = field.strength * 1.5), sample(strength = field.strength * 0.6),
            sample(dip = field.dip - 20), sample(tilt = 60.0), sample(calibrated = false), sample(gyro = 12.0), sample(gyro = -12.0), sample().copy(lag = 25.0),
        ).map { read(it) } + read(sample(), bearing = 25.0) + read(sample(), current = false) +
            Quality.carried(3.0, 121.0, 0.0) + Quality.carried(3.0, 1.0, 20.0) + Quality.carried(3.0, 1.0, 0.0, tilt = 60.0)
        bad.forEach { assertNotEquals("$it", Level.GOOD, it.level); assertTrue(!Quality.aligned(it, 0.0)) }
    }

    @Test fun carriedDirectionDecays() {
        assertEquals(Level.GOOD, Quality.carried(3.0, 5.0, 0.0).level)
        assertTrue(Quality.carried(3.0, 100.0, 0.0).error > Quality.carried(3.0, 5.0, 0.0).error)
    }

    private val base = Conditions(Level.BAD, -20.0, -20.0, 0.0, mapReady = false, preciseLocation = true)

    @Test fun adviceFitsConditions() {
        fun m(c: Conditions) = Recommend.advise(c)
        assertEquals(Method.COMPASS, m(base.copy(compass = Level.GOOD, sunAltitude = 30.0)).method)
        assertEquals(Method.SUN, m(base.copy(sunAltitude = 30.0, mapReady = true)).method)
        assertEquals(Method.MAP, m(base.copy(sunAltitude = 80.0, mapReady = true)).method)
        assertEquals(Method.MOON, m(base.copy(moonAltitude = 30.0, moonLit = 0.9)).method)
        assertEquals(Method.MOON, m(base.copy(moonAltitude = 30.0, moonLit = 0.9, mapReady = true, preciseLocation = false)).method)
        assertEquals(Why.MOVE_AWAY, m(base.copy(moonAltitude = 30.0, moonLit = 0.02)).why)
        assertEquals(Why.MOVE_AWAY, m(base).why)
    }
}
