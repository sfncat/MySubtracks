package com.subtracks.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import com.subtracks.data.prefs.SyncMode
import com.subtracks.di.AppContainer
import com.subtracks.platform.LogLevel
import com.subtracks.platform.platformLog
import com.subtracks.ui.downloads.DownloadsScreen
import com.subtracks.ui.home.HomeListRequest
import com.subtracks.ui.home.HomeListScreen
import com.subtracks.ui.home.HomeSection
import com.subtracks.ui.library.AlbumDetailScreen
import com.subtracks.ui.library.ArtistDetailScreen
import com.subtracks.ui.library.LibraryScreen
import com.subtracks.ui.library.PlaylistDetailScreen
import com.subtracks.ui.playback.NowPlayingScreen
import com.subtracks.ui.playback.QueueScreen
import com.subtracks.ui.search.SearchScreen
import com.subtracks.ui.settings.AddServerScreen
import com.subtracks.ui.settings.LicensesScreen
import com.subtracks.ui.settings.SettingsScreen
import com.subtracks.ui.theme.SubtracksTheme
import kotlinx.coroutines.delay

private enum class Route { Library, Settings, AddServer, Licenses, Downloads, AlbumDetail, ArtistDetail, PlaylistDetail, NowPlaying, Queue, Search, HomeList }

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun App(container: AppContainer) {
    SubtracksTheme {
        val prefs by container.sourceRepository.preferences.collectAsState()
        var initialized by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            runCatching { container.sourceRepository.initialize() }
                .onFailure { platformLog(LogLevel.Error, "app", "settings load failed: ${it.message}") }
            runCatching { container.downloadRepository.initialize() }
                .onFailure { platformLog(LogLevel.Error, "app", "downloads load failed: ${it.message}") }
            initialized = true
        }
        if (!initialized) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@SubtracksTheme
        }
        val activeConfig = container.sourceRepository.activeConfig()
        LaunchedEffect(initialized, activeConfig?.id, prefs.syncMode, prefs.syncIntervalMinutes, prefs.offlineMode) {
            if (!initialized || activeConfig == null || prefs.offlineMode || prefs.syncMode == SyncMode.Off) {
                return@LaunchedEffect
            }
            while (true) {
                delay(prefs.syncIntervalMinutes.coerceAtLeast(1) * 60_000L)
                if (!prefs.offlineMode) {
                    runCatching { container.syncManager.sync() }
                }
            }
        }
        var route by remember { mutableStateOf(if (activeConfig == null) Route.AddServer else Route.Library) }
        var selectedAlbumId by remember { mutableStateOf<String?>(null) }
        var selectedArtistId by remember { mutableStateOf<String?>(null) }
        var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
        var detailBackRoute by remember { mutableStateOf(Route.Library) }
        var artistBackRoute by remember { mutableStateOf(Route.Library) }
        var playlistBackRoute by remember { mutableStateOf(Route.Library) }
        var nowPlayingBackRoute by remember { mutableStateOf(Route.Library) }
        var homeListRequest by remember { mutableStateOf<HomeListRequest?>(null) }
        var homeListReturnRequest by remember { mutableStateOf<HomeListRequest?>(null) }
        var editingSourceId by remember { mutableStateOf<Long?>(null) }

        val openNowPlaying = {
            platformLog(LogLevel.Info, "nav", "openNowPlaying from=$route")
            if (route != Route.NowPlaying && route != Route.Queue) {
                nowPlayingBackRoute = route
            }
            route = Route.NowPlaying
        }
        val openQueue = {
            route = Route.Queue
        }
        val navigateBack: () -> Unit = {
            platformLog(LogLevel.Info, "nav", "navigateBack from=$route detailBack=$detailBackRoute nowPlayingBack=$nowPlayingBackRoute")
            route = when (route) {
                Route.AlbumDetail -> detailBackRoute
                Route.ArtistDetail -> artistBackRoute
                Route.PlaylistDetail -> playlistBackRoute
                Route.Settings -> Route.Library
                Route.AddServer -> if (activeConfig != null) Route.Settings else Route.AddServer
                Route.Licenses -> Route.Settings
                Route.Downloads -> Route.Settings
                Route.NowPlaying -> nowPlayingBackRoute
                Route.Queue -> Route.NowPlaying
                Route.Search -> Route.Library
                Route.HomeList -> Route.Library
                Route.Library -> Route.Library
            }
        }
        BackHandler(enabled = route != Route.Library) { navigateBack() }
        SideEffect {
            BackNavigation.handler = {
                if (route == Route.Library || (route == Route.AddServer && activeConfig == null)) {
                    false
                } else {
                    navigateBack()
                    true
                }
            }
        }

        val sourceId = activeConfig?.id ?: 0L
        when (route) {
            Route.AddServer -> {
                val hasExistingSource = activeConfig != null
                AddServerScreen(
                    container = container,
                    sourceId = editingSourceId,
                    onSaved = {
                        editingSourceId = null
                        route = if (hasExistingSource) Route.Settings else Route.Library
                    },
                    onBack = if (hasExistingSource) {
                        {
                            editingSourceId = null
                            route = Route.Settings
                        }
                    } else {
                        null
                    },
                )
            }
            Route.Settings -> {
                SettingsScreen(
                    container = container,
                    onAddServer = {
                        editingSourceId = null
                        route = Route.AddServer
                    },
                    onEditServer = { sourceId ->
                        editingSourceId = sourceId
                        route = Route.AddServer
                    },
                    onOpenLicenses = { route = Route.Licenses },
                    onOpenDownloads = { route = Route.Downloads },
                    onBack = { route = Route.Library },
                )
            }
            Route.Licenses -> {
                LicensesScreen(onBack = { route = Route.Settings })
            }
            Route.Downloads -> {
                DownloadsScreen(
                    container = container,
                    sourceId = sourceId,
                    onBack = { route = Route.Settings },
                    onOpenNowPlaying = openNowPlaying,
                )
            }
            Route.Library -> {
                if (activeConfig == null) {
                    route = Route.AddServer
                    return@SubtracksTheme
                }
                LibraryScreen(
                    container = container,
                    sourceId = sourceId,
                    onOpenAlbum = { albumId ->
                        selectedAlbumId = albumId
                        detailBackRoute = Route.Library
                        route = Route.AlbumDetail
                    },
                    onOpenArtist = { artistId ->
                        selectedArtistId = artistId
                        artistBackRoute = Route.Library
                        route = Route.ArtistDetail
                    },
                    onOpenPlaylist = { playlistId ->
                        selectedPlaylistId = playlistId
                        playlistBackRoute = Route.Library
                        route = Route.PlaylistDetail
                    },
                    onOpenSettings = { route = Route.Settings },
                    onOpenNowPlaying = openNowPlaying,
                    onOpenSearch = { route = Route.Search },
                    onOpenHomeSection = { section ->
                        homeListReturnRequest = null
                        homeListRequest = HomeListRequest(section = section)
                        route = Route.HomeList
                    },
                    onOpenGenre = { genre ->
                        homeListReturnRequest = null
                        homeListRequest = HomeListRequest(genre = genre)
                        route = Route.HomeList
                    },
                    onOpenDecade = { decade ->
                        homeListReturnRequest = null
                        homeListRequest = HomeListRequest(decade = decade)
                        route = Route.HomeList
                    },
                )
            }
            Route.AlbumDetail -> {
                val albumId = selectedAlbumId
                if (albumId == null) {
                    route = Route.Library
                    return@SubtracksTheme
                }
                AlbumDetailScreen(
                    container = container,
                    sourceId = sourceId,
                    albumId = albumId,
                    onBack = { route = detailBackRoute },
                    onOpenNowPlaying = openNowPlaying,
                )
            }
            Route.ArtistDetail -> {
                val artistId = selectedArtistId
                if (artistId == null) {
                    route = Route.Library
                    return@SubtracksTheme
                }
                ArtistDetailScreen(
                    container = container,
                    sourceId = sourceId,
                    artistId = artistId,
                    onOpenAlbum = { albumId ->
                        selectedAlbumId = albumId
                        detailBackRoute = Route.ArtistDetail
                        route = Route.AlbumDetail
                    },
                    onBack = { route = artistBackRoute },
                    onOpenNowPlaying = openNowPlaying,
                )
            }
            Route.PlaylistDetail -> {
                val playlistId = selectedPlaylistId
                if (playlistId == null) {
                    route = Route.Library
                    return@SubtracksTheme
                }
                PlaylistDetailScreen(
                    container = container,
                    sourceId = sourceId,
                    playlistId = playlistId,
                    onBack = { route = playlistBackRoute },
                    onOpenNowPlaying = openNowPlaying,
                )
            }
            Route.Search -> {
                SearchScreen(
                    container = container,
                    sourceId = sourceId,
                    onBack = { route = Route.Library },
                    onOpenAlbum = { albumId ->
                        selectedAlbumId = albumId
                        detailBackRoute = Route.Search
                        route = Route.AlbumDetail
                    },
                    onOpenArtist = { artistId ->
                        selectedArtistId = artistId
                        artistBackRoute = Route.Search
                        route = Route.ArtistDetail
                    },
                    onOpenPlaylist = { playlistId ->
                        selectedPlaylistId = playlistId
                        playlistBackRoute = Route.Search
                        route = Route.PlaylistDetail
                    },
                    onOpenNowPlaying = openNowPlaying,
                )
            }
            Route.HomeList -> {
                val request = homeListRequest
                if (request == null) {
                    route = Route.Library
                    return@SubtracksTheme
                }
                HomeListScreen(
                    container = container,
                    sourceId = sourceId,
                    request = request,
                    onBack = {
                        val returnRequest = homeListReturnRequest
                        if (returnRequest != null) {
                            homeListReturnRequest = null
                            homeListRequest = returnRequest
                        } else {
                            homeListReturnRequest = null
                            homeListRequest = null
                            route = Route.Library
                        }
                    },
                    onOpenAlbum = { albumId ->
                        selectedAlbumId = albumId
                        detailBackRoute = Route.HomeList
                        route = Route.AlbumDetail
                    },
                    onOpenArtist = { artistId ->
                        selectedArtistId = artistId
                        artistBackRoute = Route.HomeList
                        route = Route.ArtistDetail
                    },
                    onOpenGenre = { genre ->
                        if (request.section == HomeSection.Genres && request.genre == null) {
                            homeListReturnRequest = request
                        }
                        homeListRequest = HomeListRequest(genre = genre)
                    },
                    onOpenDecade = { decade ->
                        if (request.section == HomeSection.Decades && request.decade == null) {
                            homeListReturnRequest = request
                        }
                        homeListRequest = HomeListRequest(decade = decade)
                    },
                    onOpenNowPlaying = openNowPlaying,
                )
            }
            Route.NowPlaying -> {
                NowPlayingScreen(
                    container = container,
                    sourceId = sourceId,
                    onBack = { route = nowPlayingBackRoute },
                    onOpenQueue = openQueue,
                )
            }
            Route.Queue -> {
                QueueScreen(
                    container = container,
                    onBack = { route = Route.NowPlaying },
                )
            }
        }
    }
}
