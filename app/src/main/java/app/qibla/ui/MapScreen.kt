package app.qibla.ui

import android.graphics.RectF
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.qibla.R
import app.qibla.UiState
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

/** What the phone is lined up with. ROOM needs no view outside, only the building's outer wall. */
private enum class Pick(val chip: Int, val title: Int, val hint: Int, val missed: Int, val then: Int) {
    STREET(R.string.map_wall, R.string.map_tap_wall, R.string.map_hint, R.string.map_missed, R.string.map_point_wall),
    ROOM(R.string.map_room, R.string.map_tap_room, R.string.map_hint_room, R.string.map_missed_room, R.string.map_point_room),
    LANDMARK(R.string.map_landmark, R.string.map_tap_landmark, R.string.map_hint, R.string.map_too_close, R.string.map_point_landmark),
}

fun facing(state: UiState): Facing? {
    val t = state.tracked ?: return null
    if (t.reading.problem == Problem.NOT_FLAT) return null
    return t.heading?.let { Facing(it, t.reading.level != Level.BAD) }
}

@Composable
fun MapAligner(state: UiState, areas: MapAreas, onAreasChanged: () -> Unit, onLinedUp: (MapLine) -> Unit, onSpot: (LatLon) -> Unit, onLocate: () -> Unit, modifier: Modifier = Modifier) {
    val place = state.place ?: return
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current.density
    var pick by rememberSaveable { mutableStateOf(Pick.STREET) }
    var line by remember(rememberAnchor(place)) { mutableStateOf<MapLine?>(null) }
    var placing by remember { mutableStateOf(false) }
    var missed by remember { mutableStateOf(false) }
    val saving by areas.saving.collectAsStateWithLifecycle()

    Column(modifier) {
        Text(stringResource(if (placing) R.string.spot_tap else pick.title), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        Row(Modifier.align(Alignment.CenterHorizontally).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pick.entries.forEach { p -> FilterChip(pick == p, { pick = p; line = null; missed = false; placing = false }, { Text(stringResource(p.chip)) }) }
        }
        if (!state.mapReady) {
            Text(stringResource(R.string.map_offline), Modifier.weight(1f).padding(24.dp), color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            return@Column
        }
        val f = facing(state)
        QiblaMap(place, areas, f, threeD = false, Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)), line) { m, p ->
            if (placing) { onSpot(LatLon(p.latitude, p.longitude)); placing = false; line = null; missed = false; return@QiblaMap }
            line = find(
                pick, m, p, place.at,
                // Indoors a phone can claim to be precise and be a street away, so only a spot set by hand counts as exact.
                if (place.kind == PlaceKind.PINNED) place.errorMetres else place.errorMetres.coerceAtLeast(40.0), 28 * density,
            )
            missed = line == null
        }
        Column(Modifier.fillMaxWidth().heightIn(min = 128.dp)) {
            val l = line
            if (l == null) {
                val text = when {
                    placing -> R.string.spot_hint
                    missed -> pick.missed
                    pick == Pick.LANDMARK && place.kind != PlaceKind.PINNED -> R.string.map_needs_fix
                    else -> pick.hint
                }
                Text(stringResource(text), Modifier.padding(top = 8.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                if (f != null && !f.trusted && !missed) Text(stringResource(R.string.facing_untrusted), color = colors.error, style = MaterialTheme.typography.bodyMedium)
                if (!placing && place.kind == PlaceKind.FIX && place.errorMetres > 50)
                    Text(stringResource(R.string.spot_doubt, place.errorMetres.roundToInt()), color = colors.error, style = MaterialTheme.typography.bodyMedium)
                Row {
                    TextButton({ placing = !placing }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(if (placing) R.string.spot_cancel else R.string.spot_set)) }
                    if (place.kind == PlaceKind.PINNED && !placing) TextButton(onLocate, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.use_location)) }
                }
                if (!placing) SaveRow(areas, saving, place.at, onAreasChanged)
            } else {
                Text(stringResource(pick.then), Modifier.padding(top = 8.dp))
                state.qibla?.let { Text(angleFrom(turn(l.bearing, it.azimuth)), color = colors.primary, fontWeight = FontWeight.Medium) }
                if (state.hasGyroscope) Row {
                    if (pick == Pick.STREET) TextButton({ line = l.flipped() }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.map_flip)) }
                    LineUpButton(state, Modifier.weight(1f)) { onLinedUp(l) }
                }
            }
        }
    }
}

private fun find(pick: Pick, m: MapLibreMap, p: LatLng, you: LatLon, error: Double, reach: Float): MapLine? {
    val tap = LatLon(p.latitude, p.longitude)
    if (pick == Pick.LANDMARK) return MapLines.landmark(you, tap, error)
    val c = m.projection.toScreenLocation(p)
    val wanted = if (pick == Pick.ROOM) listOf("building") else listOf("building", "transportation")
    val layers = m.style?.layers.orEmpty().filter { l ->
        when (l) { is LineLayer -> l.sourceLayer; is FillLayer -> l.sourceLayer; else -> null } in wanted
    }.map { it.id }
    val shapes = m.queryRenderedFeatures(RectF(c.x - reach, c.y - reach, c.x + reach, c.y + reach), *layers.toTypedArray())
        .mapNotNull { it.geometry() }
    val metres = reach * m.projection.getMetersPerPixelAtLatitude(p.latitude)
    return if (pick == Pick.ROOM) MapLines.outerWall(tap, shapes.flatMap(::polygons), metres) else MapLines.nearest(tap, shapes.flatMap(::outlines), metres)
}

@Composable
private fun SaveRow(areas: MapAreas, saving: Saving, at: LatLon, onChanged: () -> Unit) {
    val area = areas.saved(at)
    when {
        saving is Saving.Running -> Text(stringResource(R.string.map_saving, saving.percent), Modifier.padding(vertical = 14.dp))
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
