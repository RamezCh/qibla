package app.qibla.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.qibla.Language
import app.qibla.R
import app.qibla.UiState
import app.qibla.location.City
import app.qibla.location.PlaceKind
import app.qibla.location.Places
import app.qibla.location.plain
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun WelcomeScreen(searching: Boolean, locationOn: Boolean, onLocate: () -> Unit, onCity: () -> Unit, onPrivacy: () -> Unit, onLanguage: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.welcome), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(if (searching && !locationOn) R.string.location_off else if (searching) R.string.finding else R.string.welcome_body),
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        if (!searching) Button(onLocate, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.use_location)) }
        TextButton(onCity, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.choose_city)) }
        TextButton(onLanguage, Modifier.heightIn(min = 48.dp)) { Text("🌐  " + Language.name(LocalContext.current)) }
        TextButton(onPrivacy, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.privacy_title), style = MaterialTheme.typography.bodySmall) }
    }
}

/** Every language, named in itself and in the language in use. The one in use is marked. Choosing one changes the app at once. */
@Composable
fun LanguageScreen(onLanguage: (String) -> Unit, onBack: () -> Unit) {
    val current = Language.current(LocalContext.current)
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp)) {
        Header(R.string.menu_language, onBack)
        Column(Modifier.selectableGroup()) {
            Language.all.forEach { (tag, name) ->
                val on = tag == current
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (on) colors.secondaryContainer else Color.Transparent)
                        .selectable(on, role = Role.RadioButton) { onLanguage(tag) }.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                    if (on) Text("✓", color = colors.primary, fontWeight = FontWeight.Bold)
                    else Text(Locale.forLanguageTag(tag).getDisplayLanguage(Locale.forLanguageTag(current)), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** The privacy policy in short, readable offline, with a link to the full one. */
@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    val links = LocalUriHandler.current
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header(R.string.privacy_title, onBack)
        Text(stringResource(R.string.privacy_body))
        TextButton({ runCatching { links.openUri("https://github.com/RamezCh/qibla/blob/main/PRIVACY.md") } }) { Text(stringResource(R.string.privacy_full)) }
    }
}

@Composable
fun LocationScreen(places: Places, state: UiState, onKeep: (Boolean) -> Unit, onLocate: () -> Unit, onSpot: () -> Unit, onRemoveSpot: () -> Unit, onBack: () -> Unit, onCity: (City) -> Unit) {
    val keep = state.keepCity; val saved = state.savedCity
    val pinned = state.place?.kind == PlaceKind.PINNED
    var query by remember { mutableStateOf("") }
    val language = Language.current(LocalContext.current)
    var asking by rememberSaveable { mutableStateOf(false) }
    if (asking) AlertDialog(
        { asking = false },
        confirmButton = { TextButton({ asking = false; onKeep(true) }) { Text(stringResource(R.string.keep_yes)) } },
        dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.keep_no)) } },
        title = { Text(stringResource(R.string.keep_title)) }, text = { Text(stringResource(R.string.keep_body)) },
    )
    val found by produceState(emptyList<Pair<String, City>>(), query, language) {
        value = withContext(Dispatchers.Default) {
            val q = plain(query.trim())
            places.cities.asSequence().mapNotNull { c -> c.match(q, language)?.let { it to c } }.take(50).toList()
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp)) {
        Header(R.string.location_title, onBack)
        if (pinned) Button(onRemoveSpot, Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 52.dp)) { Text(stringResource(R.string.spot_remove)) }
        else Button(onLocate, Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 52.dp)) { Text(stringResource(R.string.use_location)) }
        if (state.place != null) FilledTonalButton(onSpot, Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 52.dp)) { Text(stringResource(if (pinned) R.string.spot_move else R.string.spot_set)) }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.search_city)) }, singleLine = true)
        Row(Modifier.fillMaxWidth().toggleable(keep, role = Role.Switch) { if (it) asking = true else onKeep(false) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (saved != null) stringResource(R.string.keep_saved, saved) else stringResource(R.string.keep_city))
                if (keep) Text(stringResource(if (saved != null) R.string.keep_off else R.string.keep_choose), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(keep, null)
        }
        LazyColumn(Modifier.weight(1f)) {
            items(found) { (name, c) ->
                Row(Modifier.fillMaxWidth().clickable { onCity(c.copy(name = name)) }.padding(vertical = 14.dp)) {
                    Text(name, Modifier.weight(1f))
                    Text(Locale.Builder().setRegion(c.country).build().displayCountry, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(stringResource(R.string.city_credit), Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
