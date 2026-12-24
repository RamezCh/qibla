package app.qibla.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.qibla.R
import app.qibla.Tab
import app.qibla.UiState
import app.qibla.core.MapLine
import app.qibla.core.Method
import app.qibla.core.SkyTarget
import app.qibla.core.Why
import app.qibla.core.turn
import app.qibla.map.MapAreas

@Composable
fun HomeScreen(
    state: UiState, areas: MapAreas, onChangePlace: () -> Unit, onTab: (Tab) -> Unit, onGuide: () -> Unit,
    onAreasChanged: () -> Unit, onSky: (SkyTarget) -> Unit, onMap: (MapLine) -> Unit, onAgain: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(placeText(state), Modifier.weight(1f), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            TextButton(onChangePlace) { Text(stringResource(R.string.change)) }
        }
        val body = Modifier.weight(1f).fillMaxWidth()
        when {
            state.tab == Tab.COMPASS || state.alignedBy == state.tab -> Direction(state, onAgain, body)
            state.tab == Tab.SKY -> SkyAligner(state, onSky, body)
            else -> MapAligner(state, areas, onAreasChanged, onMap, body)
        }
        val tip = state.advice?.let { a ->
            when (a.why) {
                Why.SUN_UP -> R.string.tip_sun
                Why.MOON_UP -> R.string.tip_moon
                Why.MAP_READY -> R.string.tip_map
                Why.COMPASS_GOOD, Why.MOVE_AWAY -> null
            }
        }
        if (state.tab == Tab.COMPASS && tip != null) Text(
            stringResource(tip), Modifier.fillMaxWidth().padding(vertical = 4.dp), color = colors.primary, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Tab.entries.forEachIndexed { i, t ->
                SegmentedButton(state.tab == t, { onTab(t) }, SegmentedButtonDefaults.itemShape(i, Tab.entries.size), icon = {}) {
                    Text(stringResource(when (t) { Tab.COMPASS -> R.string.tab_compass; Tab.SKY -> R.string.tab_sky; Tab.MAP -> R.string.tab_map }), maxLines = 1)
                }
            }
        }
        TextButton(onGuide, Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.which)) }
    }
}

@Composable
private fun SkyAligner(state: UiState, onLinedUp: (SkyTarget) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val target = state.sky
    Column(modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
        if (target == null) {
            Text(stringResource(R.string.sky_none), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.sky_none_body), textAlign = TextAlign.Center, color = colors.onSurfaceVariant)
            return@Column
        }
        val sun = target.method == Method.SUN
        Text(stringResource(if (sun) R.string.sun_title else R.string.moon_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        LineUpPicture(sun)
        Text(stringResource(if (sun) R.string.sun_steps else R.string.moon_steps), color = colors.onSurfaceVariant)
        if (sun) Text(stringResource(R.string.sun_safety), color = colors.error, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        if (state.hasGyroscope) LineUpButton(state) { onLinedUp(target) }
        else state.qibla?.let { Text(angleFrom(turn(target.heading, it.azimuth)), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
    }
}

/** The phone from above, its top edge pointing along the shadow, or at the moon. */
@Composable
private fun LineUpPicture(sun: Boolean) {
    val ink = MaterialTheme.colorScheme.onBackground
    val soft = MaterialTheme.colorScheme.outlineVariant
    val accent = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(210.dp)) {
        val u = size.height / 100; val x = center.x
        if (sun) {
            // Object at the bottom, its shadow running up beside the phone.
            drawLine(soft, Offset(x - 22 * u, 88 * u), Offset(x - 22 * u, 8 * u), 7 * u, StrokeCap.Round)
            drawCircle(ink, 5 * u, Offset(x - 22 * u, 90 * u))
        } else {
            drawCircle(ink, 7 * u, Offset(x, 9 * u))
            drawCircle(soft, 6 * u, Offset(x + 3 * u, 7 * u))
        }
        drawRoundRect(ink, Offset(x - 13 * u, 34 * u), Size(26 * u, 52 * u), CornerRadius(4 * u), style = Stroke(1.6f * u))
        drawLine(accent, Offset(x, 76 * u), Offset(x, 44 * u), 2.4f * u, StrokeCap.Round)
        drawLine(accent, Offset(x, 43 * u), Offset(x - 6 * u, 51 * u), 2.4f * u, StrokeCap.Round)
        drawLine(accent, Offset(x, 43 * u), Offset(x + 6 * u, 51 * u), 2.4f * u, StrokeCap.Round)
    }
}

@Composable
fun GuideScreen(onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.which), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onBack) { Text(stringResource(R.string.back)) }
        }
        Text(stringResource(R.string.guide_intro), color = colors.onSurfaceVariant)
        @Composable fun section(title: Int, offline: Int, body: Int) {
            Text(stringResource(title), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(stringResource(offline), color = colors.primary, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(body))
        }
        section(R.string.tab_compass, R.string.guide_offline, R.string.guide_compass)
        section(R.string.guide_sky_title, R.string.guide_offline, R.string.guide_sky)
        section(R.string.tab_map, R.string.guide_map_offline, R.string.guide_map)
        section(R.string.guide_check_title, R.string.guide_offline, R.string.guide_check)
        Text(stringResource(R.string.guide_limits), Modifier.padding(vertical = 16.dp), color = colors.onSurfaceVariant)
    }
}
