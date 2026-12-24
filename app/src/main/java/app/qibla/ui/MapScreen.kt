package app.qibla.ui

import android.graphics.RectF
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.qibla.R
import app.qibla.UiState
import app.qibla.core.Geo
import app.qibla.core.LatLon
import app.qibla.core.MapLine
import app.qibla.core.MapLines
import app.qibla.core.turn
import app.qibla.location.PlaceKind
import app.qibla.map.MapAreas
import app.qibla.map.Saving
import kotlin.math.abs
import kotlin.math.roundToInt
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Geometry
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.MultiPolygon
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

@Composable
fun MapAligner(state: UiState, areas: MapAreas, onAreasChanged: () -> Unit, onLinedUp: (MapLine) -> Unit, modifier: Modifier = Modifier) {
    val place = state.place ?: return
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current.density
    var landmark by remember { mutableStateOf(false) }
    var line by remember { mutableStateOf<MapLine?>(null) }
    var missed by remember { mutableStateOf(false) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    val here by rememberUpdatedState(place)
    val saving by areas.saving.collectAsStateWithLifecycle()

    Column(modifier) {
        Text(
            stringResource(if (landmark) R.string.map_tap_landmark else R.string.map_tap_wall),
            Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.CenterHorizontally)) {
            FilterChip(!landmark, { landmark = false; line = null }, { Text(stringResource(R.string.map_wall)) })
            FilterChip(landmark, { landmark = true; line = null }, { Text(stringResource(R.string.map_landmark)) })
        }
        if (!state.mapReady) {
            Text(stringResource(R.string.map_offline), Modifier.weight(1f).padding(24.dp), color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        } else {
            val view = rememberMapView()
            LaunchedEffect(view) {
                view.getMapAsync { m ->
                    m.cameraPosition = CameraPosition.Builder().target(LatLng(here.at.lat, here.at.lon)).zoom(if (here.kind == PlaceKind.CITY) 13.0 else 17.0).build()
                    m.uiSettings.isRotateGesturesEnabled = false
                    m.uiSettings.isTiltGesturesEnabled = false
                    m.setStyle(areas.style(here.at)) { s ->
                        listOf(QIBLA, PICK, YOU, AIM).forEach { s.addSource(GeoJsonSource(it)) }
                        s.addLayer(LineLayer(QIBLA, QIBLA).withProperties(lineColor("#0B6B50"), lineWidth(4f)))
                        s.addLayer(LineLayer(PICK, PICK).withProperties(lineColor("#E07B00"), lineWidth(6f)))
                        s.addLayer(CircleLayer(YOU, YOU).withProperties(circleColor("#0B6B50"), circleRadius(7f), circleStrokeColor("#FFFFFF"), circleStrokeWidth(3f)))
                        s.addLayer(CircleLayer(AIM, AIM).withProperties(circleColor("#E07B00"), circleRadius(8f), circleStrokeColor("#FFFFFF"), circleStrokeWidth(2f)))
                        style = s
                    }
                    map = m
                }
            }
            DisposableEffect(map, landmark) {
                val m = map ?: return@DisposableEffect onDispose { }
                val click = MapLibreMap.OnMapClickListener { p ->
                    val tap = LatLon(p.latitude, p.longitude)
                    val found = if (landmark) MapLines.landmark(here.at, tap, here.errorMetres) else {
                        val c = m.projection.toScreenLocation(p); val reach = 28 * density
                        val layers = m.style?.layers.orEmpty().filter { sourceLayer(it) in listOf("building", "transportation") }.map { it.id }
                        val shapes = m.queryRenderedFeatures(RectF(c.x - reach, c.y - reach, c.x + reach, c.y + reach), *layers.toTypedArray())
                            .mapNotNull { it.geometry() }.flatMap(::outlines)
                        MapLines.nearest(tap, shapes, reach * m.projection.getMetersPerPixelAtLatitude(p.latitude))
                    }
                    line = found; missed = found == null
                    true
                }
                m.addOnMapClickListener(click)
                onDispose { m.removeOnMapClickListener(click) }
            }
            LaunchedEffect(style, place.at) {
                style?.getSourceAs<GeoJsonSource>(YOU)?.setGeoJson(point(place.at))
                style?.getSourceAs<GeoJsonSource>(QIBLA)?.setGeoJson(LineString.fromLngLats(Geo.path(place.at, Geo.KAABA, 100).map(::pt)))
            }
            LaunchedEffect(style, line) {
                val l = line
                val none = FeatureCollection.fromFeatures(emptyList())
                style?.getSourceAs<GeoJsonSource>(PICK)?.let { if (l == null) it.setGeoJson(none) else it.setGeoJson(LineString.fromLngLats(listOf(pt(l.from), pt(l.to)))) }
                style?.getSourceAs<GeoJsonSource>(AIM)?.let { if (l == null) it.setGeoJson(none) else it.setGeoJson(point(l.to)) }
            }
            AndroidView({ view }, Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)))
            Column(Modifier.fillMaxWidth().heightIn(min = 128.dp)) {
                val l = line
                if (l == null) {
                    Text(
                        stringResource(if (missed) (if (landmark) R.string.map_too_close else R.string.map_missed) else if (landmark && place.kind == PlaceKind.CITY) R.string.map_needs_fix else R.string.map_hint),
                        Modifier.padding(top = 8.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                    )
                    SaveRow(areas, saving, place.at, onAreasChanged)
                } else {
                    Text(stringResource(if (landmark) R.string.map_point_landmark else R.string.map_point_wall), Modifier.padding(top = 8.dp))
                    if (!state.hasGyroscope) state.qibla?.let { Text(angleFrom(turn(l.bearing, it.azimuth))) }
                    else Row {
                        if (!landmark) TextButton({ line = l.flipped() }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.map_flip)) }
                        LineUpButton(state, Modifier.weight(1f)) { onLinedUp(l) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveRow(areas: MapAreas, saving: Saving, at: LatLon, onChanged: () -> Unit) {
    val area = areas.saved(at)
    when {
        saving is Saving.Running -> Text(stringResource(R.string.map_saving, saving.percent), Modifier.padding(vertical = 14.dp))
        area != null -> Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(stringResource(R.string.map_saved), Modifier.weight(1f))
            TextButton({ areas.remove(area, onChanged) }) { Text(stringResource(R.string.map_remove)) }
        }
        else -> {
            if (saving is Saving.Failed) Text(stringResource(R.string.map_save_failed), color = MaterialTheme.colorScheme.error)
            TextButton({ areas.save(at, onChanged) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.map_save)) }
        }
    }
}

@Composable
fun angleFrom(t: Double) = stringResource(if (t >= 0) R.string.then_right else R.string.then_left, abs(t).roundToInt())

@Composable
fun LineUpButton(state: UiState, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val flat = (state.tilt ?: 90.0) <= 20
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = flat) {
        Text(stringResource(if (flat) R.string.lined_up else R.string.lay_flat))
    }
}

@Composable
private fun rememberMapView(): MapView {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember { MapView(context).apply { onCreate(null) } }
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(o)
        onDispose {
            owner.lifecycle.removeObserver(o)
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }
    return view
}

private const val QIBLA = "app-qibla"
private const val PICK = "app-pick"
private const val YOU = "app-you"
private const val AIM = "app-aim"

private fun sourceLayer(l: org.maplibre.android.style.layers.Layer) = when (l) {
    is LineLayer -> l.sourceLayer
    is FillLayer -> l.sourceLayer
    is FillExtrusionLayer -> l.sourceLayer
    else -> null
}

private fun pt(p: LatLon): Point = Point.fromLngLat(p.lon, p.lat)
private fun point(p: LatLon): Feature = Feature.fromGeometry(pt(p))
private fun List<Point>.places() = map { LatLon(it.latitude(), it.longitude()) }

private fun outlines(g: Geometry): List<List<LatLon>> = when (g) {
    is LineString -> listOf(g.coordinates().places())
    is MultiLineString -> g.coordinates().map { it.places() }
    is Polygon -> g.coordinates().map { it.places() }
    is MultiPolygon -> g.coordinates().flatten().map { it.places() }
    else -> emptyList()
}
