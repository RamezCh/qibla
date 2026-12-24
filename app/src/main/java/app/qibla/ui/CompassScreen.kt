package app.qibla.ui

import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import app.qibla.Tab
import app.qibla.UiState
import app.qibla.core.Level
import app.qibla.core.Problem
import app.qibla.core.Quality
import app.qibla.core.Source
import app.qibla.location.PlaceKind
import app.qibla.map.MapAreas
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
fun Direction(state: UiState, areas: MapAreas, onLook: (Look) -> Unit, onAgain: () -> Unit, onCalibrate: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val reading = state.tracked?.reading
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(state.aligned) { if (state.aligned) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }

    // The text below must stay on screen, so the picture takes what is left.
    BoxWithConstraints(modifier) {
    val picture = (maxHeight - 340.dp).coerceIn(170.dp, 330.dp)
    Column(
        Modifier.fillMaxWidth().heightIn(min = maxHeight).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // No arrow at all when the direction is meaningless.
        val turn = state.turn?.takeIf { reading?.problem !in listOf(Problem.NEAR_KAABA, Problem.NOT_FLAT) || reading?.level != Level.BAD }
        val arrow = when {
            state.aligned -> colors.primary
            reading?.level == Level.BAD -> colors.outlineVariant
            else -> colors.onBackground
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Look.entries.forEach { l ->
                FilterChip(state.look == l, { onLook(l) }, { Text(stringResource(when (l) { Look.ARROW -> R.string.look_arrow; Look.MAP_2D -> R.string.look_2d; Look.MAP_3D -> R.string.look_3d })) })
            }
        }
        val place = state.place
        val f = facing(state)
        when {
            state.look == Look.ARROW || place == null -> Dial(turn, arrow, if (state.aligned) colors.primary else colors.outlineVariant, picture + 40.dp)
            !state.mapReady -> Text(stringResource(R.string.map_offline), Modifier.padding(24.dp), color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            else -> {
                QiblaMap(place, areas, f, state.look == Look.MAP_3D, Modifier.fillMaxWidth().height(picture).clip(RoundedCornerShape(16.dp)))
                Text(
                    stringResource(if (f?.trusted == false) R.string.facing_untrusted else R.string.map_legend), Modifier.padding(top = 4.dp),
                    color = if (f?.trusted == false) colors.error else colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Guidance(turn, state.aligned, reading?.level)
            Spacer(Modifier.heightIn(min = 16.dp))
            if (state.tracked?.source == Source.ALIGNED) AlignedStatus(state, onAgain) else if (reading != null) {
                Status(state)
                if (reading.problem != Problem.NO_COMPASS && (reading.level != Level.GOOD || !state.everCalibrated)) TextButton(onCalibrate) { Text(stringResource(R.string.cal_title)) }
            }
        }

        state.qibla?.let {
            Text(
                stringResource(R.string.qibla_from_north, it.azimuth.roundToInt() % 360, NumberFormat.getIntegerInstance().format((it.distance / 1000).roundToInt())) +
                    // Both numbers together let people compare with another map or compass.
                    (state.tracked?.heading?.let { h -> "\n" + stringResource(R.string.you_face, h.roundToInt() % 360) } ?: ""),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 8.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    }
}

@Composable
fun placeText(state: UiState): String {
    val p = state.place ?: return ""
    return when (p.kind) {
        PlaceKind.CITY -> p.name.orEmpty()
        PlaceKind.FIX -> if (p.errorMetres in 1.0..10_000.0) stringResource(R.string.place_fix_error, ceil(p.errorMetres).toInt()) else stringResource(R.string.place_fix)
        PlaceKind.PINNED -> stringResource(R.string.place_pinned)
        PlaceKind.SAVED -> stringResource(R.string.place_saved, DateUtils.getRelativeTimeSpanString(p.epochMillis).toString())
    }
}

/** The direction is unclear because of the location: either the Kaaba is close, or the phone has no idea where it is. */
@Composable
private fun nearText(state: UiState) = stringResource(if ((state.qibla?.distance ?: 0.0) < 100_000) R.string.p_near else R.string.p_where)

@Composable
private fun Dial(turn: Double?, arrow: Color, ring: Color, size: Dp) {
    val label = stringResource(R.string.dial)
    val marker = MaterialTheme.colorScheme.onBackground
    Canvas(Modifier.widthIn(max = size).fillMaxWidth().aspectRatio(1f).padding(12.dp).semantics { contentDescription = label }) {
        val r = this.size.minDimension / 2
        val u = r / 100
        val inner = r - 14 * u
        drawCircle(ring, inner, style = Stroke(2 * u))
        // A beam to the top of the screen: the way you are facing. The same beam is on the map.
        val blue = Color(0xFF1D6FD1)
        drawArc(
            Brush.radialGradient(listOf(blue.copy(alpha = 0.45f), blue.copy(alpha = 0.10f)), center, inner),
            -90f - 25, 50f, true, Offset(center.x - inner, center.y - inner), Size(inner * 2, inner * 2),
        )
        drawLine(marker, Offset(center.x, center.y - inner - 5 * u), Offset(center.x, center.y - inner + 5 * u), 3 * u)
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

@Composable
private fun Guidance(turn: Double?, aligned: Boolean, level: Level?) {
    val colors = MaterialTheme.colorScheme
    if (turn == null) return
    if (abs(turn) <= Quality.ALIGNED) {
        val text = if (aligned) R.string.facing else R.string.about_facing
        if (level != Level.BAD) Text(
            stringResource(text), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = if (aligned) colors.primary else colors.onBackground, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
        )
        return
    }
    val tint = if (level == Level.BAD) colors.onSurfaceVariant else colors.onBackground
    Text(stringResource(if (turn > 0) R.string.turn_right else R.string.turn_left), color = tint, fontSize = 20.sp)
    Text(stringResource(R.string.degrees, abs(turn).roundToInt()), color = tint, fontSize = 48.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Status(state: UiState) {
    val tracked = state.tracked ?: return
    val reading = tracked.reading
    val colors = MaterialTheme.colorScheme
    val (word, color) = when {
        tracked.source == Source.HELD -> R.string.reading_held to colors.tertiary
        reading.level == Level.GOOD -> R.string.reading_good to colors.primary
        reading.level == Level.FAIR -> R.string.reading_fair to colors.tertiary
        else -> R.string.reading_bad to colors.error
    }
    val error = if (reading.error < 90) stringResource(R.string.comma) + stringResource(R.string.error_about, ceil(reading.error).toInt()) else ""
    Text(stringResource(word) + error, color = color, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    val help = when (reading.problem) {
        Problem.NONE -> stringResource(R.string.check_clear)
        Problem.NO_COMPASS -> stringResource(R.string.p_no_compass, state.qibla?.azimuth?.roundToInt()?.rem(360) ?: 0)
        Problem.NOT_FLAT -> stringResource(R.string.p_not_flat)
        Problem.INTERFERENCE -> stringResource(R.string.p_interference)
        Problem.NEEDS_CALIBRATION -> stringResource(R.string.p_calibrate)
        Problem.FIELD_TOO_WEAK -> stringResource(R.string.p_weak)
        Problem.NEAR_KAABA -> nearText(state)
        Problem.MODEL_EXPIRED -> stringResource(R.string.p_expired)
    }
    Text(help, Modifier.padding(top = 4.dp), color = colors.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
}

/** Status for a direction set by the sun, moon or map, with the compass as a double check. */
@Composable
private fun AlignedStatus(state: UiState, onAgain: () -> Unit) {
    val tracked = state.tracked ?: return
    val colors = MaterialTheme.colorScheme
    val reading = tracked.reading
    val expired = reading.level == Level.BAD && reading.problem == Problem.NONE
    val title = when {
        reading.problem == Problem.NOT_FLAT -> stringResource(R.string.p_not_flat)
        reading.problem == Problem.NEAR_KAABA -> nearText(state)
        expired -> stringResource(R.string.set_expired)
        else -> stringResource(if (state.alignedBy == Tab.MAP) R.string.set_by_map else R.string.set_by_sky) + stringResource(R.string.comma) +
            stringResource(R.string.error_about, ceil(reading.error).toInt())
    }
    Text(title, color = if (reading.level == Level.GOOD) colors.primary else colors.tertiary, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    val other = state.alignmentDifference?.let { abs(it).roundToInt() }
    val compass = tracked.compassDifference?.let { abs(it).roundToInt() }
    val check = when {
        expired || reading.level == Level.BAD -> null
        other != null && other > 10 -> stringResource(R.string.check_other_far, other)
        other != null -> stringResource(R.string.check_other_near, other)
        compass == null -> null
        tracked.compass.level != Level.GOOD -> stringResource(R.string.check_compass_bad)
        compass <= 10 -> stringResource(R.string.check_compass_near, compass)
        compass > 150 -> stringResource(R.string.check_backwards)
        else -> stringResource(R.string.check_compass_far, compass)
    }
    if (check != null) Text(check, Modifier.padding(top = 4.dp), color = colors.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    TextButton(onAgain) { Text(stringResource(if (state.tab == Tab.COMPASS) R.string.use_compass else R.string.again)) }
}
