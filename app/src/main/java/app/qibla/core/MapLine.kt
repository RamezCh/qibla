package app.qibla.core

import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sqrt

/** Something on the map that the phone can be lined up with. [error] is an estimate in degrees. */
data class MapLine(val from: LatLon, val to: LatLon, val bearing: Double, val length: Double, val error: Double) {
    fun flipped() = copy(from = to, to = from, bearing = norm360(bearing + 180))
}

object MapLines {
    /** Map tiles store positions to about half a metre, which matters for short walls. */
    private const val POSITION_ERROR = 0.6
    private const val AIM_ERROR = 3.0
    const val MIN_WALL = 6.0
    private const val STRAIGHT = 1.5

    /** The straight street or wall piece closest to [tap], within [reachMetres]. */
    fun nearest(tap: LatLon, shapes: List<List<LatLon>>, reachMetres: Double): MapLine? =
        shapes.asSequence().flatMap { s -> (0 until s.size - 1).asSequence().map { Triple(s, it, distance(tap, s[it], s[it + 1])) } }
            .filter { it.third <= reachMetres }
            .sortedBy { it.third }
            .firstNotNullOfOrNull { (s, i, _) -> straight(s, i) }

    /** Follow the shape both ways from piece [i] while it stays straight: a longer line gives a better bearing. */
    private fun straight(s: List<LatLon>, i: Int): MapLine? {
        val b = Geo.inverse(s[i], s[i + 1]).azimuth
        fun same(j: Int) = kotlin.math.abs(turn(b, Geo.inverse(s[j], s[j + 1]).azimuth)) < STRAIGHT
        var from = i; var to = i + 1
        while (to < s.size - 1 && same(to)) to++
        while (from > 0 && same(from - 1)) from--
        return line(s[from], s[to])
    }

    /** From you to something you can see. Better the farther away it is. */
    fun landmark(you: LatLon, target: LatLon, locationError: Double): MapLine? {
        val b = Geo.inverse(you, target)
        val e = Geo.bearingUncertainty(b.distance, sqrt(locationError * locationError + 9.0))
        return if (e > 15) null else MapLine(you, target, b.azimuth, b.distance, hypot(e, AIM_ERROR))
    }

    private fun line(a: LatLon, b: LatLon): MapLine? {
        val g = Geo.inverse(a, b)
        if (g.distance < MIN_WALL) return null
        return MapLine(a, b, g.azimuth, g.distance, hypot(atan(POSITION_ERROR * 1.4 / g.distance) / DEG, AIM_ERROR))
    }

    private fun distance(p: LatLon, a: LatLon, b: LatLon): Double {
        val kx = 111320 * cos(p.lat * DEG); val ky = 110574.0
        val ax = turn(p.lon, a.lon) * kx; val ay = (a.lat - p.lat) * ky
        val dx = turn(p.lon, b.lon) * kx - ax; val dy = (b.lat - p.lat) * ky - ay
        val l2 = dx * dx + dy * dy
        val t = if (l2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / l2).coerceIn(0.0, 1.0)
        return hypot(ax + t * dx, ay + t * dy)
    }
}
