package app.qibla

import android.Manifest
import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.qibla.ui.CalibrateScreen
import app.qibla.ui.GuideScreen
import app.qibla.ui.LicencesScreen
import app.qibla.ui.LanguageScreen
import app.qibla.ui.LocationScreen
import app.qibla.ui.PrivacyScreen
import app.qibla.ui.MainScreen
import app.qibla.ui.MenuScreen
import app.qibla.ui.QiblaTheme
import app.qibla.ui.SourcesScreen
import app.qibla.ui.SpotScreen
import app.qibla.ui.TourScreen
import app.qibla.ui.WayScreen
import app.qibla.ui.WaysScreen
import app.qibla.ui.WelcomeScreen

class MainActivity : ComponentActivity() {
    private val model: QiblaViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Language.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // The gyroscope only carries a direction while the app stays open.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            QiblaTheme {
                val state by model.state.collectAsStateWithLifecycle()
                // Open pages, the last one on top: m menu, w other ways, l location, g guide, s sources, c compass set-up, t introduction, n licences, p privacy, a languages, x your spot on the map.
                var pages by rememberSaveable { mutableStateOf("") }
                val top = pages.lastOrNull()
                fun open(page: Char) { pages += page }
                fun way(way: Way?) { pages = ""; model.setUp(way) }
                val back = { if (top == 'c') model.endCalibration(); pages = pages.dropLast(1) }
                val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                    if (model.places.allowed()) model.useMyLocation() else open('l')
                }
                val locate = {
                    pages = ""
                    if (model.places.allowed()) model.useMyLocation()
                    else ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
                val language = { tag: String -> Language.set(this, tag) }
                LaunchedEffect(top) { if (top == 'c') model.startCalibration() }
                // Leaving with Back closes the app for real, so nothing about the location stays in memory.
                BackHandler { if (top != null) back() else if (state.way != null) model.setUp(null) else finish() }
                val way = state.way
                when {
                    top == 'l' -> LocationScreen(model.places, state, model::keepCity, onLocate = locate, onSpot = { open('x') }, onRemoveSpot = { model.unpin(); pages = "" }, onBack = back) { model.choose(it); pages = "" }
                    top == 'p' -> PrivacyScreen(back)
                    top == 'a' -> LanguageScreen(language, back)
                    // Only before the first visit is finished, or when the app can't look for a location by itself.
                    state.place == null && (!state.locationAllowed || !state.toured) -> WelcomeScreen(state.locationAllowed, state.locationOn, onLocate = locate, onCity = { open('l') }, onPrivacy = { open('p') }, onLanguage = { open('a') })
                    top == 't' || top == null && state.way == null && !state.toured -> TourScreen { model.toured(); pages = pages.removeSuffix("t") }
                    top == 'c' -> CalibrateScreen(state, onRestart = model::startCalibration, onMap = { model.endCalibration(); way(Way.ROOM) }, onBack = back)
                    top == 'x' && state.place != null -> SpotScreen(state, model.areas, onBack = back) { at, error -> model.pin(at, error); pages = "" }
                    top == 'g' -> GuideScreen(onCalibrate = { open('c') }, onSources = { open('s') }, onBack = back)
                    top == 'n' -> LicencesScreen(back)
                    top == 's' -> SourcesScreen(back)
                    top == 'm' -> MenuScreen(state, model.areas, { open('l') }, { open('c') }, { open('g') }, { open('t') }, { open('n') }, { open('p') }, { open('a') }, model::refresh, back)
                    top == 'w' -> WaysScreen(state, ::way, onCompass = { pages = ""; model.useCompass() }, onBack = back)
                    way != null -> WayScreen(
                        state, way, model.areas, model::setUp, onSky = { model.lineUp(it.heading, it.error) }, onMap = { model.lineUp(it.bearing, it.error) },
                        onSpot = { open('x') }, onRemoveSpot = model::unpin, onBack = { model.setUp(null) },
                    )
                    else -> MainScreen(state, model.areas, model::show, model::showZones, { open('l') }, { open('m') }, { open('w') }, ::way, { open('c') }, model::unpin)
                }
            }
        }
    }

    override fun onResume() { super.onResume(); model.resume() }
    override fun onStop() {
        // Turning the screen or changing the language also stops the app for a moment, but nobody has left.
        if (!isChangingConfigurations) model.left()
        model.areas.forgetViewed(); super.onStop()
    }
    override fun onPause() { model.pause(); super.onPause() }
}
