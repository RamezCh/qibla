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

class AgeTest {
    private val hour = 3_600_000L

    @Test fun lastNightsLocationIsNeverUsed() {
        val now = 100 * hour
        assertEquals(null, Age.ofNew(now - 15 * hour, now)); assertEquals(null, Age.ofNew(now - 3 * 60_000, now))
        assertEquals(20_000L, Age.ofNew(now - 20_000, now)); assertEquals(0L, Age.ofNew(now + 200, now))
        assertEquals(null, Age.ofNew(now + hour, now)) // counted from before the phone restarted
    }
}

class ReviewTest {
    private val field = Magnetic.field(LatLon(52.52, 13.405), 0.0, 2026.98)
    private val clean = CompassSample(field.strength, field.dip, 2.0, null, true, null)

    @Test fun missingGyroscopeReadingsEndTheDirection() {
        val i = Inertial(); i.onAccel(0.0, doubleArrayOf(0.0, 0.0, 9.81))
        for (k in 0..50) i.onGyro(k * 0.02, DoubleArray(3))
        assertEquals(0, i.breaks); i.onGyro(1.5, DoubleArray(3)); assertEquals(1, i.breaks)
        val t = Tracker(); t.align(200.0, 10.0, 0.0, 3.0, 0)
        fun level(breaks: Int) = t.update(Tick(1.0, null, 10.0, null, breaks = breaks), field, 0.0, true).reading.level
        assertEquals(Level.GOOD, level(0)); assertEquals(Level.BAD, level(1))
    }

    @Test fun noGreenWhenAGoodCompassContradicts() {
        for ((compass, green) in listOf(110.0 to true, 280.0 to false, 135.0 to false)) {
            val t = Tracker(); t.align(100.0, 0.0, 0.0, 3.0)
            assertEquals(green, Quality.aligned(t.update(Tick(1.0, compass, 0.0, clean), field, 0.0, true).reading, 0.0))
        }
        val t = Tracker(); t.align(100.0, 0.0, 0.0, 3.0) // a disturbed compass has no say
        assertTrue(Quality.aligned(t.update(Tick(1.0, 280.0, 0.0, clean.copy(strength = 300.0)), field, 0.0, true).reading, 0.0))
    }

    @Test fun wallsInsideABlockAreNotOuterWalls() {
        fun box(w: Double, e: Double) = listOf(listOf(LatLon(52.0, w), LatLon(52.0003, w), LatLon(52.0003, e), LatLon(52.0, e), LatLon(52.0, w)))
        val both = listOf(box(13.0, 13.0006), box(13.0006, 13.0012)) // two houses, or one cut at a tile edge
        assertEquals(null, MapLines.outerWall(LatLon(52.00015, 13.0006), both, 5.0))
        assertEquals(90.0, MapLines.outerWall(LatLon(52.00015, 13.0012), both, 5.0)!!.bearing, 0.1)
    }
}

class AlignmentTest {
    private val field = Magnetic.field(LatLon(52.52, 13.405), 0.0, 2026.98)
    private val clean = CompassSample(field.strength, field.dip, 2.0, null, true, null)

    @Test fun doubleCheckReportsHowFarTheCompassIsOff() {
        val t = Tracker(); t.align(100.0, 0.0, 0.0, 3.0)
        val r = t.update(Tick(1.0, 125.0, 0.0, clean), field, 0.0, true)
        assertEquals(25.0, r.compassDifference!!, 1e-9); assertEquals(100.0, r.heading!!, 1e-9)
        assertEquals(4.0, t.align(104.0, 0.0, 5.0, 3.0)!!, 1e-9)
        assertEquals(null, Tracker().align(1.0, 0.0, 0.0, 3.0))
    }

    @Test fun nearestWallAndFlip() {
        val square = listOf(LatLon(52.0, 13.0), LatLon(52.001, 13.0), LatLon(52.001, 13.002), LatLon(52.0, 13.002), LatLon(52.0, 13.0))
        val west = MapLines.nearest(LatLon(52.0005, 13.0001), listOf(square), 20.0)!!
        assertEquals(0.0, turn(0.0, west.bearing), 0.01); assertEquals(180.0, west.flipped().bearing, 0.01)
        val north = MapLines.nearest(LatLon(52.00098, 13.001), listOf(square), 20.0)!!
        assertEquals(90.0, north.bearing, 0.01)
        assertEquals(null, MapLines.nearest(LatLon(52.01, 13.0), listOf(square), 20.0))
        assertTrue(MapLines.nearest(LatLon(52.0, 13.0), listOf(listOf(LatLon(52.0, 13.0), LatLon(52.00002, 13.0))), 20.0) == null)
    }

    @Test fun straightPiecesAreJoinedButNotRoundCorners() {
        val street = listOf(LatLon(52.0, 13.0), LatLon(52.001, 13.0), LatLon(52.002, 13.0), LatLon(52.002, 13.003))
        val l = MapLines.nearest(LatLon(52.0005, 13.0), listOf(street), 10.0)!!
        assertEquals(222.5, l.length, 1.0); assertEquals(street[2], l.to)
    }

    @Test fun outerWallPointsOutOfTheBuilding() {
        fun b(tap: LatLon, p: List<List<LatLon>>) = MapLines.outerWall(tap, listOf(p), 5.0)?.bearing
        val ring = listOf(LatLon(52.0, 13.0), LatLon(52.0003, 13.0), LatLon(52.0003, 13.0006), LatLon(52.0, 13.0006), LatLon(52.0, 13.0))
        for (r in listOf(ring, ring.reversed())) { // either drawing order
            assertEquals(0.0, turn(0.0, b(LatLon(52.0003, 13.0003), listOf(r))!!), 0.1)
            assertEquals(90.0, b(LatLon(52.00015, 13.0006), listOf(r))!!, 0.1)
            assertEquals(180.0, b(LatLon(52.0, 13.0003), listOf(r))!!, 0.1)
            assertEquals(270.0, b(LatLon(52.00015, 13.0), listOf(r))!!, 0.1)
        }
        // A courtyard wall points into the courtyard.
        val hole = listOf(LatLon(52.0001, 13.0002), LatLon(52.0002, 13.0002), LatLon(52.0002, 13.0004), LatLon(52.0001, 13.0004), LatLon(52.0001, 13.0002))
        assertEquals(180.0, b(LatLon(52.0002, 13.0003), listOf(ring, hole))!!, 0.1)
        assertEquals(null, b(LatLon(52.01, 13.0), listOf(ring)))
    }

    @Test fun streetsGiveADirectionToMatchAndLandmarksATarget() {
        val a = LatLon(52.0, 13.0); val b = LatLon(52.002, 13.0)
        val street = MapLines.nearest(a, listOf(listOf(a, b)), 10.0)!!
        assertEquals(false, street.target); assertTrue(street.arrows().size >= 8)
        assertTrue(street.arrows().all { it.lat > a.lat && it.lat < b.lat })
        val mark = MapLines.landmark(a, LatLon(52.02, 13.0), 10.0)!!
        assertEquals(true, mark.target); assertEquals(emptyList<LatLon>(), mark.arrows())
    }

    @Test fun landmarksNeedDistance() {
        val here = LatLon(52.0, 13.0)
        assertEquals(null, MapLines.landmark(here, LatLon(52.0002, 13.0), 10.0))
        assertTrue(MapLines.landmark(here, LatLon(52.02, 13.0), 10.0)!!.error < 3.5)
    }

    @Test fun skyTargetUsesTheShadowByDayAndNothingInTwilight() {
        val berlin = LatLon(52.52, 13.405); val noon = 1782475200000L // 2026-06-26 12:00 UTC
        val s = SkyTargets.now(berlin, noon)!!
        assertEquals(Method.SUN, s.method)
        assertEquals(180.0, abs(turn(s.heading, Sky.sun(berlin, noon).azimuth)), 1e-6)
        for (h in 0 until 24 * 60) { val ms = noon + h * 3600000L; val x = SkyTargets.now(berlin, ms) ?: continue
            assertTrue(x.altitude >= 5 && x.error < 6)
            if (x.method == Method.MOON) assertTrue(Sky.sun(berlin, ms).altitude < -3) }
    }
}

class CityTest {
    private val munich = app.qibla.location.City("Munich", "DE", LatLon(48.1, 11.6), listOf("ميونخ"), "München")

    @Test fun findsACityByEitherNameAndShowsTheOneForTheLanguage() {
        for (q in listOf("mun", "munich", "munch")) { assertEquals("München", munich.match(q, "de")); assertEquals("Munich", munich.match(q, "en")) }
        assertEquals("ميونخ", munich.match("mun", "ar")); assertEquals(null, munich.match("berlin", "de"))
    }

    @Test fun findsACityByItsNameInOtherLanguages() {
        val cairo = app.qibla.location.City("Cairo", "EG", LatLon(30.0, 31.2), listOf("القاهرة"), "Kairo", listOf("কায়রো", "काहिरा", "قاہرہ", "Kahire", "Le Caire"))
        fun find(q: String, language: String) = cairo.match(app.qibla.location.plain(q), language)
        assertEquals("কায়রো", find("কায়", "bn")); assertEquals("কায়রো", find("cai", "bn")); assertEquals("काहिरा", find("cai", "hi"))
        assertEquals("قاہرہ", find("قاہر", "ur")); assertEquals("Cairo", find("Kahire", "tr")); assertEquals("Cairo", find("le caire", "fr"))
        assertEquals(app.qibla.location.plain("diyarbakir"), app.qibla.location.plain("Diyarbakır"))
    }
}
