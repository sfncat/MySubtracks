package com.subtracks.ui.library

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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.subtracks.data.model.DownloadList
import com.subtracks.data.model.DownloadStatus
import com.subtracks.data.model.Song
import com.subtracks.di.AppContainer
import com.subtracks.resources.Res
import com.subtracks.resources.actions_download
import com.subtracks.resources.controls_play
import com.subtracks.resources.delete_download
import com.subtracks.resources.controls_shuffle
import com.subtracks.resources.disc_header
import com.subtracks.resources.navigation_back
import com.subtracks.resources.resources_song_count
import com.subtracks.ui.components.AppIcons
import com.subtracks.ui.components.CoverArt
import com.subtracks.ui.components.LoadingState
import com.subtracks.ui.components.SongActionsDialog
import com.subtracks.ui.components.SongRow
import com.subtracks.ui.playback.MiniPlayer
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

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
    var loading by remember { mutableStateOf(true) }
    val playback by container.playbackController.state.collectAsState()
    val allDownloads by container.downloadRepository.entries.collectAsState()
    var actionSong by remember { mutableStateOf<Song?>(null) }
    val albumDownloads = allDownloads.filter { it.sourceId == sourceId && songs.any { song -> song.id == it.songId } }
    val allDownloaded = songs.isNotEmpty() && songs.all { song ->
        albumDownloads.any { it.songId == song.id && it.status == DownloadStatus.Completed }
    }

    LaunchedEffect(sourceId, albumId) {
        loading = true
        album = container.libraryRepository.album(sourceId, albumId)
        songs = container.libraryRepository.albumSongs(sourceId, albumId)
        loading = false
    }

    val songIndexById = remember(songs) { songs.mapIndexed { index, song -> song.id to index }.toMap() }
    val grouped = remember(songs) { songs.groupBy { it.disc ?: 1L }.entries.sortedBy { it.key } }
    val multiDisc = grouped.size > 1

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = AppIcons.ArrowBack,
                    contentDescription = stringResource(Res.string.navigation_back),
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = album?.name.orEmpty(),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        val loadedAlbum = album
        if (loadedAlbum != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverArt(
                    container = container,
                    sourceId = sourceId,
                    coverArt = loadedAlbum.coverArt,
                    name = loadedAlbum.name,
                    modifier = Modifier.size(132.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = loadedAlbum.name,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    loadedAlbum.albumArtist?.takeIf { it.isNotBlank() }?.let { artist ->
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = artist,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val meta = listOfNotNull(
                        loadedAlbum.year?.takeIf { it > 0 }?.toString(),
                        pluralStringResource(Res.plurals.resources_song_count, songs.size, songs.size.toLong()),
                    ).joinToString(" \u00B7 ")
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row {
                        FilledTonalButton(onClick = {
                            scope.launch { container.playbackController.playAlbum(sourceId, albumId, 0, shuffle = false) }
                        }) {
                            Icon(AppIcons.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.controls_play))
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = {
                            scope.launch { container.playbackController.playAlbum(sourceId, albumId, 0, shuffle = true) }
                        }) {
                            Icon(AppIcons.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.controls_shuffle))
                        }
                    }
                    if (songs.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            scope.launch {
                                if (allDownloaded) {
                                    container.downloadRepository.deleteSongs(sourceId, songs.map { it.id })
                                } else {
                                    container.downloadRepository.downloadSongs(
                                        sourceId = sourceId,
                                        songs = songs,
                                        list = DownloadList.Album,
                                        refId = albumId,
                                        refName = loadedAlbum.name,
                                        refCoverArt = loadedAlbum.coverArt,
                                    )
                                }
                            }
                        }) {
                            Icon(
                                imageVector = if (allDownloaded) AppIcons.Delete else AppIcons.ArrowDownward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(if (allDownloaded) Res.string.delete_download else Res.string.actions_download))
                        }
                    }
                }
            }
        }

        if (loading) {
            LoadingState(Modifier.weight(1f))
        } else {
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                grouped.forEach { entry ->
                    val disc = entry.key
                    val discSongs = entry.value
                    if (multiDisc) {
                        item(key = "disc-$disc") {
                            Text(
                                text = stringResource(Res.string.disc_header, disc),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                            )
                        }
                    }
                    itemsIndexed(discSongs, key = { _, song -> song.id }) { _, song ->
                        SongRow(
                            song = song,
                            container = container,
                            sourceId = sourceId,
                            coverArtId = album?.coverArt,
                            trackNumber = song.track,
                            isPlaying = playback.current?.id == song.id,
                            download = albumDownloads.firstOrNull { it.songId == song.id },
                            onMoreClick = { actionSong = song },
                            onClick = {
                                val index = songIndexById[song.id] ?: 0
                                scope.launch { container.playbackController.playAlbum(sourceId, albumId, index) }
                            },
                        )
                    }
                }
                item(key = "bottom-space") { Spacer(Modifier.height(8.dp)) }
            }
        }

        if (playback.current != null) {
            MiniPlayer(container = container, sourceId = sourceId, onClick = onOpenNowPlaying)
        }
    }

    actionSong?.let { song ->
        SongActionsDialog(
            song = song,
            sourceId = sourceId,
            container = container,
            onDismiss = { actionSong = null },
        )
    }
}
