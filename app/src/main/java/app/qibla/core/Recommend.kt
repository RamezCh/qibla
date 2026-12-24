package app.qibla.core

enum class Method { COMPASS, SUN, MOON, MAP }

enum class Why { COMPASS_GOOD, SUN_UP, MOON_UP, MAP_READY, MOVE_AWAY }

data class Advice(val method: Method, val why: Why)

data class Conditions(
    val compass: Level,
    val sunAltitude: Double,
    val moonAltitude: Double,
    val moonLit: Double,
    /** Online, or this area was saved earlier. */
    val mapReady: Boolean,
    /** Location is a real fix, not a chosen city or an old one. */
    val preciseLocation: Boolean,
)

object Recommend {
    private val USABLE_SUN = 5.0..65.0
    private val USABLE_MOON = 5.0..50.0

    fun sunUsable(altitude: Double) = altitude in USABLE_SUN

    /** The moon is hard to see by day or as a thin crescent. */
    fun moonUsable(altitude: Double, lit: Double, sunAltitude: Double) =
        altitude in USABLE_MOON && lit > 0.1 && sunAltitude < -3

    /** The app cannot see clouds or walls, so this is a suggestion; every method stays available. */
    fun advise(c: Conditions): Advice = when {
        c.compass == Level.GOOD -> Advice(Method.COMPASS, Why.COMPASS_GOOD)
        sunUsable(c.sunAltitude) -> Advice(Method.SUN, Why.SUN_UP)
        c.mapReady && c.preciseLocation -> Advice(Method.MAP, Why.MAP_READY)
        moonUsable(c.moonAltitude, c.moonLit, c.sunAltitude) -> Advice(Method.MOON, Why.MOON_UP)
        else -> Advice(Method.COMPASS, Why.MOVE_AWAY)
    }
}

/** What to line the phone up with in the sky, and which way the phone then points. */
data class SkyTarget(val method: Method, val heading: Double, val altitude: Double, val error: Double)

object SkyTargets {
    /** The sun's shadow by day (never the sun itself), the moon at night, or null when neither is usable. */
    fun now(at: LatLon, epochMillis: Long): SkyTarget? = sun(at, epochMillis) ?: moon(at, epochMillis)

    fun sun(at: LatLon, epochMillis: Long): SkyTarget? {
        val sun = Sky.sun(at, epochMillis)
        if (Recommend.sunUsable(sun.altitude)) return SkyTarget(Method.SUN, norm360(sun.azimuth + 180), sun.altitude, aim(3.0, sun.altitude))
        return null
    }

    fun moon(at: LatLon, epochMillis: Long): SkyTarget? {
        val sun = Sky.sun(at, epochMillis)
        val moon = Sky.moon(at, epochMillis)
        if (Recommend.moonUsable(moon.altitude, Sky.moonIllumination(epochMillis), sun.altitude))
            return SkyTarget(Method.MOON, moon.azimuth, moon.altitude, aim(4.0, moon.altitude))
        return null
    }

    /** A small lean of the object or the phone matters more when the light comes from high up. */
    private fun aim(base: Double, altitude: Double) = kotlin.math.hypot(base, 2 * kotlin.math.tan(altitude * DEG))
}
