package com.subtracks.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import com.subtracks.di.AppContainer
import com.subtracks.platform.LogLevel
import com.subtracks.platform.platformLog
import com.subtracks.ui.library.AlbumDetailScreen
import com.subtracks.ui.library.ArtistDetailScreen
import com.subtracks.ui.library.LibraryScreen
import com.subtracks.ui.library.PlaylistDetailScreen
import com.subtracks.ui.playback.NowPlayingScreen
import com.subtracks.ui.playback.QueueScreen
import com.subtracks.ui.settings.AddServerScreen
import com.subtracks.ui.settings.SettingsScreen
import com.subtracks.ui.theme.SubtracksTheme

private enum class Route { Library, Settings, AddServer, AlbumDetail, ArtistDetail, PlaylistDetail, NowPlaying, Queue }

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun App(container: AppContainer) {
    SubtracksTheme {
        var initialized by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            runCatching { container.sourceRepository.initialize() }
                .onFailure { platformLog(LogLevel.Error, "app", "settings load failed: ${it.message}") }
            initialized = true
        }
        if (!initialized) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@SubtracksTheme
        }
        val activeConfig = container.sourceRepository.activeConfig()
        var route by remember { mutableStateOf(if (activeConfig == null) Route.AddServer else Route.Library) }
        var selectedAlbumId by remember { mutableStateOf<String?>(null) }
        var selectedArtistId by remember { mutableStateOf<String?>(null) }
        var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
        var detailBackRoute by remember { mutableStateOf(Route.Library) }
        var nowPlayingBackRoute by remember { mutableStateOf(Route.Library) }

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
                Route.ArtistDetail -> Route.Library
                Route.PlaylistDetail -> Route.Library
                Route.Settings -> Route.Library
                Route.AddServer -> if (activeConfig != null) Route.Library else Route.AddServer
                Route.NowPlaying -> nowPlayingBackRoute
                Route.Queue -> Route.NowPlaying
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
                AddServerScreen(
                    repository = container.sourceRepository,
                    onAdded = { route = Route.Library },
                    onCancel = { if (activeConfig != null) route = Route.Library },
                )
            }
            Route.Settings -> {
                SettingsScreen(
                    container = container,
                    onAddServer = { route = Route.AddServer },
                    onBack = { route = Route.Library },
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
                        route = Route.ArtistDetail
                    },
                    onOpenPlaylist = { playlistId ->
                        selectedPlaylistId = playlistId
                        route = Route.PlaylistDetail
                    },
                    onOpenSettings = { route = Route.Settings },
                    onOpenNowPlaying = openNowPlaying,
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
                    onBack = { route = Route.Library },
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
                    onBack = { route = Route.Library },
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
