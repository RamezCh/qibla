package app.qibla.ui

import androidx.compose.ui.platform.LocalContext
import app.qibla.Language
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.qibla.R
import app.qibla.UiState
import app.qibla.Way
import app.qibla.core.MapLine
import app.qibla.core.SkyTarget
import app.qibla.core.Why
import app.qibla.core.turn
import app.qibla.map.MapAreas

@Composable
fun Header(title: Int, onBack: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    TextButton(onBack) { Text(stringResource(R.string.back)) }
}

@Composable
private fun Item(title: Int, text: String?, best: Boolean = false, faint: Boolean = false, onClick: (() -> Unit)?) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (best) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp).alpha(if (faint) 0.6f else 1f),
) {
    Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    if (text != null) Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

/** The way the app suggests instead of the compass, if any. */
fun suggested(state: UiState): Way? = when (state.advice?.why) {
    Why.SUN_UP -> Way.SUN
    Why.MOON_UP -> Way.MOON
    Why.MAP_READY -> Way.ROOM
    else -> null
}

/** Every way to find the qibla, the best one for now first. */
@Composable
fun WaysScreen(state: UiState, onWay: (Way) -> Unit, onCompass: () -> Unit, onBack: () -> Unit) {
    val best = suggested(state)
    val compassBest = state.advice?.why == Why.COMPASS_GOOD
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Header(R.string.ways, onBack)
        val ways = listOf(null, Way.ROOM, Way.STREET, Way.SUN, Way.MOON)
        ways.sortedByDescending { if (it == null) compassBest else it == best }.forEach { w ->
            // Until the location is found nobody knows which ways work here, so none is ruled out yet.
            val usable = state.place == null || when (w) { null -> true; Way.SUN -> state.sun != null; Way.MOON -> state.moon != null; else -> state.mapReady }
            val text = when (w) {
                null -> R.string.way_compass
                Way.SUN -> if (usable) R.string.way_sun else R.string.way_sun_no
                Way.MOON -> if (usable) R.string.way_moon else R.string.way_moon_no
                Way.ROOM -> if (usable) R.string.way_room else R.string.guide_map_offline
                else -> if (usable) R.string.way_street else R.string.guide_map_offline
            }
            val top = if (w == null) compassBest else w == best
            Item(
                when (w) { null -> R.string.tab_compass; Way.SUN -> R.string.guide_sky_title; Way.MOON -> R.string.guide_moon_title; Way.ROOM -> R.string.way_room_title; else -> R.string.way_street_title },
                (if (top) stringResource(R.string.best_now) + " " else "") + stringResource(text), top, !usable,
            ) { if (w == null) onCompass() else onWay(w) }
        }
    }
}

@Composable
fun MenuScreen(state: UiState, areas: MapAreas, onPlace: () -> Unit, onCalibrate: () -> Unit, onGuide: () -> Unit, onTour: () -> Unit, onLicences: () -> Unit, onPrivacy: () -> Unit, onLanguage: () -> Unit, onAreasChanged: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Header(R.string.menu, onBack)
        Item(R.string.tour_title, stringResource(R.string.menu_tour), onClick = onTour)
        Item(R.string.location_title, placeText(state), onClick = onPlace)
        Item(R.string.cal_title, stringResource(R.string.menu_compass), onClick = onCalibrate)
        Item(R.string.which, stringResource(R.string.menu_guide), onClick = onGuide)
        // The globe helps someone who can't read the language the app is in.
        Item(R.string.menu_language, "🌐  " + Language.name(LocalContext.current), onClick = onLanguage)
        Item(R.string.menu_numbers, numbers(state), onClick = null)
        state.place?.let { p ->
            Item(R.string.menu_offline, null, onClick = null)
            Column(Modifier.padding(horizontal = 16.dp)) { SaveRow(areas, p.at, onAreasChanged) }
        }
        Item(R.string.privacy_title, null, onClick = onPrivacy)
        Item(R.string.lic_title, null, onClick = onLicences)
    }
}

/** The steps for one way of setting the direction. */
@Composable
fun WayScreen(state: UiState, way: Way, areas: MapAreas, onWay: (Way) -> Unit, onSky: (SkyTarget) -> Unit, onMap: (MapLine) -> Unit, onSpot: () -> Unit, onRemoveSpot: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Header(when (way) { Way.SUN -> R.string.guide_sky_title; Way.MOON -> R.string.guide_moon_title; Way.ROOM -> R.string.way_room_title; else -> R.string.way_street_title }, onBack)
        val body = Modifier.weight(1f).fillMaxWidth()
        if (way.sky) SkyAligner(state, way == Way.SUN, onSky, body) else MapAligner(state, areas, way, onWay, onMap, onSpot, onRemoveSpot, body)
    }
}

@Composable
private fun SkyAligner(state: UiState, sun: Boolean, onLinedUp: (SkyTarget) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val target = if (sun) state.sun else state.moon
    Column(modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
        if (target == null) Text(stringResource(if (sun) R.string.sun_not_now else R.string.moon_not_now), color = colors.error, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        GuideClip(if (sun) Clip.SHADOW else Clip.MOON, 170.dp)
        Text(stringResource(if (sun) R.string.sun_steps else R.string.moon_steps), Modifier.fillMaxWidth())
        if (sun) Text(stringResource(R.string.sun_safety), color = colors.error, fontWeight = FontWeight.Medium)
        if (state.clockUnsure) Text(stringResource(R.string.clock_unsure), color = colors.error, fontWeight = FontWeight.Medium)
        if (target != null) {
            if (state.hasGyroscope) LineUpButton(state) { onLinedUp(target) }
            else state.qibla?.let { Text(angleFrom(turn(target.heading, it.azimuth)), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
fun GuideScreen(onCalibrate: () -> Unit, onSources: () -> Unit, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Header(R.string.which, onBack)
        Text(stringResource(R.string.guide_intro), color = colors.onSurfaceVariant)
        @Composable fun section(title: Int, offline: Int, body: Int, clip: Clip? = null, calibration: Boolean? = false) {
            Text(stringResource(title), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(stringResource(offline), color = colors.primary, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
            if (calibration != null) Text(stringResource(if (calibration) R.string.cal_needed else R.string.cal_none), color = if (calibration) colors.tertiary else colors.primary, style = MaterialTheme.typography.bodyMedium)
            if (clip != null) GuideClip(clip, 170.dp)
            Text(stringResource(body))
        }
        section(R.string.tab_compass, R.string.guide_offline, R.string.guide_compass, Clip.COMPASS, true)
        TextButton(onCalibrate) { Text(stringResource(R.string.cal_title)) }
        section(R.string.guide_sky_title, R.string.guide_offline, R.string.guide_sky, Clip.SHADOW)
        section(R.string.guide_moon_title, R.string.guide_offline, R.string.guide_moon, Clip.MOON)
        section(R.string.guide_map_title, R.string.guide_map_offline, R.string.guide_map, Clip.STREET)
        section(R.string.guide_room_title, R.string.guide_map_offline, R.string.guide_room, Clip.ROOM)
        section(R.string.guide_carry_title, R.string.guide_offline, R.string.guide_carry, Clip.CARRY)
        section(R.string.guide_check_title, R.string.guide_offline, R.string.guide_check, calibration = null)
        Text(stringResource(R.string.zone_title), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.zone_body))
        TextButton(onSources) { Text(stringResource(R.string.src_open)) }
        Text(stringResource(R.string.guide_limits), Modifier.padding(vertical = 16.dp), color = colors.onSurfaceVariant)
    }
}

/** Where the limits on the map come from. Readable offline; only the links need internet. */
@Composable
fun SourcesScreen(onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val links = LocalUriHandler.current
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Header(R.string.src_title, onBack)
        Text(stringResource(R.string.src_intro))
        @Composable fun heading(text: Int) = Text(stringResource(text), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        @Composable fun source(name: Int, says: Int, url: String) = Column(
            // A phone without a browser can't open links; the text is still there.
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { runCatching { links.openUri(url) } }.padding(vertical = 8.dp),
        ) {
            Text(stringResource(name), color = colors.primary, fontWeight = FontWeight.Medium, textDecoration = TextDecoration.Underline)
            Text(stringResource(says), style = MaterialTheme.typography.bodyMedium)
        }
        heading(R.string.src_hanafi)
        Text(stringResource(R.string.src_hanafi_body))
        source(R.string.src_azaadville, R.string.src_azaadville_says, "https://islamqa.org/hanafi/darulifta-azaadville/164827/deviation-from-the-direction-of-qiblah/")
        source(R.string.src_askimam, R.string.src_askimam_says, "https://islamqa.org/hanafi/askimam/2900")
        source(R.string.src_muftionline, R.string.src_muftionline_says, "https://islamqa.org/hanafi/muftionline/91111")
        source(R.string.src_seekers_h, R.string.src_seekers_h_says, "https://seekersguidance.org/answers/hanafi-fiqh/qibla-direction-prayer-validity/")
        heading(R.string.src_shafii)
        Text(stringResource(R.string.src_shafii_body))
        source(R.string.src_shafiifiqh, R.string.src_shafiifiqh_says, "https://islamqa.org/shafii/shafiifiqh/30150/qiblah-in-anadaman/")
        source(R.string.src_seekers_s, R.string.src_seekers_s_says, "https://seekersguidance.org/answers/shafii-fiqh/can-i-face-the-qiblas-general-direction/")
        Text(stringResource(R.string.src_note), Modifier.padding(vertical = 16.dp), color = colors.onSurfaceVariant)
    }
}
