package com.subtracks.ui.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.subtracks.data.model.Album
import com.subtracks.data.model.Song
import com.subtracks.di.AppContainer
import com.subtracks.ui.MiniPlayer
import kotlinx.coroutines.launch

@Composable
fun AlbumDetailScreen(
    container: AppContainer,
    sourceId: Long,
    albumId: String,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var album by remember { mutableStateOf<Album?>(null) }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var artwork by remember { mutableStateOf<ImageBitmap?>(null) }
    val playback by container.playbackController.state.collectAsState()

    LaunchedEffect(sourceId, albumId) {
        val found = container.libraryRepository.albums(sourceId).firstOrNull { it.id == albumId }
        album = found
        songs = container.libraryRepository.albumSongs(sourceId, albumId)
        artwork = container.coverArtLoader.load(sourceId, found?.coverArt, thumbnail = true)
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onBack) { Text("Back") }
            Spacer(Modifier.width(12.dp))
            artwork?.let {
                Image(
                    bitmap = it,
                    contentDescription = "Album art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp),
                )
                Spacer(Modifier.width(12.dp))
            }
            Text(album?.name ?: "Album", style = MaterialTheme.typography.titleLarge)
        }
        Button(
            onClick = { scope.launch { container.playbackController.playAlbum(sourceId, albumId) } },
            modifier = Modifier.padding(horizontal = 12.dp),
        ) { Text("Play album") }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxSize().weight(1f)) {
            itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        scope.launch { container.playbackController.playAlbum(sourceId, albumId, index) }
                    }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${index + 1}.", modifier = Modifier.width(36.dp))
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.bodyLarge)
                        Text(song.artist.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    }
                    song.duration?.let { Text("${it / 60}:${(it % 60).toString().padStart(2, '0')}") }
                }
            }
        }
        playback.current?.let {
            MiniPlayer(title = it.title, subtitle = it.artist, onClick = onOpenNowPlaying)
        }
    }
}
