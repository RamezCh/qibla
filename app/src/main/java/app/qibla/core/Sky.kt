package app.qibla.core

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Where a body appears: azimuth from true north, altitude above the horizon (no refraction), both in degrees. */
data class SkyPosition(val azimuth: Double, val altitude: Double)

/** Low-precision sun and moon positions (Meeus, Astronomical Algorithms); far finer than a phone can be aimed. */
object Sky {
    private const val DELTA_T_DAYS = 69.2 / 86400 // TT - UT

    private class Ecliptic(val lon: Double, val lat: Double, val distanceKm: Double)

    fun sun(at: LatLon, epochMillis: Long) = horizontal(sunEcliptic(jd(epochMillis) + DELTA_T_DAYS), at, jd(epochMillis))

    fun moon(at: LatLon, epochMillis: Long) = horizontal(moonEcliptic(jd(epochMillis) + DELTA_T_DAYS), at, jd(epochMillis))

    /** Lit fraction of the moon, 0 (new) to 1 (full). */
    fun moonIllumination(epochMillis: Long): Double {
        val t = jd(epochMillis) + DELTA_T_DAYS
        val s = sunEcliptic(t); val m = moonEcliptic(t)
        return (1 - cos(m.lat * DEG) * cos((m.lon - s.lon) * DEG)) / 2
    }

    private fun jd(ms: Long) = ms / 86400000.0 + 2440587.5

    private fun sunEcliptic(jde: Double): Ecliptic {
        val t = (jde - 2451545.0) / 36525
        val l0 = 280.46646 + 36000.76983 * t + 0.0003032 * t * t
        val m = (357.52911 + 35999.05029 * t - 0.0001537 * t * t) * DEG
        val e = 0.016708634 - 0.000042037 * t
        val c = (1.914602 - 0.004817 * t) * sin(m) + (0.019993 - 0.000101 * t) * sin(2 * m) + 0.000289 * sin(3 * m)
        val r = 1.000001018 * (1 - e * e) / (1 + e * cos(m + c * DEG))
        val om = (125.04 - 1934.136 * t) * DEG
        return Ecliptic(norm360(l0 + c - 0.00569 - 0.00478 * sin(om)), 0.0, r * 149597870.7)
    }

    // D, M, M', F, longitude (1e-6 deg), distance (1e-3 km)
    private val LR = arrayOf(
        intArrayOf(0, 0, 1, 0, 6288774, -20905355), intArrayOf(2, 0, -1, 0, 1274027, -3699111),
        intArrayOf(2, 0, 0, 0, 658314, -2955968), intArrayOf(0, 0, 2, 0, 213618, -569925),
        intArrayOf(0, 1, 0, 0, -185116, 48888), intArrayOf(0, 0, 0, 2, -114332, -3149),
        intArrayOf(2, 0, -2, 0, 58793, 246158), intArrayOf(2, -1, -1, 0, 57066, -152138),
        intArrayOf(2, 0, 1, 0, 53322, -170733), intArrayOf(2, -1, 0, 0, 45758, -204586),
        intArrayOf(0, 1, -1, 0, -40923, -129620), intArrayOf(1, 0, 0, 0, -34720, 108743),
        intArrayOf(0, 1, 1, 0, -30383, 104755), intArrayOf(2, 0, 0, -2, 15327, 10321),
        intArrayOf(0, 0, 1, 2, -12528, 0), intArrayOf(0, 0, 1, -2, 10980, 79661),
        intArrayOf(4, 0, -1, 0, 10675, -34782), intArrayOf(0, 0, 3, 0, 10034, -23210),
        intArrayOf(4, 0, -2, 0, 8548, -21636), intArrayOf(2, 1, -1, 0, -7888, 24208),
        intArrayOf(2, 1, 0, 0, -6766, 30824), intArrayOf(1, 0, -1, 0, -5163, -8379),
        intArrayOf(1, 1, 0, 0, 4987, -16675), intArrayOf(2, -1, 1, 0, 4036, -12831),
        intArrayOf(2, 0, 2, 0, 3994, -10445), intArrayOf(4, 0, 0, 0, 3861, -11650),
        intArrayOf(2, 0, -3, 0, 3665, 14403),
    )
    private val BT = arrayOf(
        intArrayOf(0, 0, 0, 1, 5128122), intArrayOf(0, 0, 1, 1, 280602), intArrayOf(0, 0, 1, -1, 277693),
        intArrayOf(2, 0, 0, -1, 173237), intArrayOf(2, 0, -1, 1, 55413), intArrayOf(2, 0, -1, -1, 46271),
        intArrayOf(2, 0, 0, 1, 32573), intArrayOf(0, 0, 2, 1, 17198), intArrayOf(2, 0, 1, -1, 9266),
        intArrayOf(0, 0, 2, -1, 8822), intArrayOf(2, -1, 0, -1, 8216), intArrayOf(2, 0, -2, -1, 4324),
        intArrayOf(2, 0, 1, 1, 4200),
    )

    private fun moonEcliptic(jde: Double): Ecliptic {
        val t = (jde - 2451545.0) / 36525
        val lp = 218.3164477 + 481267.88123421 * t - 0.0015786 * t * t
        val d = 297.8501921 + 445267.1114034 * t - 0.0018819 * t * t
        val m = 357.5291092 + 35999.0502909 * t - 0.0001536 * t * t
        val mp = 134.9633964 + 477198.8675055 * t + 0.0087414 * t * t
        val f = 93.2720950 + 483202.0175233 * t - 0.0036539 * t * t
        val e = 1 - 0.002516 * t - 0.0000074 * t * t
        fun arg(c: IntArray) = (c[0] * d + c[1] * m + c[2] * mp + c[3] * f) * DEG
        fun ecc(c: IntArray) = if (c[1] == 0) 1.0 else e
        val a1 = (119.75 + 131.849 * t) * DEG
        val a3 = (313.45 + 481266.484 * t) * DEG
        val sl = LR.sumOf { it[4] * ecc(it) * sin(arg(it)) } + 3958 * sin(a1) + 1962 * sin((lp - f) * DEG)
        val sr = LR.sumOf { it[5] * ecc(it) * cos(arg(it)) }
        val sb = BT.sumOf { it[4] * ecc(it) * sin(arg(it)) } - 2235 * sin(lp * DEG) + 382 * sin(a3)
        val nut = -0.00478 * sin((125.04 - 1934.136 * t) * DEG)
        return Ecliptic(norm360(lp + sl / 1e6 + nut), sb / 1e6, 385000.56 + sr / 1000)
    }

    private fun horizontal(b: Ecliptic, at: LatLon, jdUt: Double): SkyPosition {
        val t = (jdUt - 2451545.0) / 36525
        val om = (125.04 - 1934.136 * t) * DEG
        val eps = (23.4392911 - 0.0130042 * t + 0.00256 * cos(om)) * DEG
        val l = b.lon * DEG; val bt = b.lat * DEG
        // Equatorial rectangular coordinates, km.
        val x = b.distanceKm * cos(bt) * cos(l)
        val y = b.distanceKm * (cos(bt) * sin(l) * cos(eps) - sin(bt) * sin(eps))
        val z = b.distanceKm * (cos(bt) * sin(l) * sin(eps) + sin(bt) * cos(eps))
        val gst = 280.46061837 + 360.98564736629 * (jdUt - 2451545.0) - 0.00478 * sin(om) * cos(eps)
        val lst = (norm360(gst) + at.lon) * DEG
        val ph = at.lat * DEG
        // Subtract the observer's position: this is the parallax, up to one degree for the moon.
        val n = 6378.137 / kotlin.math.sqrt(1 - 0.00669437999 * sin(ph) * sin(ph))
        val dx = x - n * cos(ph) * cos(lst)
        val dy = y - n * cos(ph) * sin(lst)
        val dz = z - n * (1 - 0.00669437999) * sin(ph)
        val east = -sin(lst) * dx + cos(lst) * dy
        val north = -sin(ph) * cos(lst) * dx - sin(ph) * sin(lst) * dy + cos(ph) * dz
        val up = cos(ph) * cos(lst) * dx + cos(ph) * sin(lst) * dy + sin(ph) * dz
        return SkyPosition(norm360(atan2(east, north) / DEG), asin(up / hypot(hypot(east, north), up)) / DEG)
    }
}
