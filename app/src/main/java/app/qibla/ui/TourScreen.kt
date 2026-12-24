package app.qibla.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.qibla.R

private class Step(val clip: Clip, val title: Int, val body: Int)

private val steps = listOf(
    Step(Clip.COMPASS, R.string.tour_turn, R.string.tour_turn_body),
    Step(Clip.ROOM, R.string.tour_ways, R.string.tour_ways_body),
    Step(Clip.MAP, R.string.tour_map, R.string.tour_map_body),
)

/** A short introduction. It opens by itself once, and from the menu at any time. */
@Composable
fun TourScreen(onDone: () -> Unit) {
    var at by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[at]
    val last = at == steps.lastIndex
    val colors = MaterialTheme.colorScheme
    BackHandler { if (at > 0) at-- else onDone() }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.End) {
            if (!last) TextButton(onDone) { Text(stringResource(R.string.tour_skip)) }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            GuideClip(step.clip, 240.dp)
            Text(stringResource(step.title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text(stringResource(step.body), color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        Row(Modifier.padding(vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            steps.indices.forEach { Box(Modifier.size(8.dp).background(if (it == at) colors.primary else colors.outlineVariant, CircleShape)) }
        }
        Button({ if (last) onDone() else at++ }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(if (last) R.string.tour_start else R.string.tour_next)) }
    }
}
