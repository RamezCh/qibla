package app.qibla.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.qibla.R
import app.qibla.UiState
import app.qibla.core.Level
import app.qibla.core.Problem
import kotlin.math.ceil
import kotlinx.coroutines.delay

/** Three simple movements that show when they are done, then an honest result. */
@Composable
fun CalibrateScreen(state: UiState, onRestart: () -> Unit, onMap: () -> Unit, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val progress = state.calibrating ?: listOf(0f, 0f, 0f)
    val step = progress.indexOfFirst { it < 1f }
    val done = step < 0
    val haptics = LocalHapticFeedback.current
    // The phone needs a moment to settle after the movements; an earlier result could be a false alarm.
    val flat = (state.tilt ?: 90.0) <= 20
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(done, flat) { settled = false; if (flat && (done || !state.hasGyroscope)) { delay(4000); settled = true } }
    LaunchedEffect(step) { if (step != 0) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.cal_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onBack) { Text(stringResource(R.string.back)) }
        }
        Text(stringResource(R.string.cal_intro), color = colors.onSurfaceVariant)
        if (!done) GuideClip(listOf(Clip.TURN, Clip.TIP, Clip.ROLL)[step], 170.dp)
        listOf(R.string.cal_turn, R.string.cal_tip, R.string.cal_roll).forEachIndexed { i, text ->
            val ready = progress[i] >= 1f
            Text(
                (if (ready) "✓ " else "${i + 1}. ") + stringResource(text), fontWeight = if (i == step) FontWeight.SemiBold else FontWeight.Normal,
                color = if (ready) colors.primary else if (i == step) colors.onBackground else colors.onSurfaceVariant,
            )
            if (state.hasGyroscope) LinearProgressIndicator({ progress[i] }, Modifier.fillMaxWidth())
        }
        if (!state.hasGyroscope) Text(stringResource(R.string.cal_count))
        if (done || !state.hasGyroscope) {
            val r = state.tracked?.compass
            val (text, good) = when {
                r == null || !settled -> stringResource(R.string.cal_flat) to true
                r.problem == Problem.INTERFERENCE -> stringResource(R.string.cal_metal) to false
                r.level == Level.GOOD -> stringResource(R.string.cal_good, ceil(r.error).toInt()) to true
                r.problem == Problem.NEEDS_CALIBRATION -> stringResource(R.string.cal_more) to false
                else -> stringResource(R.string.cal_done) to true
            }
            Text(text, Modifier.padding(top = 8.dp), color = if (good) colors.primary else colors.error, fontWeight = FontWeight.Medium)
            Button(onBack, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cal_finish)) }
            if (!good) TextButton(onMap, Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.cal_use_map)) }
        }
        if (done) TextButton(onRestart, Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.cal_again)) }
        Text(stringResource(R.string.cal_not_needed), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}
