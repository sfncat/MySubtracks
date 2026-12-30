package com.subtracks.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subtracks.data.model.Album
import com.subtracks.di.AppContainer
import com.subtracks.ui.MiniPlayer

@Composable
fun ArtistDetailScreen(
    container: AppContainer,
    sourceId: Long,
    artistId: String,
    onOpenAlbum: (String) -> Unit,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    var artistName by remember { mutableStateOf("") }
    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    val playback by container.playbackController.state.collectAsState()

    LaunchedEffect(sourceId, artistId) {
        val artist = container.libraryRepository.artists(sourceId).firstOrNull { it.id == artistId }
        artistName = artist?.name.orEmpty()
        val name = artistName
        albums = container.libraryRepository.albums(sourceId).filter { album ->
            album.artistId == artistId ||
                album.artists.any { it.id == artistId } ||
                (name.isNotEmpty() && album.albumArtist == name)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onBack) { Text("Back") }
            Spacer(Modifier.width(12.dp))
            Text(artistName.ifEmpty { "Artist" }, style = MaterialTheme.typography.titleLarge)
        }
        if (albums.isEmpty()) {
            Text("No albums", modifier = Modifier.padding(12.dp))
        } else {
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
