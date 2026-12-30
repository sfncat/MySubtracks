package com.subtracks.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.subtracks.data.model.ArtistAlbums
import com.subtracks.data.model.DownloadList
import com.subtracks.di.AppContainer
import com.subtracks.resources.Res
import com.subtracks.resources.actions_download
import com.subtracks.resources.artist_bio_less
import com.subtracks.resources.artist_bio_more
import com.subtracks.resources.artist_section_albums
import com.subtracks.resources.artist_section_appearances
import com.subtracks.resources.controls_play
import com.subtracks.resources.controls_shuffle
import com.subtracks.resources.navigation_back
import com.subtracks.resources.resources_album_count
import com.subtracks.ui.components.AppIcons
import com.subtracks.ui.components.CoverArt
import com.subtracks.ui.components.EmptyState
import com.subtracks.ui.components.LoadingState
import com.subtracks.ui.playback.MiniPlayer
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun ArtistDetailScreen(
    container: AppContainer,
    sourceId: Long,
    artistId: String,
    onOpenAlbum: (String) -> Unit,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var artist by remember { mutableStateOf<Artist?>(null) }
    var artistAlbums by remember { mutableStateOf(ArtistAlbums()) }
    var loading by remember { mutableStateOf(true) }
    var biography by remember { mutableStateOf<String?>(null) }
    var bioExpanded by remember { mutableStateOf(false) }
    val playback by container.playbackController.state.collectAsState()

    LaunchedEffect(sourceId, artistId) {
        loading = true
        artist = container.libraryRepository.artist(sourceId, artistId)
        artistAlbums = container.libraryRepository.artistAlbums(sourceId, artistId)
        loading = false
    }

    LaunchedEffect(sourceId, artistId) {
        biography = container.sourceRepository.artistBiography(sourceId, artistId)
    }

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
                text = artist?.name.orEmpty(),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        val loadedArtist = artist
        if (loadedArtist != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverArt(
                    container = container,
                    sourceId = sourceId,
                    coverArt = loadedArtist.coverArt,
                    name = loadedArtist.name,
                    modifier = Modifier.size(112.dp),
                    corner = 56.dp,
                    imageUrl = loadedArtist.artistImageUrl,
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = loadedArtist.name,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = pluralStringResource(Res.plurals.resources_album_count, artistAlbums.count, artistAlbums.count.toLong()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row {
                        FilledTonalButton(onClick = {
                            scope.launch { container.playbackController.playArtist(sourceId, artistId, shuffle = false) }
                        }) {
                            Icon(AppIcons.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.controls_play))
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = {
                            scope.launch { container.playbackController.playArtist(sourceId, artistId, shuffle = true) }
                        }) {
                            Icon(AppIcons.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.controls_shuffle))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        scope.launch {
                            val songs = container.libraryRepository.artistSongs(sourceId, artistId)
                            if (songs.isNotEmpty()) {
                                container.downloadRepository.downloadSongs(
                                    sourceId = sourceId,
                                    songs = songs,
                                    list = DownloadList.Artist,
                                    refId = artistId,
                                    refName = loadedArtist.name,
                                    refCoverArt = loadedArtist.coverArt,
                                )
                            }
                        }
                    }) {
                        Icon(AppIcons.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.actions_download))
                    }
                }
            }
        }

        val bio = biography
        if (!bio.isNullOrBlank()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(
                    text = bio,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (bioExpanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                )
                if (bio.length > 240) {
                    TextButton(onClick = { bioExpanded = !bioExpanded }) {
                        Text(stringResource(if (bioExpanded) Res.string.artist_bio_less else Res.string.artist_bio_more))
                    }
                }
            }
        }

        if (loading) {
            LoadingState(Modifier.weight(1f))
        } else if (artistAlbums.count == 0) {
            EmptyState(
                text = stringResource(Res.string.artist_section_albums),
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(140.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (artistAlbums.albumCredits.isNotEmpty()) {
                    item(key = "header-albums", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = stringResource(Res.string.artist_section_albums),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(artistAlbums.albumCredits, key = { "credit-${it.id}" }) { album ->
                        ArtistAlbumCard(container, sourceId, album, onOpenAlbum)
                    }
                }
                if (artistAlbums.appearances.isNotEmpty()) {
                    item(key = "header-appearances", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = stringResource(Res.string.artist_section_appearances),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    items(artistAlbums.appearances, key = { "appearance-${it.id}" }) { album ->
                        ArtistAlbumCard(container, sourceId, album, onOpenAlbum)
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
private fun ArtistAlbumCard(
    container: AppContainer,
    sourceId: Long,
    album: Album,
    onOpenAlbum: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().clickable { onOpenAlbum(album.id) }) {
        CoverArt(
            container = container,
            sourceId = sourceId,
            coverArt = album.coverArt,
            name = album.name,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = album.name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
        )
        val subtitle = listOfNotNull(
            album.year?.takeIf { it > 0 }?.toString(),
            album.albumArtist?.takeIf { it.isNotBlank() },
        ).joinToString(" \u00B7 ")
        if (subtitle.isNotEmpty()) {
            Text(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
