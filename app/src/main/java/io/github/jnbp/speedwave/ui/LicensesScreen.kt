package io.github.jnbp.speedwave.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jnbp.speedwave.R

private const val FOLDER = "licenses"

/** The license texts that travel with the app: a list, and one of them after a tap. */
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val assets = LocalContext.current.assets
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val names = remember { assets.list(FOLDER).orEmpty().sortedBy { if (it.startsWith("NOTICE")) "" else it } }
    BackHandler(enabled = open != null) { open = null }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.padding(start = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (open != null) open = null else onBack() }, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
            }
            Text(stringResource(R.string.licenses), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        }
        val shown = open
        // In paragraphs: the longest text is too much for a single one.
        val text = remember(shown) { shown?.let { name -> assets.open("$FOLDER/$name").bufferedReader().use { it.readText() }.split("\n\n") } }
        // Each with a list of its own: a text opens at its beginning.
        key(shown) { LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 48.dp)) {
            if (text != null) {
                items(text) { Text(it, fontSize = 14.sp, modifier = Modifier.padding(bottom = 12.dp)) }
            } else {
                items(names) { name ->
                    Text(
                        name.removeSuffix(".txt").replace('-', ' '), fontSize = 17.sp,
                        modifier = Modifier.fillMaxWidth().clickable { open = name }.padding(vertical = 14.dp),
                    )
                }
            }
        } }
    }
}
