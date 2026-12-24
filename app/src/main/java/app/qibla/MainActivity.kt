package app.qibla

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.qibla.ui.GuideScreen
import app.qibla.ui.HomeScreen
import app.qibla.ui.LocationScreen
import app.qibla.ui.QiblaTheme
import app.qibla.ui.WelcomeScreen

class MainActivity : ComponentActivity() {
    private val model: QiblaViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            QiblaTheme {
                val state by model.state.collectAsStateWithLifecycle()
                var choosing by rememberSaveable { mutableStateOf(false) }
                var guide by rememberSaveable { mutableStateOf(false) }
                val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                    if (model.places.allowed()) model.useMyLocation() else choosing = true
                }
                val locate = {
                    choosing = false
                    if (model.places.allowed()) model.useMyLocation()
                    else ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
                BackHandler(choosing || guide) { choosing = false; guide = false }
                when {
                    choosing -> LocationScreen(model.places, onLocate = locate, onBack = { choosing = false }) {
                        model.choose(it); choosing = false
                    }
                    state.place == null -> WelcomeScreen(state.locationAllowed, onLocate = locate, onCity = { choosing = true })
                    guide -> GuideScreen { guide = false }
                    else -> HomeScreen(
                        state, model.areas, onChangePlace = { choosing = true }, onTab = model::select, onGuide = { guide = true },
                        onAreasChanged = model::refresh, onSky = { model.lineUp(it.heading, it.error) },
                        onMap = { model.lineUp(it.bearing, it.error) }, onAgain = model::again,
                    )
                }
            }
        }
    }

    override fun onResume() { super.onResume(); model.resume() }
    override fun onPause() { model.pause(); super.onPause() }
}
