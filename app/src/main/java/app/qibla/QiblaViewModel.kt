package app.qibla

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.qibla.core.Advice
import app.qibla.core.Age
import app.qibla.core.Bearing
import app.qibla.core.Conditions
import app.qibla.core.Geo
import app.qibla.core.LatLon
import app.qibla.core.Level
import app.qibla.core.Magnetic
import app.qibla.core.MagneticField
import app.qibla.core.Quality
import app.qibla.core.Recommend
import app.qibla.core.Sky
import app.qibla.core.SkyTarget
import app.qibla.core.SkyTargets
import app.qibla.core.Tick
import app.qibla.core.Tracked
import app.qibla.core.Tracker
import app.qibla.core.norm360
import app.qibla.core.turn
import app.qibla.location.City
import app.qibla.location.Place
import app.qibla.location.PlaceKind
import app.qibla.location.Places
import app.qibla.map.MapAreas
import app.qibla.sensors.HeadingSensors
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

data class UiState(
    val place: Place? = null,
    val qibla: Bearing? = null,
    val tracked: Tracked? = null,
    /** Degrees to turn, positive to the right; null when there is no usable heading. */
    val turn: Double? = null,
    val aligned: Boolean = false,
    val locationAllowed: Boolean = false,
    /** Location is switched on in the phone's settings. */
    val locationOn: Boolean = true,
    val clockUnsure: Boolean = false,
    /** The way being set up now; null while the direction is shown. */
    val way: Way? = null,
    val look: Look = Look.ARROW,
    /** The way the direction was set, or null for the compass. */
    val alignedBy: Way? = null,
    /** Whether the map explains and shows the Hanafi area. */
    val zones: Boolean = true,
    /** Whether the introduction was seen or skipped. */
    val toured: Boolean = true,
    /** How far the last alignment was from the one before it. */
    val alignmentDifference: Double? = null,
    val sun: SkyTarget? = null,
    val moon: SkyTarget? = null,
    /** Progress of the three calibration movements while that screen is open. */
    val calibrating: List<Float>? = null,
    val everCalibrated: Boolean = false,
    /** The person agreed that a chosen city is kept on the phone. */
    val keepCity: Boolean = false,
    val savedCity: String? = null,
    val advice: Advice? = null,
    val mapReady: Boolean = false,
    val hasGyroscope: Boolean = true,
    val tilt: Double? = null,
)

/** Ways to set the direction without the compass. */
enum class Way(val sky: Boolean) { ROOM(false), STREET(false), LANDMARK(false), SUN(true), MOON(true) }

/** How the direction is shown. */
enum class Look { ARROW, MAP_2D, MAP_3D }

class QiblaViewModel(app: Application) : AndroidViewModel(app) {
    val places = Places(app)
    val areas by lazy { MapAreas(app) }
    private val sensors = HeadingSensors(app, ::onSensor)
    private val tracker = Tracker()
    private var field: MagneticField? = null
    private var modelCurrent = true
    private var last: Tick? = null
    private var ticker: Job? = null
    /** Where the person was before they set their spot on the map, kept current so removing the spot shows it at once. */
    private var base: Place? = null

    private val looks = app.getSharedPreferences("look", Application.MODE_PRIVATE)

    private val _state = MutableStateFlow(UiState(zones = looks.getBoolean("zones", true), toured = looks.getBoolean("toured", false), everCalibrated = looks.getBoolean("calibrated", false), look = Look.entries.firstOrNull { it.name == looks.getString("look", null) } ?: Look.ARROW, locationAllowed = places.allowed(), hasGyroscope = sensors.hasGyroscope))
    val state: StateFlow<UiState> = _state

    /** Nothing about where the person was outlives a visit to the app, except a city they agreed to save. */
    private fun forget() {
        places.forget(); field = null; base = null; tracker.reset()
        _state.update { it.copy(place = null, qibla = null, way = null, alignedBy = null, alignmentDifference = null, tracked = null, turn = null, aligned = false, sun = null, moon = null, advice = null, mapReady = false, keepCity = false, savedCity = null) }
    }

    fun resume() {
        // The map library takes a moment to load, so that waits until the first screen is there.
        viewModelScope.launch { delay(1500); areas.start() }
        _state.update { it.copy(locationAllowed = places.allowed()) }
        // A saved city shows at once. The phone's own location replaces it as soon as it is found, because the person may have travelled.
        val saved = places.savedCity()
        val opening = _state.value.place == null
        if (saved != null) _state.update { it.copy(keepCity = true, savedCity = saved.name) }
        if (opening && saved != null) setPlace(places.choose(saved))
        if (opening || (_state.value.place?.kind != PlaceKind.CITY && base?.kind != PlaceKind.CITY)) places.start(::located)
        sensors.start()
        ticker = viewModelScope.launch { while (isActive) { refresh(); delay(1000) } }
    }

    /** Things that change slowly: the sky, the connection and the advice. */
    fun refresh() {
        ageLocation()
        val s = _state.value
        _state.update { it.copy(locationOn = places.switchedOn(), clockUnsure = places.clockUnsure()) }
        val place = s.place ?: return
        val now = places.now()
        val sun = Sky.sun(place.at, now); val moon = Sky.moon(place.at, now)
        val ready = areas.ready(place.at)
        val advice = Recommend.advise(Conditions(
            s.tracked?.compass?.level ?: Level.BAD, sun.altitude, moon.altitude, Sky.moonIllumination(now), ready, place.kind == PlaceKind.PINNED || place.kind == PlaceKind.FIX && place.errorMetres < 100,
        ))
        _state.update { it.copy(sun = SkyTargets.sun(place.at, now), moon = SkyTargets.moon(place.at, now), advice = advice, mapReady = ready) }
    }

    /** The location stays while the app is open, but without new reports the screen says how old it is. */
    private fun ageLocation() {
        val p = _state.value.place?.takeIf { it.kind == PlaceKind.FIX } ?: return
        if (SystemClock.elapsedRealtime() - p.fixedAt > Age.TELL) setPlace(p.copy(kind = PlaceKind.AGED))
    }

    /** The app was minimized or closed, or the screen went off. The next visit finds the location again. */
    fun left() = forget()

    /** Keep the chosen city on the phone, after the person agreed, or delete it. */
    fun keepCity(keep: Boolean) {
        if (!keep) places.removeSaved()
        _state.update { it.copy(keepCity = keep, savedCity = null) }
        val p = _state.value.place
        if (keep && p?.kind == PlaceKind.CITY && p.name != null) remember(p.name, p.at)
    }

    private fun remember(name: String, at: LatLon) { places.save(name, at); _state.update { it.copy(savedCity = name) } }

    fun show(look: Look) { looks.edit().putString("look", look.name).apply(); _state.update { it.copy(look = look) } }

    fun toured() { looks.edit().putBoolean("toured", true).apply(); _state.update { it.copy(toured = true) } }

    fun showZones(on: Boolean) { looks.edit().putBoolean("zones", on).apply(); _state.update { it.copy(zones = on) } }

    /** Open the steps for [way], or close them with null. An earlier direction stays until a new one is set. */
    fun setUp(way: Way?) = _state.update { it.copy(way = way, tracked = null, turn = null, aligned = false) }

    fun useCompass() = _state.update { it.copy(way = null, alignedBy = null, tracked = null, turn = null, aligned = false) }

    fun startCalibration() { sensors.motion.reset(); _state.update { it.copy(calibrating = sensors.motion.progress) } }

    fun endCalibration() {
        if (sensors.motion.done || !sensors.hasGyroscope) {
            looks.edit().putBoolean("calibrated", true).apply()
            _state.update { it.copy(everCalibrated = true) }
        }
        _state.update { it.copy(calibrating = null) }
    }

    /** The phone now points at [heading]. */
    fun lineUp(heading: Double, error: Double) {
        val t = last ?: return
        val yaw = t.gyroYaw ?: return
        val difference = tracker.align(heading, yaw, t.seconds, error, t.breaks)
        _state.update { it.copy(alignedBy = it.way, way = null, alignmentDifference = difference) }
    }

    fun pause() {
        sensors.stop(); places.stop(); ticker?.cancel()
        _state.update { it.copy(alignedBy = null, alignmentDifference = null, tracked = null, turn = null, aligned = false) }
        tracker.reset() // the phone may have moved while the gyroscope was off
    }

    fun choose(city: City) {
        places.stop(); base = null; setPlace(places.choose(city))
        if (_state.value.keepCity) remember(city.name, city.at)
        refresh()
    }

    fun useMyLocation() {
        val known = listOf(_state.value.place, base).firstOrNull { it?.kind == PlaceKind.FIX }
        base = null
        _state.update { it.copy(locationAllowed = places.allowed(), place = known) }
        if (known != null) setPlace(known)
        places.start(::located)
    }

    /** The person marked their own spot on the map. */
    fun pin(at: LatLon, error: Double) {
        _state.value.place?.takeIf { it.kind != PlaceKind.PINNED }?.let { base = it }
        setPlace(Place(at, error.coerceAtLeast(PIN_ERROR), PlaceKind.PINNED, SystemClock.elapsedRealtime()))
        // Someone who chose a city far away is not there, so the phone's location must not replace their spot.
        if (base?.kind != PlaceKind.CITY) places.start(::located)
        refresh()
    }

    /** Back to the phone's location or the chosen city. */
    fun unpin() {
        val before = base ?: return useMyLocation()
        base = null
        setPlace(before); refresh()
    }

    private fun located(p: Place) {
        val now = _state.value.place
        // A spot set by hand wins over the phone's location, until the person has clearly gone somewhere else.
        if (now?.kind == PlaceKind.PINNED && Geo.inverse(now.at, p.at).distance < LEFT_PIN + p.errorMetres) { base = p; return }
        base = null
        setPlace(p)
        if (now == null) refresh() // so the map opens at once instead of on the next second
    }

    private fun setPlace(p: Place) {
        val before = _state.value.place
        if (before != null && Geo.inverse(before.at, p.at).distance > SAME_PLACE) {
            // True north, the sun and the expected field were all worked out for the old place.
            tracker.reset()
            _state.update { it.copy(alignedBy = null, alignmentDifference = null, tracked = null, turn = null, aligned = false) }
        }
        val year = Magnetic.decimalYear(System.currentTimeMillis())
        modelCurrent = Magnetic.isCurrent(year)
        field = Magnetic.field(p.at, 0.0, year)
        _state.update { it.copy(place = p, qibla = Geo.qibla(p.at)) }
    }

    private fun onSensor(t: Tick) {
        last = t
        var s = _state.value
        if (s.calibrating != null) {
            // Until the movements are finished the compass is still changing.
            if (s.calibrating.any { it < 1f }) tracker.forgetCompass()
            s = s.copy(calibrating = sensors.motion.progress)
            _state.value = s // also while the location is still being found
        }
        val f = field ?: return
        val place = s.place ?: return
        val qibla = s.qibla ?: return
        val tracked = tracker.update(
            t.copy(compass = t.compass?.let { norm360(it + f.declination) }),
            f, Geo.bearingUncertainty(qibla.distance, place.errorMetres), modelCurrent,
            // Stays in use after it expires, so the app asks for a new one instead of quietly going back to the compass.
            useAlignment = s.alignedBy != null && s.way == null,
        )
        val turn = tracked.heading?.let { turn(it, qibla.azimuth) }
        // Changes too small to see would only make the phone draw the same screen again, up to 50 times a second.
        _state.value = s.copy(tilt = ceil(t.tilt), tracked = tracked.steady(), turn = turn?.let(::tenth), aligned = turn != null && Quality.aligned(tracked.reading, turn))
    }

    private fun tenth(x: Double) = (x * 10).roundToInt() / 10.0

    private fun Tracked.steady() = copy(
        heading = heading?.let(::tenth), reading = reading.copy(error = ceil(reading.error)), compass = compass.copy(error = ceil(compass.error)),
        compassDifference = compassDifference?.let { it.roundToInt().toDouble() }, ageSeconds = 0.0,
    )

    private companion object { const val SAME_PLACE = 10_000.0; const val PIN_ERROR = 15.0; const val LEFT_PIN = 2_000.0 }

    override fun onCleared() { sensors.stop(); places.stop() }
}
