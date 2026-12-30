package de.andreasgiemza.turnus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.andreasgiemza.turnus.R
import de.andreasgiemza.turnus.data.LogEntry

/** Everything that has ever happened, newest first. */
@Composable
fun LogScreen(log: List<LogEntry>) {
    Column(Modifier.fillMaxSize()) {
        TitleBar(stringResource(R.string.log))
        if (log.isEmpty()) {
            Text(stringResource(R.string.empty_log), Modifier.padding(32.dp), textAlign = TextAlign.Center)
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            val entries = log.asReversed()
            itemsIndexed(entries) { index, entry ->
                // Start with the date whenever a new day begins.
                val day = entry.time.toLocalDate()
                if (index == 0 || entries[index - 1].time.toLocalDate() != day) {
                    Text(
                        day.text(), Modifier.padding(top = 16.dp, bottom = 4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Row(Modifier.padding(vertical = 6.dp), Arrangement.spacedBy(16.dp)) {
                    Text(entry.text(LocalResources.current), Modifier.weight(1f))
                    Text(
                        entry.time.toLocalTime().text(LocalContext.current),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
