package app.qibla.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.qibla.R

/** What the app is built with. The licence texts are bundled in assets/licences.txt, so they can be read offline. */
@Composable
fun LicencesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val all = remember {
        context.assets.open("licences.txt").bufferedReader().readText().removePrefix("### ").split("\n### ").map { it.substringBefore('\n') to it.substringAfter('\n').trim() }
    }
    var open by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Header(R.string.lic_title, onBack)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text(stringResource(R.string.lic_data), Modifier.padding(vertical = 8.dp))
                Text(stringResource(R.string.lic_libraries), Modifier.padding(vertical = 8.dp), fontWeight = FontWeight.SemiBold)
            }
            items(all) { (name, text) ->
                // The names and licences are in English in every language.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Column(Modifier.fillMaxWidth().clickable { open = if (open == name) null else name }.padding(vertical = 12.dp)) {
                        Text(name, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                        if (open == name) Text(text, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
