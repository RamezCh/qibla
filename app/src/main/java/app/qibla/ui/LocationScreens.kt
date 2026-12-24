package app.qibla.ui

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
import app.qibla.location.City
import app.qibla.location.Places
import app.qibla.location.plain
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun WelcomeScreen(searching: Boolean, locationOn: Boolean, onLocate: () -> Unit, onCity: () -> Unit, onLanguage: () -> Unit) {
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
        TextButton(onLanguage, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.other_language)) }
    }
}

@Composable
fun LocationScreen(places: Places, onLocate: () -> Unit, onBack: () -> Unit, onLanguage: () -> Unit, onCity: (City) -> Unit) {
    var query by remember { mutableStateOf("") }
    val inArabic = Language.isArabic(LocalContext.current)
    val found by produceState(emptyList<Pair<String, City>>(), query, inArabic) {
        value = withContext(Dispatchers.Default) {
            val q = plain(query.trim())
            places.cities.asSequence().mapNotNull { c -> c.match(q, inArabic)?.let { it to c } }.take(50).toList()
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.location_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onLanguage) { Text(stringResource(R.string.other_language)) }
            TextButton(onBack) { Text(stringResource(R.string.back)) }
        }
        Button(onLocate, Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 52.dp)) { Text(stringResource(R.string.use_location)) }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.search_city)) }, singleLine = true)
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
