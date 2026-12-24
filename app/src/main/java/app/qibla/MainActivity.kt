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
import app.qibla.ui.HomeScreen
import app.qibla.ui.LocationScreen
import app.qibla.ui.QiblaTheme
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
                var choosing by rememberSaveable { mutableStateOf(false) }
                var calibrate by rememberSaveable { mutableStateOf(false) }
                var guide by rememberSaveable { mutableStateOf(false) }
                val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                    if (model.places.allowed()) model.useMyLocation() else choosing = true
                }
                val locate = {
                    choosing = false
                    if (model.places.allowed()) model.useMyLocation()
                    else ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
                val stopCalibrating = { calibrate = false; model.endCalibration() }
                LaunchedEffect(calibrate) { if (calibrate) model.startCalibration() }
                BackHandler(choosing || guide || calibrate) { if (calibrate) stopCalibrating() else { choosing = false; guide = false } }
                when {
                    choosing -> LocationScreen(model.places, onLocate = locate, onBack = { choosing = false }, onLanguage = { Language.toggle(this) }) {
                        model.choose(it); choosing = false
                    }
                    state.place == null -> WelcomeScreen(state.locationAllowed, onLocate = locate, onCity = { choosing = true }, onLanguage = { Language.toggle(this) })
                    calibrate -> CalibrateScreen(state, onRestart = model::startCalibration, onMap = { stopCalibrating(); guide = false; model.select(Tab.MAP) }, onBack = stopCalibrating)
                    guide -> GuideScreen(onCalibrate = { calibrate = true }) { guide = false }
                    else -> HomeScreen(
                        state, model.areas, onChangePlace = { choosing = true }, onTab = model::select, onLook = model::show, onGuide = { guide = true },
                        onAreasChanged = model::refresh, onSky = { model.lineUp(it.heading, it.error) },
                        onMap = { model.lineUp(it.bearing, it.error) }, onAgain = model::again, onSpot = model::pin, onLocate = model::useMyLocation, onCalibrate = { calibrate = true },
                    )
                }
            }
        }
    }

    override fun onResume() { super.onResume(); model.resume() }
    override fun onPause() { model.pause(); super.onPause() }
}
