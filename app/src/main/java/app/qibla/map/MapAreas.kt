package app.qibla.map

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import app.qibla.core.DEG
import app.qibla.core.Geo
import app.qibla.core.LatLon
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.cos
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.log.Logger
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.Style
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition

sealed interface Saving {
    data object Idle : Saving
    data class Running(val percent: Int) : Saving
    data object Failed : Saving
}

/**
 * Street maps from OpenFreeMap, and areas saved for offline use. OpenFreeMap puts a weekly version in its tile
 * addresses, so each saved area keeps its own copy of the style that points at exactly the tiles it saved.
 */
class MapAreas(private val context: Context) {
    data class Area(val id: String, val center: LatLon)

    private val store = context.getSharedPreferences("areas", Context.MODE_PRIVATE)
    private val userAgent = "QiblaApp/${context.packageManager.getPackageInfo(context.packageName, 0).versionName} (Android; app.qibla)"
    private val _saving = MutableStateFlow<Saving>(Saving.Idle)
    val saving: StateFlow<Saving> = _saving

    private var started = false

    /** Loads the map library. Called on the main thread before a map is shown or saved, and soon after the app opens. */
    fun start() {
        if (started) return
        started = true
        MapLibre.getInstance(context)
        HttpRequestUtil.setOkHttpClient(OkHttpClient.Builder().addInterceptor {
            it.proceed(it.request().newBuilder().header("User-Agent", userAgent).build())
        }.build())
        Logger.setVerbosity(Logger.NONE) // map addresses show where the person is looking
        forgetViewed()
    }

    /** Delete the map pieces kept from looking around. Areas saved on purpose stay. */
    fun forgetViewed() {
        if (started && _saving.value !is Saving.Running) OfflineManager.getInstance(context).clearAmbientCache(null)
    }

    fun areas(): List<Area> = store.all.mapNotNull { (id, v) ->
        val p = (v as? String)?.split(',') ?: return@mapNotNull null
        Area(id, LatLon(p[0].toDouble(), p[1].toDouble()))
    }

    fun saved(at: LatLon): Area? = areas().filter { file(it.id).exists() }
        .minByOrNull { Geo.inverse(at, it.center).distance }?.takeIf { Geo.inverse(at, it.center).distance < HALF_SIZE - 500 }

    fun online(): Boolean {
        val m = context.getSystemService(ConnectivityManager::class.java)
        return m.getNetworkCapabilities(m.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    fun ready(at: LatLon) = saved(at) != null || online()

    /** A saved area works with and without internet, so prefer it. */
    fun style(at: LatLon): Style.Builder =
        saved(at)?.let { Style.Builder().fromJson(file(it.id).readText()) } ?: Style.Builder().fromUri(STYLE)

    fun save(at: LatLon, done: () -> Unit) {
        if (_saving.value is Saving.Running) return
        start()
        _saving.value = Saving.Running(0)
        val id = "area" + System.currentTimeMillis()
        val main = android.os.Handler(context.mainLooper)
        thread {
            val ok = runCatching { file(id).apply { parentFile?.mkdirs() }.writeText(frozenStyle()) }.isSuccess
            main.post { if (ok) download(id, at, done) else fail(id, null) }
        }
    }

    fun remove(area: Area, done: () -> Unit) {
        start()
        store.edit().remove(area.id).apply()
        file(area.id).delete()
        OfflineManager.getInstance(context).listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                offlineRegions?.filter { String(it.metadata) == area.id }?.forEach { it.delete(NoDelete) }
            }
            override fun onError(error: String) = Unit
        })
        done()
    }

    private fun download(id: String, at: LatLon, done: () -> Unit) {
        val dLat = HALF_SIZE / 111_000
        val dLon = dLat / cos(at.lat.coerceIn(-80.0, 80.0) * DEG)
        val box = LatLngBounds.from(at.lat + dLat, at.lon + dLon, at.lat - dLat, at.lon - dLon)
        // The downloader cannot read files, but it takes the style from the map database if it is already there.
        val url = "https://saved-area.invalid/$id.json"
        val now = System.currentTimeMillis() / 1000
        OfflineManager.getInstance(context).putResourceWithUrl(url, file(id).readBytes(), now, now + 10L * 365 * 86400, "", false)
        val d = OfflineTilePyramidRegionDefinition(url, box, 10.0, 14.0, context.resources.displayMetrics.density, false)
        OfflineManager.getInstance(context).createOfflineRegion(d, id.toByteArray(), object : OfflineManager.CreateOfflineRegionCallback {
            override fun onError(error: String) = fail(id, null)
            override fun onCreate(offlineRegion: OfflineRegion) {
                val r = offlineRegion
                val main = android.os.Handler(context.mainLooper)
                val timeout = Runnable { fail(id, r) }
                fun wait() { main.removeCallbacks(timeout); main.postDelayed(timeout, 60_000) }
                wait()
                r.setObserver(object : OfflineRegion.OfflineRegionObserver {
                    override fun onStatusChanged(status: OfflineRegionStatus) {
                        if (_saving.value !is Saving.Running) return
                        wait()
                        if (status.completedResourceSize > MAX_BYTES || status.completedTileCount > MAX_TILES) {
                            main.removeCallbacks(timeout); fail(id, r)
                        } else if (status.isComplete) {
                            main.removeCallbacks(timeout)
                            r.setDownloadState(OfflineRegion.STATE_INACTIVE); r.setObserver(null)
                            store.edit().putString(id, "${at.lat},${at.lon}").apply()
                            _saving.value = Saving.Idle; done()
                        } else {
                            _saving.value = Saving.Running((100 * status.completedResourceCount / status.requiredResourceCount.coerceAtLeast(1)).toInt())
                        }
                    }
                    override fun onError(error: OfflineRegionError) = Unit // retried by the library, or ends in the timeout
                    override fun mapboxTileCountLimitExceeded(limit: Long) { main.removeCallbacks(timeout); fail(id, r) }
                })
                r.setDownloadState(OfflineRegion.STATE_ACTIVE)
            }
        })
    }

    private fun fail(id: String, region: OfflineRegion?) {
        region?.setObserver(null); region?.setDownloadState(OfflineRegion.STATE_INACTIVE); region?.delete(NoDelete)
        file(id).delete()
        _saving.value = Saving.Failed
    }

    private object NoDelete : OfflineRegion.OfflineRegionDeleteCallback {
        override fun onDelete() = Unit
        override fun onError(error: String) = Unit
    }

    private fun frozenStyle(): String {
        val style = JSONObject(fetch(STYLE))
        val sources = style.getJSONObject("sources")
        sources.keys().asSequence().toList().forEach { name ->
            val s = sources.getJSONObject(name)
            if (s.getString("type") != "vector") { sources.remove(name); return@forEach }
            val tiles = JSONObject(fetch(s.getString("url")))
            s.remove("url")
            for (k in listOf("tiles", "minzoom", "maxzoom", "attribution")) if (tiles.has(k)) s.put(k, tiles.get(k))
        }
        val layers = style.getJSONArray("layers")
        val kept = JSONArray()
        for (i in 0 until layers.length()) {
            val l = layers.getJSONObject(i)
            if (l.has("source") && !sources.has(l.getString("source"))) continue
            // One font keeps the download small.
            l.optJSONObject("layout")?.let { if (it.has("text-font")) it.put("text-font", JSONArray(listOf("Noto Sans Regular"))) }
            kept.put(l)
        }
        return style.put("layers", kept).toString()
    }

    private fun fetch(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", userAgent); c.connectTimeout = 15_000; c.readTimeout = 15_000
        return try { c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
    }

    private fun file(id: String) = File(context.filesDir, "areas/$id.json")

    companion object {
        const val STYLE = "https://tiles.openfreemap.org/styles/positron"
        private const val HALF_SIZE = 5_000.0
        // OpenFreeMap's limits for one offline download.
        private const val MAX_BYTES = 50_000_000L
        private const val MAX_TILES = 3_000L
    }
}
