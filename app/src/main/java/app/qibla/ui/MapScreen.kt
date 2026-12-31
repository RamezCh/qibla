package app.qibla.ui

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.qibla.R
import app.qibla.UiState
import app.qibla.Way
import app.qibla.core.LatLon
import app.qibla.core.Level
import app.qibla.core.MapLine
import app.qibla.core.MapLines
import app.qibla.core.Problem
import app.qibla.core.turn
import app.qibla.location.PlaceKind
import app.qibla.map.MapAreas
import app.qibla.map.Saving
import kotlin.math.abs
import kotlin.math.roundToInt
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.geojson.Geometry
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.MultiPolygon
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

/** The wording for each way of using the map. ROOM needs no view outside, only the building's outer wall. */
private class Words(val title: Int, val hint: Int?, val missed: Int, val then: Int)
private fun words(way: Way) = when (way) {
    Way.ROOM -> Words(R.string.map_tap_room, R.string.map_hint_room, R.string.map_missed_room, R.string.map_point_room)
    Way.LANDMARK -> Words(R.string.map_tap_landmark, null, R.string.map_too_close, R.string.map_point_landmark)
    else -> Words(R.string.map_tap_wall, null, R.string.map_missed, R.string.map_point_wall)
}

fun facing(state: UiState): Facing? {
    val t = state.tracked ?: return null
    if (t.reading.problem == Problem.NOT_FLAT) return null
    return t.heading?.let { Facing(it, t.reading.level != Level.BAD) }
}

@Composable
fun MapAligner(state: UiState, areas: MapAreas, pick: Way, onPick: (Way) -> Unit, onLinedUp: (MapLine) -> Unit, onSpot: () -> Unit, onRemoveSpot: () -> Unit, modifier: Modifier = Modifier) {
    val place = state.place ?: return Text(stringResource(if (state.locationOn) R.string.finding else R.string.location_off), modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current.density
    val words = words(pick)
    var line by remember(rememberAnchor(place), pick) { mutableStateOf<MapLine?>(null) }
    var missed by remember(pick) { mutableStateOf(false) }

    Column(modifier) {
        Text(stringResource(words.title), Modifier.fillMaxWidth().padding(vertical = 8.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        if (pick != Way.ROOM) Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Way.STREET to R.string.map_wall, Way.LANDMARK to R.string.map_landmark).forEach { (w, t) -> FilterChip(pick == w, { onPick(w) }, { Text(stringResource(t)) }) }
        }
        if (!state.mapReady) {
            Text(stringResource(R.string.map_offline), Modifier.weight(1f).padding(24.dp), color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            return@Column
        }
        val f = facing(state)
        QiblaMap(place, areas, f, threeD = false, Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)), line) { m, p ->
            line = find(
                pick, m, p, place.at,
                // Indoors a phone can claim to be precise and be a street away, so only a spot set by hand counts as exact.
                if (place.kind == PlaceKind.PINNED) place.errorMetres else place.errorMetres.coerceAtLeast(40.0), 28 * density,
            )
            missed = line == null
        }
        Column(Modifier.fillMaxWidth().heightIn(min = 72.dp)) {
            val l = line
            if (l == null) {
                val text: Int? = when {
                    missed -> words.missed
                    pick == Way.LANDMARK && place.kind != PlaceKind.PINNED -> R.string.map_needs_fix
                    else -> words.hint
                }
                if (text != null) Text(stringResource(text), Modifier.padding(top = 8.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                if (place.kind == PlaceKind.FIX && place.errorMetres > 50)
                    Text(stringResource(R.string.spot_doubt, place.errorMetres.roundToInt()), color = colors.error, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val pinned = place.kind == PlaceKind.PINNED
                    TextButton(onSpot, Modifier.weight(1f, false).heightIn(min = 48.dp)) { Text(stringResource(if (pinned) R.string.spot_move else R.string.spot_set), textAlign = TextAlign.Center) }
                    if (pinned) TextButton({ missed = false; onRemoveSpot() }, Modifier.weight(1f, false).heightIn(min = 48.dp)) { Text(stringResource(R.string.spot_remove), textAlign = TextAlign.Center) }
                }
            } else {
                Text(stringResource(words.then), Modifier.padding(top = 8.dp))
                state.qibla?.let { Text(angleFrom(turn(l.bearing, it.azimuth)), color = colors.primary, fontWeight = FontWeight.Medium) }
                if (pick == Way.STREET) TextButton({ line = l.flipped() }, Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)) { Text(stringResource(R.string.map_flip)) }
                if (state.hasGyroscope) LineUpButton(state) { onLinedUp(l) }
            }
        }
    }
}

private fun find(pick: Way, m: MapLibreMap, p: LatLng, you: LatLon, error: Double, reach: Float): MapLine? {
    val tap = LatLon(p.latitude, p.longitude)
    if (pick == Way.LANDMARK) return MapLines.landmark(you, tap, error)
    val c = m.projection.toScreenLocation(p)
    val wanted = if (pick == Way.ROOM) listOf("building") else listOf("building", "transportation")
    val layers = m.style?.layers.orEmpty().filter { l ->
        when (l) { is LineLayer -> l.sourceLayer; is FillLayer -> l.sourceLayer; else -> null } in wanted
    }.map { it.id }
    val shapes = m.queryRenderedFeatures(RectF(c.x - reach, c.y - reach, c.x + reach, c.y + reach), *layers.toTypedArray())
        .mapNotNull { it.geometry() }
    val metres = reach * m.projection.getMetersPerPixelAtLatitude(p.latitude)
    return if (pick == Way.ROOM) MapLines.outerWall(tap, shapes.flatMap(::polygons), metres) else MapLines.nearest(tap, shapes.flatMap(::outlines), metres)
}

/** A pin stays in the middle and the map moves under it, so a finger never covers the spot and a stray tap changes nothing. */
@Composable
fun SpotScreen(state: UiState, areas: MapAreas, onBack: () -> Unit, onSpot: (LatLon, Double) -> Unit) {
    val place = state.place ?: return
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current.density
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Header(if (place.kind == PlaceKind.PINNED) R.string.spot_move else R.string.spot_set, onBack)
        if (!state.mapReady) {
            Text(stringResource(R.string.map_offline), Modifier.padding(24.dp), color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            return@Column
        }
        Text(stringResource(R.string.spot_slide), Modifier.fillMaxWidth().padding(vertical = 8.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp))) {
            QiblaMap(place, areas, null, threeD = false, Modifier.fillMaxSize(), onMap = { map = it })
            // The tip, at the bottom of the picture, is the exact middle of the map.
            Canvas(Modifier.align(Alignment.Center).offset(y = (-24).dp).size(36.dp, 48.dp)) {
                val r = size.width / 2
                val shape = Path().apply {
                    moveTo(r, size.height)
                    cubicTo(r * 0.7f, size.height * 0.78f, 0f, r * 1.75f, 0f, r)
                    arcTo(Rect(0f, 0f, 2 * r, 2 * r), 180f, 180f, false)
                    cubicTo(2 * r, r * 1.75f, r * 1.3f, size.height * 0.78f, r, size.height)
                    close()
                }
                drawPath(shape, Color(0xFFE07B00)); drawPath(shape, Color.White, style = Stroke(2.dp.toPx()))
                drawCircle(Color.White, r * 0.36f, Offset(r, r))
            }
        }
        Text(stringResource(R.string.spot_hint), Modifier.padding(vertical = 8.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Button({
            val m = map; val c = m?.cameraPosition?.target
            // Zoomed far out nobody can place the pin exactly, so the spot then counts as less certain.
            if (m != null && c != null) onSpot(LatLon(c.latitude, c.longitude), 8 * density * m.projection.getMetersPerPixelAtLatitude(c.latitude))
        }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = map != null) { Text(stringResource(R.string.spot_here)) }
    }
}

/** Keeps the map around [at] on the phone for use without internet. */
@Composable
fun SaveRow(areas: MapAreas, at: LatLon, onChanged: () -> Unit) {
    val saving by areas.saving.collectAsStateWithLifecycle()
    val area = areas.saved(at)
    when {
        saving is Saving.Running -> Text(stringResource(R.string.map_saving, (saving as Saving.Running).percent), Modifier.padding(vertical = 14.dp))
        area != null -> Row(verticalAlignment = Alignment.CenterVertically) {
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

private fun List<Point>.places() = map { LatLon(it.latitude(), it.longitude()) }

private fun polygons(g: Geometry): List<List<List<LatLon>>> = when (g) {
    is Polygon -> listOf(g.coordinates().map { it.places() })
    is MultiPolygon -> g.coordinates().map { p -> p.map { it.places() } }
    else -> emptyList()
}

private fun outlines(g: Geometry): List<List<LatLon>> = when (g) {
    is LineString -> listOf(g.coordinates().places())
    is MultiLineString -> g.coordinates().map { it.places() }
    else -> polygons(g).flatten()
}
