package app.qibla.ui

import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.qibla.R
import app.qibla.Tab
import app.qibla.UiState
import app.qibla.core.Level
import app.qibla.core.Problem
import app.qibla.core.Quality
import app.qibla.core.Source
import app.qibla.location.PlaceKind
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
fun Direction(state: UiState, onAgain: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val reading = state.tracked?.reading
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(state.aligned) { if (state.aligned) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }

    Column(
        modifier.verticalScroll(rememberScrollState()),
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
        Dial(turn, arrow, if (state.aligned) colors.primary else colors.outlineVariant)

        Column(Modifier.heightIn(min = 170.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Guidance(turn, state.aligned, reading?.level)
            Spacer(Modifier.heightIn(min = 16.dp))
            if (state.tracked?.source == Source.ALIGNED) AlignedStatus(state, onAgain) else if (reading != null) Status(state)
        }

        state.qibla?.let {
            Text(
                stringResource(R.string.qibla_from_north, it.azimuth.roundToInt() % 360, NumberFormat.getIntegerInstance().format((it.distance / 1000).roundToInt())),
                Modifier.padding(vertical = 8.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
fun placeText(state: UiState): String {
    val p = state.place ?: return ""
    return when (p.kind) {
        PlaceKind.CITY -> p.name.orEmpty()
        PlaceKind.FIX -> if (p.errorMetres > 0) stringResource(R.string.place_fix_error, ceil(p.errorMetres).toInt()) else stringResource(R.string.place_fix)
        PlaceKind.SAVED -> stringResource(R.string.place_saved, DateUtils.getRelativeTimeSpanString(p.epochMillis).toString())
    }
}

@Composable
private fun Dial(turn: Double?, arrow: Color, ring: Color) {
    val label = stringResource(R.string.dial)
    val marker = MaterialTheme.colorScheme.onBackground
    val gold = Color(0xFFD9A93A)
    Canvas(Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(1f).padding(12.dp).semantics { contentDescription = label }) {
        val r = size.minDimension / 2
        val u = r / 100
        val inner = r - 14 * u
        drawCircle(ring, inner, style = Stroke(2 * u))
        // Fixed notch: the way the phone points.
        drawLine(marker, Offset(center.x, center.y - inner - 5 * u), Offset(center.x, center.y - inner + 5 * u), 3 * u)
        if (turn == null) return@Canvas
        rotate(turn.toFloat()) {
            val w = 15 * u
            val top = Offset(center.x - w / 2, center.y - inner - w / 2)
            drawRoundRect(Color(0xFF1B1B1B), top, Size(w, w), CornerRadius(2 * u))
            drawRoundRect(gold, top, Size(w, w), CornerRadius(2 * u), style = Stroke(1 * u))
            drawRect(gold, Offset(top.x, top.y + w * 0.28f), Size(w, 2 * u))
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
    val error = if (reading.error < 90) ", " + stringResource(R.string.error_about, ceil(reading.error).toInt()) else ""
    Text(stringResource(word) + error, color = color, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    val help = when (reading.problem) {
        Problem.NONE -> stringResource(R.string.check_clear)
        Problem.NO_COMPASS -> stringResource(R.string.p_no_compass, state.qibla?.azimuth?.roundToInt()?.rem(360) ?: 0)
        Problem.NOT_FLAT -> stringResource(R.string.p_not_flat)
        Problem.INTERFERENCE -> stringResource(R.string.p_interference)
        Problem.NEEDS_CALIBRATION -> stringResource(R.string.p_calibrate)
        Problem.FIELD_TOO_WEAK -> stringResource(R.string.p_weak)
        Problem.NEAR_KAABA -> stringResource(R.string.p_near)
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
        reading.problem == Problem.NEAR_KAABA -> stringResource(R.string.p_near)
        expired -> stringResource(R.string.set_expired)
        else -> stringResource(if (state.tab == Tab.MAP) R.string.set_by_map else R.string.set_by_sky) + ", " +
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
    TextButton(onAgain) { Text(stringResource(R.string.again)) }
}
