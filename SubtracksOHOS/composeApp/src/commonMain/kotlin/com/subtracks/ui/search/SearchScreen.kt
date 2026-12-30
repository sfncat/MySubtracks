package com.subtracks.ui.search

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import com.subtracks.data.model.Album
import com.subtracks.data.model.AlbumSongItem
import com.subtracks.data.model.Artist
import com.subtracks.data.model.Playlist
import com.subtracks.data.model.Song
import com.subtracks.data.sync.SyncManager
import com.subtracks.di.AppContainer
import com.subtracks.resources.Res
import com.subtracks.resources.navigation_back
import com.subtracks.resources.resources_album_name
import com.subtracks.resources.resources_artist_name
import com.subtracks.resources.resources_playlist_name
import com.subtracks.resources.search_min_length
import com.subtracks.resources.search_no_results
import com.subtracks.resources.search_songs
import com.subtracks.ui.components.AlbumRow
import com.subtracks.ui.components.AppIcons
import com.subtracks.ui.components.ArtistRow
import com.subtracks.ui.components.EmptyState
import com.subtracks.ui.components.LoadingState
import com.subtracks.ui.components.PlaylistRow
import com.subtracks.ui.components.SearchField
import com.subtracks.ui.components.SongActionsDialog
import com.subtracks.ui.components.SongRow
import com.subtracks.ui.playback.MiniPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val SEARCH_MIN_LENGTH = 3

private enum class SearchFilter(val label: StringResource) {
    Songs(Res.string.search_songs),
    Albums(Res.string.resources_album_name),
    Artists(Res.string.resources_artist_name),
    Playlists(Res.string.resources_playlist_name),
}

private data class SearchResults(
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val songs: List<AlbumSongItem> = emptyList(),
)

private fun searchReady(query: String): Boolean = query.trim().length >= SEARCH_MIN_LENGTH

@Composable
fun SearchScreen(
    container: AppContainer,
    sourceId: Long,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val syncStatus by container.syncManager.status.collectAsState()
    val playback by container.playbackController.state.collectAsState()
    val allDownloads by container.downloadRepository.entries.collectAsState()
    var actionSong by remember { mutableStateOf<Song?>(null) }
    val focusRequester = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    var filters by remember { mutableStateOf(SearchFilter.entries.toSet()) }
    var results by remember { mutableStateOf(SearchResults()) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(sourceId, query, syncStatus) {
        if (!searchReady(query)) {
            results = SearchResults()
            loading = false
            return@LaunchedEffect
        }
        loading = true
        delay(250)
        val text = query.trim()
        val repo = container.libraryRepository
        val albumCovers = repo.albums(sourceId).associate { it.id to it.coverArt }
        results = SearchResults(
            albums = repo.searchAlbums(sourceId, text),
            artists = repo.searchArtists(sourceId, text),
            playlists = repo.searchPlaylists(sourceId, text),
            songs = repo.searchSongs(sourceId, text).map { song ->
                AlbumSongItem(song, song.albumId?.let { albumId -> albumCovers[albumId] })
            },
        )
        loading = false
    }

    val showSongs = SearchFilter.Songs in filters && results.songs.isNotEmpty()
    val showAlbums = SearchFilter.Albums in filters && results.albums.isNotEmpty()
    val showArtists = SearchFilter.Artists in filters && results.artists.isNotEmpty()
    val showPlaylists = SearchFilter.Playlists in filters && results.playlists.isNotEmpty()

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = AppIcons.ArrowBack,
                    contentDescription = stringResource(Res.string.navigation_back),
                    modifier = Modifier.size(24.dp),
                )
            }
            SearchField(
                value = query,
                onValueChange = { query = it },
                onClose = { query = "" },
                focusRequester = focusRequester,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchFilter.entries.forEach { filter ->
                FilterChip(
                    selected = filter in filters,
                    onClick = {
                        val next = filters.toMutableSet()
                        if (filter in next) {
                            if (next.size > 1) next.remove(filter)
                        } else {
                            next.add(filter)
                        }
                        filters = next
                    },
                    label = { Text(stringResource(filter.label)) },
                )
            }
        }

        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                !searchReady(query) -> EmptyState(text = stringResource(Res.string.search_min_length, SEARCH_MIN_LENGTH))
                loading -> LoadingState()
                !showSongs && !showAlbums && !showArtists && !showPlaylists ->
                    EmptyState(text = stringResource(Res.string.search_no_results, query.trim()))
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp),
                ) {
                    if (showPlaylists) {
                        item(key = "search-header-playlists") { SearchHeader(stringResource(Res.string.resources_playlist_name)) }
                        items(results.playlists, key = { "playlist-${it.id}" }) { playlist ->
                            PlaylistRow(
                                playlist = playlist,
                                container = container,
                                sourceId = sourceId,
                                onClick = { onOpenPlaylist(playlist.id) },
                            )
                        }
                    }
                    if (showArtists) {
                        item(key = "search-header-artists") { SearchHeader(stringResource(Res.string.resources_artist_name)) }
                        items(results.artists, key = { "artist-${it.id}" }) { artist ->
                            ArtistRow(
                                artist = artist,
                                container = container,
                                sourceId = sourceId,
                                onClick = { onOpenArtist(artist.id) },
                            )
                        }
                    }
                    if (showAlbums) {
                        item(key = "search-header-albums") { SearchHeader(stringResource(Res.string.resources_album_name)) }
                        items(results.albums, key = { "album-${it.id}" }) { album ->
                            AlbumRow(
                                album = album,
                                container = container,
                                sourceId = sourceId,
                                onClick = { onOpenAlbum(album.id) },
                            )
                        }
                    }
                    if (showSongs) {
                        item(key = "search-header-songs") { SearchHeader(stringResource(Res.string.search_songs)) }
                        items(results.songs, key = { "song-${it.song.id}" }) { item ->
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
                                        val index = results.songs.indexOfFirst { it.song.id == item.song.id }.coerceAtLeast(0)
                                        container.playbackController.playListForTap(results.songs.map { it.song }, index)
                                    }
                                },
                            )
                        }
                    }
                }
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

@Composable
private fun SearchHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}
