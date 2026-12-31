package app.qibla.ui

import android.os.SystemClock
import android.text.format.DateUtils
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.qibla.Look
import app.qibla.R
import app.qibla.UiState
import app.qibla.Way
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import app.qibla.core.Level
import app.qibla.core.Problem
import app.qibla.core.Quality
import app.qibla.core.Source
import app.qibla.core.Zone
import app.qibla.location.PlaceKind
import app.qibla.map.MapAreas
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** The main screen: the arrow or the map, one instruction and how far to trust it. */
@Composable
fun MainScreen(
    state: UiState, areas: MapAreas, onLook: (Look) -> Unit, onZones: (Boolean) -> Unit, onPlace: () -> Unit, onMenu: () -> Unit,
    onWays: () -> Unit, onWay: (Way) -> Unit, onCalibrate: () -> Unit, onRemoveSpot: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val reading = state.tracked?.reading
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(state.aligned) { if (state.aligned) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    // No arrow at all when the direction is meaningless.
    val turn = state.turn?.takeIf { reading?.problem !in listOf(Problem.NEAR_KAABA, Problem.NOT_FLAT) || reading?.level != Level.BAD }
    val place = state.place
    val map = state.look != Look.ARROW

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (map && place != null && state.mapReady) Box(Modifier.weight(1f).fillMaxWidth()) {
            val threeD = state.look == Look.MAP_3D
            QiblaMap(place, areas, facing(state), threeD, Modifier.fillMaxSize(), zone = state.zones, topInset = 72.dp)
            TopBar(state, onPlace, onMenu, onRemoveSpot, Modifier.padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(24.dp)).background(colors.surface.copy(alpha = 0.94f)))
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                Box(Modifier.weight(1f)) {
                    if (state.zones) Legend(facing(state)?.trusted != false, Zone.hanafiApplies(state.qibla?.distance ?: 0.0)) { onZones(false) }
                    else Pill(R.string.legend_show) { onZones(true) }
                }
                Pill(if (threeD) R.string.look_2d else R.string.look_3d) { onLook(if (threeD) Look.MAP_2D else Look.MAP_3D) }
            }
        } else {
            TopBar(state, onPlace, onMenu, onRemoveSpot, Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val size = (maxHeight - 250.dp).coerceIn(160.dp, 310.dp)
                Column(
                    Modifier.fillMaxWidth().heightIn(min = maxHeight).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    if (map && place != null) Text(stringResource(R.string.map_offline), Modifier.padding(24.dp), color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                    else if (!map) Dial(turn, when {
                        state.aligned -> colors.primary
                        reading?.level == Level.BAD -> colors.outlineVariant
                        else -> colors.onBackground
                    }, if (state.aligned) colors.primary else colors.outlineVariant, size, reading?.level != Level.BAD)
                    Spacer(Modifier.height(20.dp))
                    if (place == null) Finding(state.locationOn, onPlace)
                    Guidance(turn, state, false)
                    Status(state, onWay, onCalibrate)
                }
            }
        }
        if (map && place != null && state.mapReady) Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Guidance(turn, state, true)
            Status(state, onWay, onCalibrate)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val button = Modifier.weight(1f).heightIn(min = 52.dp)
            FilledTonalButton({ onLook(if (map) Look.ARROW else Look.MAP_2D) }, button, contentPadding = PaddingValues(12.dp, 8.dp)) { Text(stringResource(if (map) R.string.look_arrow else R.string.tab_map), textAlign = TextAlign.Center) }
            FilledTonalButton(onWays, button, contentPadding = PaddingValues(12.dp, 8.dp)) { Text(stringResource(R.string.ways), textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun TopBar(state: UiState, onPlace: () -> Unit, onMenu: () -> Unit, onRemoveSpot: () -> Unit, modifier: Modifier) {
    val menu = stringResource(R.string.menu)
    val remove = stringResource(R.string.spot_remove)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onPlace, Modifier.weight(1f, false)) { Text(placeText(state), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (state.place?.kind == PlaceKind.PINNED) TextButton(onRemoveSpot, Modifier.semantics { contentDescription = remove }) { Text("✕", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        TextButton(onMenu, Modifier.semantics { contentDescription = menu }) { Text("⋯", color = MaterialTheme.colorScheme.onBackground, fontSize = 24.sp) }
    }
}

@Composable
private fun Pill(text: Int, onClick: () -> Unit) = Text(
    stringResource(text), Modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium,
)

@Composable
fun placeText(state: UiState): String {
    val p = state.place ?: return stringResource(R.string.location_title)
    return when (p.kind) {
        PlaceKind.CITY -> p.name.orEmpty()
        PlaceKind.FIX -> stringResource(R.string.place_fix)
        PlaceKind.PINNED -> stringResource(R.string.place_pinned)
        PlaceKind.AGED -> { val now = SystemClock.elapsedRealtime(); stringResource(R.string.place_saved, DateUtils.getRelativeTimeSpanString(p.fixedAt, now, DateUtils.MINUTE_IN_MILLIS).toString()) }
    }
}

/** Shown in place of the direction until the phone knows where it is. Most of the time that is quicker than reading this, so it waits a moment. */
@Composable
private fun Finding(locationOn: Boolean, onPlace: () -> Unit) {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(800); slow = true }
    if (!slow) return
    Text(stringResource(if (locationOn) R.string.finding else R.string.location_off), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    TextButton(onPlace, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.choose_city)) }
}

/** The exact numbers, for people who want to compare with another map or compass. */
@Composable
fun numbers(state: UiState): String {
    val q = state.qibla ?: return ""
    val t = state.tracked
    val lines = mutableListOf(
        stringResource(R.string.qibla_at, q.azimuth.roundToInt() % 360) + (t?.heading?.let { " · " + stringResource(R.string.you_face, it.roundToInt() % 360) } ?: ""),
        stringResource(R.string.north_is_zero, NumberFormat.getIntegerInstance().format((q.distance / 1000).roundToInt())),
    )
    if (t != null && t.reading.error < 90) lines += stringResource(R.string.num_error, ceil(t.reading.error).toInt())
    state.place?.takeIf { it.kind == PlaceKind.FIX && it.errorMetres in 1.0..10_000.0 }?.let { lines += stringResource(R.string.place_fix_error, ceil(it.errorMetres).toInt()) }
    if (t?.source == Source.ALIGNED) {
        state.alignmentDifference?.let { abs(it).roundToInt() }?.takeIf { it <= 10 }?.let { lines += stringResource(R.string.check_other_near, it) }
        t.compassDifference?.takeIf { t.compass.level == Level.GOOD }?.let { abs(it).roundToInt() }?.takeIf { it <= 10 }?.let { lines += stringResource(R.string.check_compass_near, it) }
    }
    return lines.joinToString("\n")
}

/** The direction is unclear because of the location: either the Kaaba is close, or the phone has no idea where it is. */
@Composable
private fun nearText(state: UiState) = stringResource(if ((state.qibla?.distance ?: 0.0) < 100_000) R.string.p_near else R.string.p_where)

private val Purple = Color(0xFF8250C4)
private val Blue = Color(0xFF1D6FD1)
private val Grey = Color(0xFF8A8F8C)

/** What the colours on the map mean. */
@Composable
private fun Legend(trusted: Boolean, hanafi: Boolean, onHide: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    @Composable fun item(color: Color, text: Int, modifier: Modifier = Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(color, RoundedCornerShape(3.dp)))
        Text(stringResource(text), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall)
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface.copy(alpha = 0.95f)).padding(start = 14.dp, top = 10.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item(Color(0xFF0B6B50), R.string.legend_exact)
        if (hanafi) item(Purple, R.string.legend_hanafi)
        Row(verticalAlignment = Alignment.CenterVertically) {
            item(if (trusted) Blue else Grey, R.string.legend_you, Modifier.weight(1f))
            TextButton(onHide) { Text(stringResource(R.string.legend_hide)) }
        }
    }
}

@Composable
private fun Dial(turn: Double?, arrow: Color, ring: Color, size: Dp, trusted: Boolean) {
    val label = stringResource(R.string.dial)
    Canvas(Modifier.widthIn(max = size).fillMaxWidth().aspectRatio(1f).padding(12.dp).semantics { contentDescription = label }) {
        val r = this.size.minDimension / 2
        val u = r / 100
        val inner = r - 14 * u
        drawCircle(ring, inner, style = Stroke(2 * u))
        // A beam to the top of the screen: the way you are facing. The same beam is on the map.
        val beam = if (trusted) Blue else Grey
        drawArc(
            Brush.radialGradient(listOf(beam.copy(alpha = 0.30f), beam.copy(alpha = 0.10f)), center, inner),
            -90f - 25, 50f, true, Offset(center.x - inner, center.y - inner), Size(inner * 2, inner * 2),
        )
        if (turn == null) return@Canvas
        rotate(turn.toFloat()) {
            kaaba(Offset(center.x, center.y - inner), 15 * u)
            val a = Path().apply {
                moveTo(center.x, center.y - 62 * u)
                lineTo(center.x + 30 * u, center.y + 42 * u)
                lineTo(center.x, center.y + 22 * u)
                lineTo(center.x - 30 * u, center.y + 42 * u)
                close()
            }
            drawPath(a, arrow)
        }
    }
}

/** What to do now. A bad reading gives no number to follow. */
@Composable
private fun Guidance(turn: Double?, state: UiState, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    if (turn == null || state.tracked?.reading?.level == Level.BAD) return
    if (abs(turn) <= Quality.ALIGNED) {
        Text(
            stringResource(if (state.aligned) R.string.facing else R.string.about_facing), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = if (state.aligned) colors.primary else colors.onBackground, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
        )
        return
    }
    val word = stringResource(if (turn > 0) R.string.turn_right else R.string.turn_left)
    val degrees = stringResource(R.string.degrees, abs(turn).roundToInt())
    if (compact) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(word, fontSize = 24.sp); Text(degrees, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
    } else {
        Text(word, fontSize = 22.sp)
        Text(degrees, fontSize = 56.sp, lineHeight = 62.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** One line on how far to trust the direction. A bad reading adds the reason and one way out, and can't be hidden. */
@Composable
private fun Status(state: UiState, onWay: (Way) -> Unit, onCalibrate: () -> Unit) {
    val tracked = state.tracked ?: return
    val reading = tracked.reading
    val colors = MaterialTheme.colorScheme
    val set = state.alignedBy.takeIf { tracked.source == Source.ALIGNED }
    val expired = set != null && reading.level == Level.BAD && reading.problem == Problem.NONE

    if (reading.level != Level.BAD) {
        val word = when {
            set != null -> stringResource(if (set.sky) R.string.set_by_sky else R.string.set_by_map)
            tracked.source == Source.HELD -> stringResource(R.string.reading_held)
            reading.level == Level.GOOD -> stringResource(R.string.reading_good)
            else -> stringResource(R.string.reading_fair) + stringResource(R.string.comma) + stringResource(R.string.error_about, ceil(reading.error).toInt())
        }
        Text(word, Modifier.padding(top = 4.dp), color = if (reading.level == Level.GOOD && tracked.source != Source.HELD) colors.primary else colors.tertiary, textAlign = TextAlign.Center)
        val other = state.alignmentDifference?.let { abs(it).roundToInt() }
        val compass = tracked.compassDifference?.takeIf { tracked.compass.level == Level.GOOD }?.let { abs(it).roundToInt() }
        val warning = when {
            set == null -> null
            other != null && other > 10 -> stringResource(R.string.check_other_far, other)
            compass != null && compass > 150 -> stringResource(R.string.check_backwards)
            compass != null && compass > 10 -> stringResource(R.string.check_compass_far, compass)
            else -> null
        }
        if (warning != null) { Reason(warning); TextButton({ onWay(set!!) }) { Text(stringResource(R.string.again)) } }
        if (set == null && reading.problem == Problem.NEEDS_CALIBRATION) TextButton(onCalibrate) { Text(stringResource(R.string.cal_title)) }
        return
    }

    if (reading.problem != Problem.NOT_FLAT && !expired) Text(
        stringResource(R.string.reading_bad), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = colors.error, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
    )
    Reason(when (reading.problem) {
        Problem.NONE -> stringResource(if (expired) R.string.set_expired else R.string.p_interference)
        Problem.NO_COMPASS -> stringResource(R.string.p_no_compass, state.qibla?.azimuth?.roundToInt()?.rem(360) ?: 0)
        Problem.NOT_FLAT -> stringResource(R.string.p_not_flat)
        Problem.INTERFERENCE -> stringResource(R.string.p_interference)
        Problem.NEEDS_CALIBRATION -> stringResource(R.string.p_calibrate)
        Problem.FIELD_TOO_WEAK -> stringResource(R.string.p_weak)
        Problem.NEAR_KAABA -> nearText(state)
        Problem.MODEL_EXPIRED -> stringResource(R.string.p_expired)
    })
    val way = suggested(state)
    val action: Pair<Int, () -> Unit>? = when {
        expired -> R.string.again to { onWay(set!!) }
        reading.problem == Problem.NEEDS_CALIBRATION -> R.string.cal_title to onCalibrate
        reading.problem == Problem.NOT_FLAT || reading.problem == Problem.NEAR_KAABA || way == null -> null
        else -> when (way) { Way.SUN -> R.string.use_sun; Way.MOON -> R.string.use_moon; else -> R.string.cal_use_map } to { onWay(way) }
    }
    if (action != null) Button(action.second, Modifier.padding(top = 12.dp).heightIn(min = 52.dp)) { Text(stringResource(action.first)) }
}

@Composable
private fun Reason(text: String) = Text(text, Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
