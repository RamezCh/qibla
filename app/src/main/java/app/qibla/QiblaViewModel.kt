package app.qibla

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import app.qibla.core.Bearing
import app.qibla.core.Geo
import app.qibla.core.Magnetic
import app.qibla.core.MagneticField
import app.qibla.core.Quality
import app.qibla.core.Tick
import app.qibla.core.Tracked
import app.qibla.core.Tracker
import app.qibla.core.norm360
import app.qibla.core.turn
import app.qibla.location.City
import app.qibla.location.Place
import app.qibla.location.PlaceKind
import app.qibla.location.Places
import app.qibla.sensors.HeadingSensors
import app.qibla.sensors.SensorTick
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
)

class QiblaViewModel(app: Application) : AndroidViewModel(app) {
    val places = Places(app)
    private val sensors = HeadingSensors(app, ::onSensor)
    private val tracker = Tracker()
    private var field: MagneticField? = null
    private var modelCurrent = true

    private val _state = MutableStateFlow(UiState(locationAllowed = places.allowed()))
    val state: StateFlow<UiState> = _state

    init { places.remembered()?.let(::setPlace) }

    fun resume() {
        _state.update { it.copy(locationAllowed = places.allowed()) }
        if (_state.value.place?.kind != PlaceKind.CITY) places.start(::setPlace)
        sensors.start()
    }

    fun pause() {
        sensors.stop(); places.stop()
        tracker.reset() // the phone may have moved while the gyroscope was off
    }

    fun choose(city: City) { places.stop(); setPlace(places.choose(city)) }

    fun useMyLocation() {
        places.forgetCity()
        _state.update { it.copy(locationAllowed = places.allowed(), place = it.place?.takeIf { p -> p.kind != PlaceKind.CITY }) }
        places.start(::setPlace)
    }

    private fun setPlace(p: Place) {
        val year = Magnetic.decimalYear(System.currentTimeMillis())
        modelCurrent = Magnetic.isCurrent(year)
        field = Magnetic.field(p.at, 0.0, year)
        _state.update { it.copy(place = p, qibla = Geo.qibla(p.at)) }
    }

    private fun onSensor(t: SensorTick) {
        val f = field ?: return
        val s = _state.value
        val place = s.place ?: return
        val qibla = s.qibla ?: return
        val tracked = tracker.update(
            Tick(t.seconds, t.magneticHeading?.let { norm360(it + f.declination) }, t.gyroYaw, t.sample),
            f, Geo.bearingUncertainty(qibla.distance, place.errorMetres), modelCurrent,
        )
        val turn = tracked.heading?.let { turn(it, qibla.azimuth) }
        _state.value = s.copy(tracked = tracked, turn = turn, aligned = turn != null && Quality.aligned(tracked.reading, turn))
    }

    override fun onCleared() { sensors.stop(); places.stop() }
}
