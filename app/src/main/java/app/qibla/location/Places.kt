package app.qibla.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.SystemClock
import android.location.LocationRequest
import android.os.Build
import app.qibla.core.Fix
import app.qibla.core.LatLon
import app.qibla.core.SteadyPlace
import java.text.Normalizer
import java.util.Locale

/** PINNED was set by hand on the map. */
enum class PlaceKind { FIX, SAVED, CITY, PINNED }

data class Place(val at: LatLon, val errorMetres: Double, val kind: PlaceKind, val epochMillis: Long, val name: String? = null)

data class City(val name: String, val country: String, val at: LatLon, val arabic: List<String> = emptyList()) {
    /** Lower case without accents, so "sao" finds São Paulo. */
    val key = plain(name)
    private val arabicKeys = arabic.map(::plain)

    /** The name to show for this search, or null when it does not match. An Arabic search shows the spelling that matched. */
    fun match(q: String, inArabic: Boolean = false): String? {
        if (key.startsWith(q)) return if (inArabic) arabic.firstOrNull() ?: name else name
        return arabicKeys.indexOfFirst { it.startsWith(q) }.takeIf { it >= 0 }?.let { arabic[it] }
    }
}

private val MARKS = Regex("\\p{Mn}+")

fun plain(s: String): String =
    (if (s.all { it.code < 128 }) s else Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "")).lowercase(Locale.ROOT)
        // Arabic spellings that people mix.
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي').replace("ـ", "")

/** Location from the phone itself (GPS works without internet), the last saved one, or a chosen city. */
class Places(private val context: Context) {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val store = context.getSharedPreferences("place", Context.MODE_PRIVATE)
    private var listener: LocationListener? = null
    private val steady = SteadyPlace()
    private val heard = mutableMapOf<Int, Double>()

    /** Satellite time minus the phone's clock. The sun and moon positions depend on the time. */
    var clockOffsetMillis = 0L
        private set

    /** Largest cities first. Data: GeoNames, CC BY 4.0. */
    val cities: List<City> by lazy {
        context.assets.open("cities.tsv").bufferedReader().useLines { lines ->
            lines.map { it.split('\t') }.map { City(it[0], it[1], LatLon(it[2].toDouble(), it[3].toDouble()), it[4].split('|').filter(String::isNotEmpty)) }.toList()
        }
    }

    fun allowed() = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun remembered(): Place? {
        if (!store.contains("lat")) return null
        val city = store.getString("name", null)
        return Place(
            LatLon(Double.fromBits(store.getLong("lat", 0)), Double.fromBits(store.getLong("lon", 0))),
            store.getFloat("error", 0f).toDouble(), if (city != null) PlaceKind.CITY else PlaceKind.SAVED,
            store.getLong("time", 0), city,
        )
    }

    fun choose(city: City) = Place(city.at, CITY_ERROR, PlaceKind.CITY, System.currentTimeMillis(), city.name).also(::save)

    fun forgetCity() { if (store.contains("name")) store.edit().clear().apply() }

    @SuppressLint("MissingPermission")
    fun start(onPlace: (Place) -> Unit) {
        stop()
        if (!allowed()) return
        fun offer(l: Location) {
            if (l.provider == LocationManager.GPS_PROVIDER && l.time > 0) {
                val age = (SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000
                if (age in 0..600_000) clockOffsetMillis = l.time + age - System.currentTimeMillis()
            }
            if (!l.hasAccuracy()) return
            // One source at a time: the phone's own combination first, then satellites, then Wi-Fi and cell towers.
            val seconds = l.elapsedRealtimeNanos / 1e9
            val rank = when (l.provider) { "fused" -> 0; LocationManager.GPS_PROVIDER -> 1; else -> 2 }
            heard[rank] = seconds
            if (heard.any { (r, s) -> r < rank && seconds - s < 30 }) return
            val f = steady.offer(Fix(LatLon(l.latitude, l.longitude), l.accuracy.toDouble(), seconds))
            val kind = if (System.currentTimeMillis() - l.time < 10 * 60_000) PlaceKind.FIX else PlaceKind.SAVED
            onPlace(Place(f.at, f.error, kind, l.time).also(::save))
        }
        val providers = manager.allProviders.filter { it != LocationManager.PASSIVE_PROVIDER }
        providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }?.let(::offer)
        val l = object : LocationListener {
            override fun onLocationChanged(location: Location) = offer(location)
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
            @Deprecated("Needed before Android 10") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) = Unit
        }
        listener = l
        // GPS needs the precise permission; without it the call throws and the other providers still work.
        providers.forEach {
            runCatching {
                if (Build.VERSION.SDK_INT >= 31) manager.requestLocationUpdates(
                    it, LocationRequest.Builder(2000L).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build(), context.mainExecutor, l,
                ) else manager.requestLocationUpdates(it, 2000L, 0f, l, context.mainLooper)
            }
        }
    }

    fun stop() { listener?.let(manager::removeUpdates); listener = null }

    private fun save(p: Place) = store.edit().clear()
        .putLong("lat", p.at.lat.toRawBits()).putLong("lon", p.at.lon.toRawBits())
        .putFloat("error", p.errorMetres.toFloat()).putLong("time", p.epochMillis)
        .apply { if (p.name != null) putString("name", p.name) }.apply()

    private companion object { const val CITY_ERROR = 15_000.0 }
}
