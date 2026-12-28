package com.subtracks.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.subtracks.di.AppContainer
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    container: AppContainer,
    onAddServer: () -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sources by container.sourceRepository.sources.collectAsState()
    val prefs by container.sourceRepository.preferences.collectAsState()
    val syncStatus by container.syncManager.status.collectAsState()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onBack) { Text("Back") }
            Spacer(Modifier.width(12.dp))
            Text("Settings", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(16.dp))
        Text("Servers", style = MaterialTheme.typography.titleMedium)
        LazyColumn(Modifier.weight(1f)) {
            items(sources, key = { it.id }) { source ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${source.name} (${source.address})", modifier = Modifier.weight(1f))
                    if (source.isActive) {
                        Text("Active")
                    } else {
                        Button(onClick = { scope.launch { container.sourceRepository.setActive(source.id) } }) { Text("Use") }
                    }
                }
            }
        }
        Row {
            Button(onClick = onAddServer) { Text("Add server") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { scope.launch { container.syncManager.sync() } }) { Text("Sync now") }
        }
        Text("Sync status: ${syncStatus::class.simpleName}")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = prefs.offlineMode,
                onCheckedChange = { enabled ->
                    scope.launch { container.sourceRepository.updatePreferences { it.copy(offlineMode = enabled) } }
                },
            )
            Text("Offline mode")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = prefs.scrobbling,
                onCheckedChange = { enabled ->
                    scope.launch { container.sourceRepository.updatePreferences { it.copy(scrobbling = enabled) } }
                },
            )
            Text("Scrobbling")
        }
    }
}
