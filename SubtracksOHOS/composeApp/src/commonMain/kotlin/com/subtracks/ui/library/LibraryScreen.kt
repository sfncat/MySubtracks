package com.subtracks.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subtracks.data.model.Album
import com.subtracks.data.model.Artist
import com.subtracks.data.model.Playlist
import com.subtracks.di.AppContainer
import com.subtracks.ui.MiniPlayer
import com.subtracks.ui.EmptyState
import kotlinx.coroutines.launch

private enum class Tab { Albums, Artists, Playlists }

@Composable
fun LibraryScreen(
    container: AppContainer,
    sourceId: Long,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val syncStatus by container.syncManager.status.collectAsState()
    val playback by container.playbackController.state.collectAsState()
    var tab by remember { mutableStateOf(Tab.Albums) }
    var query by remember { mutableStateOf("") }

    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var artists by remember { mutableStateOf<List<Artist>>(emptyList()) }
    var playlists by remember { mutableStateOf<List<Playlist>>(emptyList()) }

    LaunchedEffect(sourceId, query, syncStatus) {
        albums = container.libraryRepository.searchAlbums(sourceId, query)
        artists = container.libraryRepository.searchArtists(sourceId, query)
        playlists = container.libraryRepository.playlists(sourceId)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("subtracks", style = MaterialTheme.typography.titleLarge)
            Row {
                Button(onClick = { scope.launch { container.syncManager.sync() } }) { Text("Sync") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onOpenSettings) { Text("Settings") }
            }
        }
        if (syncStatus is com.subtracks.data.sync.SyncManager.Status.Failed) {
            val message = (syncStatus as com.subtracks.data.sync.SyncManager.Status.Failed).message
            Text("Sync failed: $message", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Tab.entries.forEach { entry ->
                Button(
                    onClick = { tab = entry },
                    modifier = Modifier.weight(1f).padding(end = 4.dp),
                ) { Text(entry.name) }
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        )
        if (albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()) {
            EmptyState(
                message = "Library is empty. Run Sync to mirror your server.",
                actionLabel = "Sync now",
                onAction = { scope.launch { container.syncManager.sync() } },
            )
        } else {
            when (tab) {
                Tab.Albums ->
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(140.dp),
                        modifier = Modifier.fillMaxSize().weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(albums, key = { it.id }) { album ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clickable { onOpenAlbum(album.id) },
                            ) {
                                Column(Modifier.padding(8.dp)) {
                                    AlbumCover(
                                        container = container,
                                        sourceId = sourceId,
                                        coverArt = album.coverArt,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        album.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        album.albumArtist.orEmpty(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                Tab.Artists ->
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    ) {
                        items(artists, key = { it.id }) { artist ->
                            Text(
                                artist.name,
                                modifier = Modifier.fillMaxWidth()
                                    .clickable { onOpenArtist(artist.id) }
                                    .padding(10.dp),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                Tab.Playlists ->
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    ) {
                        items(playlists, key = { it.id }) { playlist ->
                            Text(
                                playlist.name,
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
            }
        }
        val current = playback.current
        if (current != null) {
            MiniPlayer(
                title = current.title,
                subtitle = current.artist,
                onClick = onOpenNowPlaying,
            )
        }
    }
}
