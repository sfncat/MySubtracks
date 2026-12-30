package com.subtracks.ui.downloads

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.subtracks.data.model.DownloadStatus
import com.subtracks.data.model.DownloadedSong
import com.subtracks.data.model.toSong
import com.subtracks.di.AppContainer
import com.subtracks.resources.Res
import com.subtracks.resources.collapse
import com.subtracks.resources.delete_all
import com.subtracks.resources.delete_download
import com.subtracks.resources.download_delete_all_of
import com.subtracks.resources.download_delete_of
import com.subtracks.resources.downloads_albums_size
import com.subtracks.resources.downloads_empty
import com.subtracks.resources.downloads_section_active
import com.subtracks.resources.downloads_section_downloaded
import com.subtracks.resources.downloads_section_failed
import com.subtracks.resources.downloads_songs_size
import com.subtracks.resources.downloads_title
import com.subtracks.resources.expand
import com.subtracks.resources.navigation_back
import com.subtracks.resources.retry_all
import com.subtracks.resources.retry_download
import com.subtracks.resources.unknown_album
import com.subtracks.resources.unknown_artist
import com.subtracks.ui.components.AppIcons
import com.subtracks.ui.components.CoverArt
import com.subtracks.ui.components.EmptyState
import com.subtracks.ui.playback.MiniPlayer
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private data class DownloadAlbumGroup(
    val id: String,
    val name: String,
    val coverArt: String?,
    val bytes: Long,
    val songs: List<DownloadedSong>,
)

private data class DownloadArtistGroup(
    val id: String,
    val name: String,
    val coverArt: String?,
    val bytes: Long,
    val albums: List<DownloadAlbumGroup>,
)

@Composable
fun DownloadsScreen(
    container: AppContainer,
    sourceId: Long,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val allEntries by container.downloadRepository.entries.collectAsState()
    val playback by container.playbackController.state.collectAsState()
    val entries = remember(allEntries, sourceId) { allEntries.filter { it.sourceId == sourceId } }
    val unknownArtist = stringResource(Res.string.unknown_artist)
    val unknownAlbum = stringResource(Res.string.unknown_album)
    val completed = remember(entries) { entries.filter { it.status == DownloadStatus.Completed } }
    val failed = remember(entries) { entries.filter { it.status == DownloadStatus.Failed } }
    val active = remember(entries) { entries.filter { it.status == DownloadStatus.Queued || it.status == DownloadStatus.Running } }
    val artists = remember(completed, unknownArtist, unknownAlbum) { buildArtists(completed, unknownArtist, unknownAlbum) }
    var expandedArtists by remember { mutableStateOf<Set<String>>(emptySet()) }
    var expandedAlbums by remember { mutableStateOf<Set<String>>(emptySet()) }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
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
                text = stringResource(Res.string.downloads_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (completed.isNotEmpty()) {
                TextButton(onClick = {
                    scope.launch { container.downloadRepository.deleteCompleted(sourceId) }
                }) {
                    Text(stringResource(Res.string.delete_all))
                }
            }
        }

        if (entries.isEmpty()) {
            EmptyState(text = stringResource(Res.string.downloads_empty), modifier = Modifier.weight(1f))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                if (active.isNotEmpty()) {
                    item(key = "active-header") { DownloadSectionHeader(stringResource(Res.string.downloads_section_active)) }
                    items(active, key = { "active-${it.songId}" }) { entry ->
                        ActiveRow(entry)
                    }
                }
                if (failed.isNotEmpty()) {
                    item(key = "failed-header") {
                        DownloadSectionHeader(stringResource(Res.string.downloads_section_failed)) {
                            TextButton(onClick = {
                                scope.launch { container.downloadRepository.retry(sourceId, failed.map { it.songId }) }
                            }) { Text(stringResource(Res.string.retry_all)) }
                        }
                    }
                    items(failed, key = { "failed-${it.songId}" }) { entry ->
                        FailedRow(
                            entry = entry,
                            onRetry = {
                                scope.launch { container.downloadRepository.retry(sourceId, listOf(entry.songId)) }
                            },
                            onDelete = {
                                scope.launch { container.downloadRepository.deleteSongs(sourceId, listOf(entry.songId)) }
                            },
                        )
                    }
                }
                if (completed.isNotEmpty()) {
                    item(key = "downloaded-header") { DownloadSectionHeader(stringResource(Res.string.downloads_section_downloaded)) }
                    items(artists, key = { "artist-${it.id}" }) { artist ->
                        val expanded = artist.id in expandedArtists
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expandedArtists =
                                        if (expanded) expandedArtists - artist.id else expandedArtists + artist.id
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverArt(
                                container = container,
                                sourceId = sourceId,
                                coverArt = artist.coverArt,
                                name = artist.name,
                                modifier = Modifier.size(44.dp),
                                corner = 22.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(artist.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = pluralStringResource(
                                        Res.plurals.downloads_albums_size,
                                        artist.albums.size,
                                        artist.albums.size,
                                        formatBytes(artist.bytes),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = stringResource(if (expanded) Res.string.collapse else Res.string.expand),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (expanded) {
                            artist.albums.forEach { album ->
                                val albumExpanded = album.id in expandedAlbums
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            expandedAlbums =
                                                if (albumExpanded) expandedAlbums - album.id else expandedAlbums + album.id
                                        }
                                        .padding(start = 28.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CoverArt(
                                        container = container,
                                        sourceId = sourceId,
                                        coverArt = album.coverArt,
                                        name = album.name,
                                        modifier = Modifier.size(48.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(album.name, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = pluralStringResource(
                                                Res.plurals.downloads_songs_size,
                                                album.songs.size,
                                                album.songs.size,
                                                formatBytes(album.bytes),
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = {
                                        scope.launch {
                                            container.downloadRepository.deleteSongs(sourceId, album.songs.map { it.songId })
                                        }
                                    }) {
                                        Icon(
                                            imageVector = AppIcons.Delete,
                                            contentDescription = stringResource(Res.string.download_delete_all_of, album.name),
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                if (albumExpanded) {
                                    album.songs.forEachIndexed { index, entry ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    scope.launch {
                                                        container.playbackController.playQueue(album.songs.map { it.toSong() }, index)
                                                    }
                                                }
                                                .padding(start = 40.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    entry.title,
                                                    color = if (playback.current?.id == entry.songId) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                )
                                                Text(
                                                    text = formatBytes(entry.size),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(onClick = {
                                                scope.launch {
                                                    container.downloadRepository.deleteSongs(sourceId, listOf(entry.songId))
                                                }
                                            }) {
                                                Icon(
                                                    imageVector = AppIcons.Close,
                                                    contentDescription = stringResource(Res.string.download_delete_of, entry.title),
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (playback.current != null) {
            MiniPlayer(container = container, sourceId = sourceId, onClick = onOpenNowPlaying)
        }
    }
}

@Composable
private fun DownloadSectionHeader(
    title: String,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        action?.invoke()
    }
}

@Composable
private fun ActiveRow(entry: DownloadedSong) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        val progress = entry.progress
        if (progress != null) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        }
    }
}

@Composable
private fun FailedRow(
    entry: DownloadedSong,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = entry.error.orEmpty(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        IconButton(onClick = onRetry) {
            Icon(
                imageVector = AppIcons.Sync,
                contentDescription = stringResource(Res.string.retry_download),
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = AppIcons.Close,
                contentDescription = stringResource(Res.string.delete_download),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun buildArtists(
    completed: List<DownloadedSong>,
    unknownArtist: String,
    unknownAlbum: String,
): List<DownloadArtistGroup> =
    completed
        .groupBy { it.artistId.orEmpty() to it.artistName.orEmpty() }
        .map { (artistKey, artistSongs) ->
            DownloadArtistGroup(
                id = artistKey.first,
                name = artistKey.second.ifBlank { unknownArtist },
                coverArt = artistSongs.firstNotNullOfOrNull { it.artistCoverArt ?: it.albumCoverArt },
                bytes = artistSongs.sumOf { it.size },
                albums =
                    artistSongs
                        .groupBy { it.albumId.orEmpty() to it.albumName.orEmpty() }
                        .map { (albumKey, albumSongs) ->
                            DownloadAlbumGroup(
                                id = albumKey.first,
                                name = albumKey.second.ifBlank { unknownAlbum },
                                coverArt = albumSongs.firstNotNullOfOrNull { it.albumCoverArt },
                                bytes = albumSongs.sumOf { it.size },
                                songs = albumSongs.sortedWith(
                                    compareBy<DownloadedSong> { it.track ?: Long.MAX_VALUE }
                                        .thenBy { it.songSort.ifBlank { it.title }.lowercase() },
                                ),
                            )
                        }.sortedBy { it.name.lowercase() },
            )
        }.sortedBy { it.name.lowercase() }

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${oneDecimal(kb)} KB"
    val mb = kb / 1024.0
    if (mb < 1024.0) return "${oneDecimal(mb)} MB"
    return "${oneDecimal(mb / 1024.0)} GB"
}

private fun oneDecimal(value: Double): String {
    val tenths = (value * 10.0).roundToInt()
    return "${tenths / 10}.${tenths % 10}"
}
