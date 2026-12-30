package com.subtracks.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subtracks.data.model.Album
import com.subtracks.data.model.AlbumSongItem
import com.subtracks.data.model.Artist
import com.subtracks.data.model.Song
import com.subtracks.data.sync.SyncManager
import com.subtracks.di.AppContainer
import com.subtracks.resources.Res
import com.subtracks.resources.home_decade
import com.subtracks.resources.home_empty
import com.subtracks.resources.navigation_back
import com.subtracks.ui.components.AlbumRow
import com.subtracks.ui.components.AppIcons
import com.subtracks.ui.components.ArtistRow
import com.subtracks.ui.components.EmptyState
import com.subtracks.ui.components.LoadingState
import com.subtracks.ui.components.ShuffleFab
import com.subtracks.ui.components.SongActionsDialog
import com.subtracks.ui.components.SongRow
import com.subtracks.ui.playback.MiniPlayer
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

data class HomeListRequest(
    val section: HomeSection? = null,
    val genre: String? = null,
    val decade: Long? = null,
)

@Composable
fun HomeListScreen(
    container: AppContainer,
    sourceId: Long,
    request: HomeListRequest,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenGenre: (String) -> Unit,
    onOpenDecade: (Long) -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val syncStatus by container.syncManager.status.collectAsState()
    val playback by container.playbackController.state.collectAsState()
    val allDownloads by container.downloadRepository.entries.collectAsState()
    var actionSong by remember { mutableStateOf<Song?>(null) }
    var loading by remember { mutableStateOf(true) }
    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var artists by remember { mutableStateOf<List<Artist>>(emptyList()) }
    var songs by remember { mutableStateOf<List<AlbumSongItem>>(emptyList()) }
    var genres by remember { mutableStateOf<List<String>>(emptyList()) }
    var decades by remember { mutableStateOf<List<Long>>(emptyList()) }

    LaunchedEffect(sourceId, request, syncStatus) {
        loading = true
        albums = emptyList()
        artists = emptyList()
        songs = emptyList()
        genres = emptyList()
        decades = emptyList()
        val repo = container.libraryRepository
        when {
            request.genre != null -> {
                songs = repo.genreSongs(sourceId, request.genre)
            }
            request.decade != null -> {
                albums = repo.decadeAlbums(sourceId, request.decade)
            }
            request.section == HomeSection.Genres -> {
                genres = repo.homeFeed(sourceId).genres
            }
            request.section == HomeSection.Decades -> {
                decades = repo.homeFeed(sourceId).decades
            }
            request.section != null -> {
                val feed = repo.homeFeed(sourceId, Int.MAX_VALUE, Int.MAX_VALUE)
                when (request.section) {
                    HomeSection.RecentlyPlayedAlbums -> albums = feed.recentlyPlayedAlbums
                    HomeSection.MostPlayedAlbums -> albums = feed.mostPlayedAlbums
                    HomeSection.RecentlyAddedAlbums -> albums = feed.recentlyAddedAlbums
                    HomeSection.Rediscover -> albums = feed.rediscoverAlbums
                    HomeSection.RecentlyPlayedArtists -> artists = feed.recentlyPlayedArtists
                    HomeSection.MostPlayedArtists -> artists = feed.mostPlayedArtists
                    HomeSection.RecentlyStarredSongs -> songs = feed.recentlyStarredSongs
                    HomeSection.Genres, HomeSection.Decades -> Unit
                }
            }
        }
        loading = false
    }

    val title = when {
        request.genre != null -> request.genre
        request.decade != null -> stringResource(Res.string.home_decade, request.decade)
        request.section != null -> stringResource(request.section.title)
        else -> ""
    }
    val shuffleAvailable = songs.isNotEmpty() || albums.isNotEmpty()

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
                text = title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                loading -> LoadingState()
                genres.isNotEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                    items(genres, key = { it }) { genre ->
                        Text(
                            text = genre,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenGenre(genre) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
                decades.isNotEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                    items(decades, key = { it }) { decade ->
                        Text(
                            text = stringResource(Res.string.home_decade, decade),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenDecade(decade) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
                songs.isNotEmpty() -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 88.dp),
                ) {
                    itemsIndexed(songs, key = { _, item -> item.song.id }) { index, item ->
                        SongRow(
                            song = item.song,
                            container = container,
                            sourceId = sourceId,
                            coverArtId = item.coverArt,
                            isPlaying = playback.current?.id == item.song.id,
                            download = allDownloads.firstOrNull { it.sourceId == sourceId && it.songId == item.song.id },
                            onMoreClick = { actionSong = item.song },
                            onClick = {
                                scope.launch {
                                    container.playbackController.playListForTap(songs.map { it.song }, index)
                                }
                            },
                        )
                    }
                }
                albums.isNotEmpty() -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp),
                ) {
                    items(albums, key = { it.id }) { album ->
                        AlbumRow(
                            album = album,
                            container = container,
                            sourceId = sourceId,
                            onClick = { onOpenAlbum(album.id) },
                        )
                    }
                }
                artists.isNotEmpty() -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp),
                ) {
                    items(artists, key = { it.id }) { artist ->
                        ArtistRow(
                            artist = artist,
                            container = container,
                            sourceId = sourceId,
                            onClick = { onOpenArtist(artist.id) },
                        )
                    }
                }
                else -> EmptyState(text = stringResource(Res.string.home_empty))
            }

            if (!loading && shuffleAvailable) {
                ShuffleFab(
                    onClick = {
                        scope.launch {
                            if (songs.isNotEmpty()) {
                                container.playbackController.playQueue(songs.map { it.song }, 0, shuffle = true)
                            } else if (albums.isNotEmpty()) {
                                val allSongs = mutableListOf<AlbumSongItem>()
                                val seen = mutableSetOf<String>()
                                for (album in albums) {
                                    for (song in container.libraryRepository.albumSongs(sourceId, album.id)) {
                                        if (seen.add(song.id)) allSongs += AlbumSongItem(song, album.coverArt)
                                    }
                                }
                                container.playbackController.playQueue(allSongs.map { it.song }, 0, shuffle = true)
                            }
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                )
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
            onOpenAlbum = onOpenAlbum,
            onOpenArtist = onOpenArtist,
        )
    }
}
