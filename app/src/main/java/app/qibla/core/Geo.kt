package app.qibla.core

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class LatLon(val lat: Double, val lon: Double)

/** Direction (degrees clockwise from true north) and distance in metres. */
data class Bearing(val azimuth: Double, val distance: Double)

internal const val DEG = Math.PI / 180.0

fun norm360(d: Double): Double = ((d % 360.0) + 360.0) % 360.0

/** Signed smallest turn from [from] to [to]; positive means turn right. */
fun turn(from: Double, to: Double): Double {
    val d = norm360(to - from)
    return if (d > 180.0) d - 360.0 else d
}

object Geo {
    val KAABA = LatLon(21.4225, 39.8262)

    private const val A = 6378137.0
    private const val F = 1 / 298.257223563
    private const val B = A * (1 - F)

    fun qibla(from: LatLon): Bearing = inverse(from, KAABA)

    /** How far the qibla bearing can be off (degrees) because of the location error alone. */
    fun bearingUncertainty(distance: Double, locationErrorMetres: Double): Double =
        if (locationErrorMetres >= distance) 180.0
        else kotlin.math.asin(locationErrorMetres / distance) / DEG

    /** Vincenty's inverse formula on WGS84; falls back to a sphere where it cannot converge (near the antipode). */
    fun inverse(p: LatLon, q: LatLon): Bearing {
        if (abs(p.lat - q.lat) < 1e-12 && abs(p.lon - q.lon) < 1e-12) return Bearing(0.0, 0.0)
        val u1 = atan((1 - F) * tan(p.lat * DEG))
        val u2 = atan((1 - F) * tan(q.lat * DEG))
        val l = turn(p.lon, q.lon) * DEG
        val su1 = sin(u1); val cu1 = cos(u1); val su2 = sin(u2); val cu2 = cos(u2)
        var lam = l
        repeat(200) {
            val sl = sin(lam); val cl = cos(lam)
            val sinSigma = hypot(cu2 * sl, cu1 * su2 - su1 * cu2 * cl)
            val cosSigma = su1 * su2 + cu1 * cu2 * cl
            val sigma = atan2(sinSigma, cosSigma)
            val sinAlpha = if (sinSigma == 0.0) 0.0 else cu1 * cu2 * sl / sinSigma
            val cos2Alpha = 1 - sinAlpha * sinAlpha
            val c2m = if (cos2Alpha < 1e-15) 0.0 else cosSigma - 2 * su1 * su2 / cos2Alpha
            val c = F / 16 * cos2Alpha * (4 + F * (4 - 3 * cos2Alpha))
            val prev = lam
            lam = l + (1 - c) * F * sinAlpha *
                (sigma + c * sinSigma * (c2m + c * cosSigma * (2 * c2m * c2m - 1)))
            if (abs(lam) > Math.PI + 1e-9) return sphere(p, q)
            if (abs(lam - prev) < 1e-12) {
                val uu = cos2Alpha * (A * A - B * B) / (B * B)
                val aa = 1 + uu / 16384 * (4096 + uu * (-768 + uu * (320 - 175 * uu)))
                val bb = uu / 1024 * (256 + uu * (-128 + uu * (74 - 47 * uu)))
                val ds = bb * sinSigma * (c2m + bb / 4 * (cosSigma * (2 * c2m * c2m - 1) -
                    bb / 6 * c2m * (4 * sinSigma * sinSigma - 3) * (4 * c2m * c2m - 3)))
                val az = atan2(cu2 * sin(lam), cu1 * su2 - su1 * cu2 * cos(lam)) / DEG
                return Bearing(norm360(az), B * aa * (sigma - ds))
            }
        }
        return sphere(p, q)
    }

    private fun sphere(p: LatLon, q: LatLon): Bearing {
        val dl = (q.lon - p.lon) * DEG
        val a = p.lat * DEG; val b = q.lat * DEG
        val y = sin(dl) * cos(b)
        val x = cos(a) * sin(b) - sin(a) * cos(b) * cos(dl)
        val z = sin(a) * sin(b) + cos(a) * cos(b) * cos(dl)
        return Bearing(norm360(atan2(y, x) / DEG), 6371008.8 * atan2(sqrt(x * x + y * y), z))
    }
}
