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
import android.provider.Settings
import android.location.LocationRequest
import android.os.Build
import app.qibla.core.Age
import app.qibla.core.Fix
import app.qibla.core.LatLon
import app.qibla.core.SteadyPlace
import java.text.Normalizer
import java.util.Locale

/** AGED was current earlier in this visit, but no newer report came. PINNED was set by hand on the map. */
enum class PlaceKind { FIX, AGED, CITY, PINNED }

/** [fixedAt] is on the clock that counts since the phone started, so changing the time doesn't matter. */
data class Place(val at: LatLon, val errorMetres: Double, val kind: PlaceKind, val fixedAt: Long, val name: String? = null)

data class City(val name: String, val country: String, val at: LatLon, val arabic: List<String> = emptyList(), val german: String? = null, val others: List<String> = emptyList()) {
    /** Lower case without accents, so "sao" finds São Paulo. */
    val key = plain(name)
    private val arabicKeys = arabic.map(::plain)
    private val germanKey = german?.takeIf(String::isNotEmpty)?.let(::plain)
    private val otherKeys = others.map(::plain)

    /** The name to show for this search, or null when it does not match. An Arabic, Urdu, Hindi or Bengali search shows the spelling that matched. */
    fun match(q: String, language: String = "en"): String? {
        val own = when (language) { "ar" -> arabic.firstOrNull(); "de" -> german?.takeIf(String::isNotEmpty); "bn" -> others.firstOrNull { it[0] in '\u0980'..'\u09FF' }; "hi" -> others.firstOrNull { it[0] in '\u0900'..'\u097F' }; else -> null } ?: name
        if (key.startsWith(q) || germanKey?.startsWith(q) == true) return own
        arabicKeys.indexOfFirst { it.startsWith(q) }.takeIf { it >= 0 }?.let { return arabic[it] }
        // Another Latin name, such as Londra, finds the city but shows its usual name.
        return otherKeys.indexOfFirst { it.startsWith(q) }.takeIf { it >= 0 }?.let { others[it].takeIf { o -> o[0].code >= 0x600 && o[0].code < 0x1E00 } ?: own }
    }
}

private val MARKS = Regex("\\p{Mn}+")

fun plain(s: String): String =
    (if (s.all { it.code < 128 }) s else Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "")).lowercase(Locale.ROOT)
        // Turkish has an i without a dot.
        .replace('ı', 'i')
        // Arabic and Urdu spellings that people mix, or that keyboards write with different letters.
        .replace('ک', 'ك').replace('ی', 'ي').replace('ہ', 'ه').replace('ھ', 'ه')
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي').replace("ـ", "")

/**
 * Location from the phone itself (GPS works without internet) or a chosen city. The phone's location is kept in memory only.
 * A chosen city is written to storage only after the person has agreed to it.
 */
class Places(private val context: Context) {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var listener: LocationListener? = null
    private var steady = SteadyPlace()
    private val heard = mutableMapOf<Int, Double>()

    init { context.deleteSharedPreferences("place") } // versions up to 0.7 stored the last location

    /** Satellite time minus time since the phone started, so a change of the phone's clock doesn't matter. */
    private var satelliteMinusUptime: Long? = null

    /** The time for the sun and moon positions: from satellites if heard, otherwise the phone's clock. */
    fun now() = satelliteMinusUptime?.let { it + SystemClock.elapsedRealtime() } ?: System.currentTimeMillis()

    /** The clock was set by hand and no satellite has confirmed it. A wrong time gives a wrong sun and moon direction. */
    fun clockUnsure() = satelliteMinusUptime == null && Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME, 1) == 0

    fun switchedOn() = Build.VERSION.SDK_INT < 28 || manager.isLocationEnabled

    /** Largest cities first. Data: GeoNames, CC BY 4.0. */
    val cities: List<City> by lazy {
        context.assets.open("cities.tsv").bufferedReader().useLines { lines ->
            lines.map { it.split('\t') }.map { City(it[0], it[1], LatLon(it[2].toDouble(), it[3].toDouble()), it[4].split('|').filter(String::isNotEmpty), it.getOrNull(5), it.getOrNull(6)?.split('|').orEmpty().filter(String::isNotEmpty)) }.toList()
        }
    }

    fun allowed() = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun choose(city: City) = Place(city.at, CITY_ERROR, PlaceKind.CITY, SystemClock.elapsedRealtime(), city.name)

    private val store = context.getSharedPreferences("city", Context.MODE_PRIVATE)

    /** The city the person agreed to keep. */
    fun savedCity(): City? = store.getString("city", null)?.split('\t')?.takeIf { it.size == 3 }?.let { (name, lat, lon) ->
        City(name, "", LatLon(lat.toDoubleOrNull() ?: return null, lon.toDoubleOrNull() ?: return null))
    }

    fun save(name: String, at: LatLon) = store.edit().putString("city", "$name\t${at.lat}\t${at.lon}").apply()

    fun removeSaved() = store.edit().clear().apply()

    fun forget() { steady = SteadyPlace(); heard.clear() }

    @SuppressLint("MissingPermission")
    fun start(onPlace: (Place) -> Unit) {
        stop()
        if (!allowed()) return
        fun offer(l: Location) {
            val fixedAt = l.elapsedRealtimeNanos / 1_000_000
            val age = SystemClock.elapsedRealtime() - fixedAt
            if (l.provider == LocationManager.GPS_PROVIDER && l.time > 0 && age >= 0) satelliteMinusUptime = l.time - fixedAt
            // An old location is never shown, not even while waiting for a new one: it may be far from here.
            if (!l.hasAccuracy() || Age.ofNew(fixedAt, SystemClock.elapsedRealtime()) == null) return
            // One source at a time: the phone's own combination first, then satellites, then Wi-Fi and cell towers.
            val seconds = l.elapsedRealtimeNanos / 1e9
            val rank = when (l.provider) { "fused" -> 0; LocationManager.GPS_PROVIDER -> 1; else -> 2 }
            heard[rank] = seconds
            if (heard.any { (r, s) -> r < rank && seconds - s < 30 }) return
            val f = steady.offer(Fix(LatLon(l.latitude, l.longitude), l.accuracy.toDouble(), seconds))
            onPlace(Place(f.at, f.error, PlaceKind.FIX, fixedAt))
        }
        val providers = manager.allProviders.filter { it != LocationManager.PASSIVE_PROVIDER }
        providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.elapsedRealtimeNanos }?.let(::offer)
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

    private companion object { const val CITY_ERROR = 15_000.0 }
}
