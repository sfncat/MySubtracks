package com.subtracks.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subtracks.data.model.Album
import com.subtracks.data.model.Artist
import com.subtracks.data.model.HomeFeed
import com.subtracks.data.model.Playlist
import com.subtracks.data.model.Song
import com.subtracks.data.sync.SyncManager
import com.subtracks.di.AppContainer
import com.subtracks.resources.Res
import com.subtracks.resources.albums_empty
import com.subtracks.resources.app_name
import com.subtracks.resources.navigation_tabs_home
import com.subtracks.resources.artists_empty
import com.subtracks.resources.list_options
import com.subtracks.resources.navigation_tabs_library
import com.subtracks.resources.playlists_empty
import com.subtracks.resources.resources_album_count
import com.subtracks.resources.resources_album_name
import com.subtracks.resources.resources_artist_name
import com.subtracks.resources.resources_playlist_name
import com.subtracks.resources.resources_sort_by_artist
import com.subtracks.resources.resources_sort_by_title
import com.subtracks.resources.resources_song_count
import com.subtracks.resources.search_empty
import com.subtracks.resources.search_songs
import com.subtracks.resources.sort_ascending
import com.subtracks.resources.sort_descending
import com.subtracks.resources.sync
import com.subtracks.resources.sync_failed_detail
import com.subtracks.ui.components.AppIcons
import com.subtracks.ui.components.CoverArt
import com.subtracks.ui.components.EmptyState
import com.subtracks.ui.components.FilteredEmptyState
import com.subtracks.ui.components.LoadingState
import com.subtracks.ui.components.PlaylistRow
import com.subtracks.ui.components.SearchField
import com.subtracks.ui.components.ShuffleFab
import com.subtracks.ui.components.SongActionsDialog
import com.subtracks.ui.components.SongRow
import com.subtracks.ui.home.HomeScreen
import com.subtracks.ui.home.HomeSection
import com.subtracks.ui.playback.MiniPlayer
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private enum class LibraryTab(
    val label: StringResource,
    val icon: ImageVector,
) {
    Home(Res.string.navigation_tabs_home, AppIcons.Home),
    Albums(Res.string.resources_album_name, AppIcons.Album),
    Artists(Res.string.resources_artist_name, AppIcons.Person),
    Songs(Res.string.search_songs, AppIcons.MusicNote),
    Playlists(Res.string.resources_playlist_name, AppIcons.PlaylistPlay),
}

@Composable
fun LibraryScreen(
    container: AppContainer,
    sourceId: Long,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenHomeSection: (HomeSection) -> Unit,
    onOpenGenre: (String) -> Unit,
    onOpenDecade: (Long) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val syncStatus by container.syncManager.status.collectAsState()
    val playback by container.playbackController.state.collectAsState()
    val prefs by container.sourceRepository.preferences.collectAsState()
    val allDownloads by container.downloadRepository.entries.collectAsState()
    var actionSong by remember { mutableStateOf<Song?>(null) }

    var tab by remember { mutableStateOf(LibraryTab.Home) }
    var homeFeed by remember { mutableStateOf<HomeFeed?>(null) }
    var homeLoading by remember { mutableStateOf(false) }
    var searchActive by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val searchFocus = remember { FocusRequester() }

    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var artists by remember { mutableStateOf<List<Artist>>(emptyList()) }
    var playlists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var songsLoaded by remember { mutableStateOf(false) }
    var songsLoading by remember { mutableStateOf(false) }

    var albumSort by remember { mutableStateOf(AlbumSort.Name) }
    var albumAscending by remember { mutableStateOf(true) }
    var artistSort by remember { mutableStateOf(ArtistSort.Name) }
    var artistAscending by remember { mutableStateOf(true) }
    var songSort by remember { mutableStateOf(SongSort.Title) }
    var songAscending by remember { mutableStateOf(true) }
    var playlistSort by remember { mutableStateOf(PlaylistSort.Name) }
    var playlistAscending by remember { mutableStateOf(true) }
    var sortMenuOpen by remember(tab) { mutableStateOf(false) }

    LaunchedEffect(sourceId, syncStatus) {
        loading = true
        albums = container.libraryRepository.albums(sourceId)
        artists = container.libraryRepository.artists(sourceId)
        playlists = container.libraryRepository.playlists(sourceId)
        songsLoaded = false
        songs = emptyList()
        homeFeed = null
        loading = false
    }

    LaunchedEffect(sourceId, syncStatus, tab, query) {
        if ((tab == LibraryTab.Songs || query.isNotBlank()) && !songsLoaded && !songsLoading) {
            songsLoading = true
            songs = container.libraryRepository.songs(sourceId)
            songsLoaded = true
            songsLoading = false
        }
        if (tab == LibraryTab.Home && homeFeed == null && !homeLoading) {
            homeLoading = true
            homeFeed = container.libraryRepository.homeFeed(sourceId)
            homeLoading = false
        }
    }

    LaunchedEffect(tab) {
        if (tab == LibraryTab.Home) {
            searchActive = false
            query = ""
        }
    }

    val trimmedQuery = query.trim()
    val displayedAlbums = remember(albums, trimmedQuery, albumSort, albumAscending, prefs.sortNameMode) {
        val filtered = if (trimmedQuery.isEmpty()) {
            albums
        } else {
            albums.filter { it.name.contains(trimmedQuery, ignoreCase = true) || it.albumArtist?.contains(trimmedQuery, ignoreCase = true) == true }
        }
        sortAlbums(filtered, albumSort, albumAscending, prefs.sortNameMode)
    }
    val displayedArtists = remember(artists, trimmedQuery, artistSort, artistAscending, prefs.sortNameMode) {
        val filtered = if (trimmedQuery.isEmpty()) artists else artists.filter { it.name.contains(trimmedQuery, ignoreCase = true) }
        sortArtists(filtered, artistSort, artistAscending, prefs.sortNameMode)
    }
    val displayedSongs = remember(songs, trimmedQuery, songSort, songAscending, prefs.sortNameMode) {
        val filtered = if (trimmedQuery.isEmpty()) {
            songs
        } else {
            songs.filter {
                it.title.contains(trimmedQuery, ignoreCase = true) ||
                    it.artist?.contains(trimmedQuery, ignoreCase = true) == true ||
                    it.album?.contains(trimmedQuery, ignoreCase = true) == true
            }
        }
        sortSongs(filtered, songSort, songAscending, prefs.sortNameMode)
    }
    val displayedPlaylists = remember(playlists, trimmedQuery, playlistSort, playlistAscending) {
        val filtered = if (trimmedQuery.isEmpty()) playlists else playlists.filter { it.name.contains(trimmedQuery, ignoreCase = true) }
        sortPlaylists(filtered, playlistSort, playlistAscending)
    }

    val syncRunning = syncStatus is SyncManager.Status.Running
    val syncFailed = syncStatus as? SyncManager.Status.Failed
    val startSync: () -> Unit = { scope.launch { container.syncManager.sync() } }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = {
                if (tab == LibraryTab.Home) {
                    onOpenSearch()
                } else if (searchActive) {
                    searchActive = false
                    query = ""
                } else {
                    searchActive = true
                }
            }) {
                Icon(
                    imageVector = if (searchActive) AppIcons.Close else AppIcons.Search,
                    contentDescription = stringResource(Res.string.navigation_tabs_library),
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(onClick = startSync, enabled = !syncRunning) {
                if (syncRunning) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = AppIcons.Sync,
                        contentDescription = stringResource(Res.string.sync),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = AppIcons.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        if (syncRunning) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp))
        }
        if (syncFailed != null) {
            Text(
                text = stringResource(Res.string.sync_failed_detail, syncFailed.message),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (searchActive) {
            SearchField(
                value = query,
                onValueChange = { query = it },
                onClose = {
                    searchActive = false
                    query = ""
                },
                focusRequester = searchFocus,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            LibraryTab.entries.forEach { entry ->
                val selected = entry == tab
                Column(
                    modifier = Modifier.weight(1f).clickable { tab = entry }.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = entry.icon,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(entry.label),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .fillMaxWidth(0.55f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface),
                    )
                }
            }
        }

        if (tab != LibraryTab.Home) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val (sortLabel, ascending) = when (tab) {
                LibraryTab.Home -> "" to true
                LibraryTab.Albums -> stringResource(albumSort.label) to albumAscending
                LibraryTab.Artists -> stringResource(artistSort.label) to artistAscending
                LibraryTab.Songs -> stringResource(songSort.label) to songAscending
                LibraryTab.Playlists -> stringResource(playlistSort.label) to playlistAscending
            }
            Text(
                text = sortLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = {
                when (tab) {
                    LibraryTab.Home -> Unit
                    LibraryTab.Albums -> albumAscending = !albumAscending
                    LibraryTab.Artists -> artistAscending = !artistAscending
                    LibraryTab.Songs -> songAscending = !songAscending
                    LibraryTab.Playlists -> playlistAscending = !playlistAscending
                }
            }) {
                Icon(
                    imageVector = if (ascending) AppIcons.ArrowUpward else AppIcons.ArrowDownward,
                    contentDescription = stringResource(if (ascending) Res.string.sort_ascending else Res.string.sort_descending),
                    modifier = Modifier.size(20.dp),
                )
            }
            Box {
                IconButton(onClick = { sortMenuOpen = true }) {
                    Icon(
                        imageVector = AppIcons.Tune,
                        contentDescription = stringResource(Res.string.list_options),
                        modifier = Modifier.size(22.dp),
                    )
                }
                DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                    when (tab) {
                        LibraryTab.Home -> Unit
                        LibraryTab.Albums -> AlbumSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(stringResource(option.label)) },
                                onClick = {
                                    albumSort = option
                                    albumAscending = !option.descendingByDefault
                                    sortMenuOpen = false
                                },
                            )
                        }
                        LibraryTab.Artists -> ArtistSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(stringResource(option.label)) },
                                onClick = {
                                    artistSort = option
                                    artistAscending = !option.descendingByDefault
                                    sortMenuOpen = false
                                },
                            )
                        }
                        LibraryTab.Songs -> SongSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(stringResource(option.label)) },
                                onClick = {
                                    songSort = option
                                    songAscending = !option.descendingByDefault
                                    sortMenuOpen = false
                                },
                            )
                        }
                        LibraryTab.Playlists -> PlaylistSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(stringResource(option.label)) },
                                onClick = {
                                    playlistSort = option
                                    playlistAscending = !option.descendingByDefault
                                    sortMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }
        }
        }

        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (tab) {
                LibraryTab.Home -> {
                    HomeScreen(
                        container = container,
                        sourceId = sourceId,
                        feed = homeFeed,
                        loading = homeLoading,
                        onOpenAlbum = onOpenAlbum,
                        onOpenArtist = onOpenArtist,
                        onOpenSection = onOpenHomeSection,
                        onOpenGenre = onOpenGenre,
                        onOpenDecade = onOpenDecade,
                        onPlaySong = { song ->
                            scope.launch { playSongInContext(container, sourceId, song) }
                        },
                        onSongMore = { song -> actionSong = song },
                        onSync = startSync,
                    )
                }
                LibraryTab.Albums -> {
                    when {
                        loading -> LoadingState()
                        albums.isEmpty() -> EmptyState(
                            text = stringResource(Res.string.albums_empty),
                            actionLabel = stringResource(Res.string.sync),
                            onAction = startSync,
                        )
                        displayedAlbums.isEmpty() -> FilteredEmptyState(onClearFilters = { query = "" })
                        else -> {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(140.dp),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                items(displayedAlbums, key = { it.id }) { album ->
                                    Column(
                                        modifier = Modifier.fillMaxWidth().clickable { onOpenAlbum(album.id) },
                                    ) {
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
                                            album.albumArtist?.takeIf { it.isNotBlank() },
                                            album.year?.takeIf { it > 0 }?.toString(),
                                        ).joinToString(" \u00B7 ")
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
                        }
                    }
                }
                LibraryTab.Artists -> {
                    when {
                        loading -> LoadingState()
                        artists.isEmpty() -> EmptyState(
                            text = stringResource(Res.string.artists_empty),
                            actionLabel = stringResource(Res.string.sync),
                            onAction = startSync,
                        )
                        displayedArtists.isEmpty() -> FilteredEmptyState(onClearFilters = { query = "" })
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp),
                        ) {
                            items(displayedArtists, key = { it.id }) { artist ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenArtist(artist.id) }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CoverArt(
                                        container = container,
                                        sourceId = sourceId,
                                        coverArt = artist.coverArt,
                                        name = artist.name,
                                        modifier = Modifier.size(52.dp),
                                        corner = 26.dp,
                                        imageUrl = artist.artistImageUrl,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = artist.name,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                        Text(
                                            text = pluralStringResource(Res.plurals.resources_album_count, artist.albumCount.toInt(), artist.albumCount),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                LibraryTab.Songs -> {
                    when {
                        songsLoading -> LoadingState()
                        songsLoaded && songs.isEmpty() -> EmptyState(
                            text = stringResource(Res.string.search_empty),
                            actionLabel = stringResource(Res.string.sync),
                            onAction = startSync,
                        )
                        displayedSongs.isEmpty() -> FilteredEmptyState(onClearFilters = { query = "" })
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 88.dp),
                        ) {
                            itemsIndexed(displayedSongs, key = { _, song -> song.id }) { index, song ->
                                SongRow(
                                    song = song,
                                    container = container,
                                    sourceId = sourceId,
                                    coverArtId = null,
                                    trackNumber = (index + 1).toLong(),
                                    isPlaying = playback.current?.id == song.id,
                                    download = allDownloads.firstOrNull { it.sourceId == sourceId && it.songId == song.id },
                                    onMoreClick = { actionSong = song },
                                    onClick = {
                                        scope.launch { container.playbackController.playListForTap(displayedSongs, index) }
                                    },
                                )
                            }
                        }
                    }
                }
                LibraryTab.Playlists -> {
                    when {
                        loading -> LoadingState()
                        playlists.isEmpty() -> EmptyState(
                            text = stringResource(Res.string.playlists_empty),
                            actionLabel = stringResource(Res.string.sync),
                            onAction = startSync,
                        )
                        displayedPlaylists.isEmpty() -> FilteredEmptyState(onClearFilters = { query = "" })
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp),
                        ) {
                            items(displayedPlaylists, key = { it.id }) { playlist ->
                                PlaylistRow(
                                    playlist = playlist,
                                    container = container,
                                    sourceId = sourceId,
                                    onClick = { onOpenPlaylist(playlist.id) },
                                )
                            }
                        }
                    }
                }
            }

            val hasContent = when (tab) {
                LibraryTab.Home -> false
                LibraryTab.Albums -> displayedAlbums.isNotEmpty()
                LibraryTab.Artists -> displayedArtists.isNotEmpty()
                LibraryTab.Songs -> displayedSongs.isNotEmpty()
                LibraryTab.Playlists -> displayedPlaylists.isNotEmpty()
            }
            if (hasContent && !loading) {
                ShuffleFab(
                    onClick = {
                        scope.launch {
                            when (tab) {
                                LibraryTab.Home -> Unit
                                LibraryTab.Albums -> playShuffledAlbums(container, sourceId, displayedAlbums)
                                LibraryTab.Artists -> playShuffledArtists(container, sourceId, displayedArtists)
                                LibraryTab.Songs -> container.playbackController.playQueue(displayedSongs, 0, shuffle = true)
                                LibraryTab.Playlists -> playShuffledPlaylists(container, sourceId, displayedPlaylists)
                            }
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                )
            }
        }

        if (playback.current != null) {
            MiniPlayer(
                container = container,
                sourceId = sourceId,
                onClick = onOpenNowPlaying,
            )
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

private suspend fun playSongInContext(
    container: AppContainer,
    sourceId: Long,
    song: Song,
) {
    val albumId = song.albumId
    if (albumId != null) {
        val albumSongs = container.libraryRepository.albumSongs(sourceId, albumId)
        val index = albumSongs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        container.playbackController.playAlbum(sourceId, albumId, index)
    } else {
        container.playbackController.playSingle(song)
    }
}

private suspend fun playShuffledAlbums(
    container: AppContainer,
    sourceId: Long,
    albums: List<Album>,
) {
    val songs = mutableListOf<Song>()
    val seen = mutableSetOf<String>()
    for (album in albums) {
        for (song in container.libraryRepository.albumSongs(sourceId, album.id)) {
            if (seen.add(song.id)) songs += song
        }
    }
    container.playbackController.playQueue(songs, 0, shuffle = true)
}

private suspend fun playShuffledArtists(
    container: AppContainer,
    sourceId: Long,
    artists: List<Artist>,
) {
    val songs = mutableListOf<Song>()
    val seen = mutableSetOf<String>()
    for (artist in artists) {
        for (song in container.libraryRepository.artistSongs(sourceId, artist.id)) {
            if (seen.add(song.id)) songs += song
        }
    }
    container.playbackController.playQueue(songs, 0, shuffle = true)
}

private suspend fun playShuffledPlaylists(
    container: AppContainer,
    sourceId: Long,
    playlists: List<Playlist>,
) {
    val songs = mutableListOf<Song>()
    val seen = mutableSetOf<String>()
    for (playlist in playlists) {
        for (song in container.libraryRepository.playlistSongs(sourceId, playlist.id)) {
            if (seen.add(song.id)) songs += song
        }
    }
    container.playbackController.playQueue(songs, 0, shuffle = true)
}
