package app.qibla

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.qibla.core.Advice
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
    val tab: Tab = Tab.COMPASS,
    val look: Look = Look.ARROW,
    /** The tab whose alignment is in use, if any. */
    val alignedBy: Tab? = null,
    /** How far the last alignment was from the one before it. */
    val alignmentDifference: Double? = null,
    val sun: SkyTarget? = null,
    val moon: SkyTarget? = null,
    /** Progress of the three calibration movements while that screen is open. */
    val calibrating: List<Float>? = null,
    val everCalibrated: Boolean = false,
    val advice: Advice? = null,
    val mapReady: Boolean = false,
    val hasGyroscope: Boolean = true,
    val tilt: Double? = null,
)

enum class Tab { COMPASS, SKY, MAP }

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
    private var alignedAt = 0.0
    private var ticker: Job? = null

    private val looks = app.getSharedPreferences("look", Application.MODE_PRIVATE)

    private val _state = MutableStateFlow(UiState(everCalibrated = looks.getBoolean("calibrated", false), look = Look.entries.firstOrNull { it.name == looks.getString("look", null) } ?: Look.ARROW, locationAllowed = places.allowed(), hasGyroscope = sensors.hasGyroscope))
    val state: StateFlow<UiState> = _state

    init { places.remembered()?.let(::setPlace) }

    fun resume() {
        _state.update { it.copy(locationAllowed = places.allowed()) }
        if (_state.value.place?.kind != PlaceKind.CITY) places.start(::located)
        sensors.start()
        ticker = viewModelScope.launch { while (isActive) { refresh(); delay(1000) } }
    }

    /** Things that change slowly: the sky, the connection and the advice. */
    fun refresh() {
        val s = _state.value
        val place = s.place ?: return
        val now = System.currentTimeMillis() + places.clockOffsetMillis
        val sun = Sky.sun(place.at, now); val moon = Sky.moon(place.at, now)
        val ready = areas.ready(place.at)
        val advice = Recommend.advise(Conditions(
            s.tracked?.compass?.level ?: Level.BAD, sun.altitude, moon.altitude, Sky.moonIllumination(now), ready, place.kind == PlaceKind.PINNED || place.kind == PlaceKind.FIX && place.errorMetres < 100,
        ))
        _state.update { it.copy(sun = SkyTargets.sun(place.at, now), moon = SkyTargets.moon(place.at, now), advice = advice, mapReady = ready) }
    }

    fun show(look: Look) { looks.edit().putString("look", look.name).apply(); _state.update { it.copy(look = look) } }

    fun select(tab: Tab) = _state.update { it.copy(tab = tab) }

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
        alignedAt = t.seconds
        val difference = tracker.align(heading, yaw, t.seconds, error)
        _state.update { it.copy(alignedBy = it.tab, alignmentDifference = difference) }
    }

    /** Show the instructions again; the old alignment stays for comparison until it is replaced. */
    fun again() = _state.update { it.copy(alignedBy = null, tracked = null, turn = null, aligned = false) }

    fun pause() {
        sensors.stop(); places.stop(); ticker?.cancel()
        _state.update { it.copy(alignedBy = null, alignmentDifference = null, tracked = null, turn = null, aligned = false) }
        tracker.reset() // the phone may have moved while the gyroscope was off
    }

    fun choose(city: City) { places.stop(); setPlace(places.choose(city))
        refresh()
    }

    fun useMyLocation() {
        places.forgetCity()
        _state.update { it.copy(locationAllowed = places.allowed(), place = it.place?.takeIf { p -> p.kind != PlaceKind.CITY }?.let { p -> if (p.kind == PlaceKind.PINNED) p.copy(kind = PlaceKind.SAVED) else p }) }
        places.start(::located)
    }

    /** The person marked their own spot on the map. */
    fun pin(at: LatLon) {
        places.forgetCity()
        setPlace(Place(at, PIN_ERROR, PlaceKind.PINNED, System.currentTimeMillis()))
        places.start(::located)
        refresh()
    }

    private fun located(p: Place) {
        val now = _state.value.place
        // A spot set by hand wins over the phone's location, until the person has clearly gone somewhere else.
        if (now?.kind == PlaceKind.PINNED && Geo.inverse(now.at, p.at).distance < LEFT_PIN + p.errorMetres) return
        setPlace(p)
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
        val f = field ?: return
        var s = _state.value
        if (s.calibrating != null) {
            // Until the movements are finished the compass is still changing.
            if (s.calibrating.any { it < 1f }) tracker.forgetCompass()
            s = s.copy(calibrating = sensors.motion.progress)
        }
        val place = s.place ?: return
        val qibla = s.qibla ?: return
        val tracked = tracker.update(
            t.copy(compass = t.compass?.let { norm360(it + f.declination) }),
            f, Geo.bearingUncertainty(qibla.distance, place.errorMetres), modelCurrent,
            // A fresh line-up also beats the compass on the compass tab, until the person asks for the compass.
            useAlignment = s.alignedBy != null && (s.alignedBy == s.tab || s.tab == Tab.COMPASS && t.seconds - alignedAt <= Quality.HOLD_SECONDS),
        )
        val turn = tracked.heading?.let { turn(it, qibla.azimuth) }
        _state.value = s.copy(tilt = t.tilt, tracked = tracked, turn = turn, aligned = turn != null && Quality.aligned(tracked.reading, turn))
    }

    private companion object { const val SAME_PLACE = 10_000.0; const val PIN_ERROR = 15.0; const val LEFT_PIN = 2_000.0 }

    override fun onCleared() { sensors.stop(); places.stop() }
}
