package com.subtracks.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.subtracks.di.AppContainer
import com.subtracks.platform.LogLevel
import com.subtracks.platform.platformLog
import com.subtracks.ui.library.AlbumDetailScreen
import com.subtracks.ui.library.ArtistDetailScreen
import com.subtracks.ui.library.LibraryScreen
import com.subtracks.ui.playback.NowPlayingScreen
import com.subtracks.ui.settings.AddServerScreen
import com.subtracks.ui.settings.SettingsScreen
import com.subtracks.ui.theme.SubtracksTheme

private enum class Route { Library, Settings, AddServer, AlbumDetail, ArtistDetail, NowPlaying }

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
            EmptyState("Loading...")
            return@SubtracksTheme
        }
        val activeConfig = container.sourceRepository.activeConfig()
        var route by remember { mutableStateOf(if (activeConfig == null) Route.AddServer else Route.Library) }
        var previousRoute by remember { mutableStateOf(Route.Library) }
        var selectedAlbumId by remember { mutableStateOf<String?>(null) }
        var selectedArtistId by remember { mutableStateOf<String?>(null) }
        var albumBackRoute by remember { mutableStateOf(Route.Library) }
        val openNowPlaying = {
            platformLog(LogLevel.Info, "nav", "openNowPlaying from=$route previous=$previousRoute")
            previousRoute = route
            route = Route.NowPlaying
        }
        val navigateBack: () -> Unit = {
            platformLog(LogLevel.Info, "nav", "navigateBack from=$route previous=$previousRoute albumBack=$albumBackRoute")
            route = when (route) {
                Route.AlbumDetail -> albumBackRoute
                Route.ArtistDetail -> Route.Library
                Route.Settings -> Route.Library
                Route.AddServer -> if (activeConfig != null) Route.Library else Route.AddServer
                Route.NowPlaying -> if (previousRoute == Route.NowPlaying) Route.Library else previousRoute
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
                    sourceId = activeConfig.id,
                    onOpenAlbum = { albumId ->
                        selectedAlbumId = albumId
                        albumBackRoute = Route.Library
                        route = Route.AlbumDetail
                    },
                    onOpenArtist = { artistId ->
                        selectedArtistId = artistId
                        route = Route.ArtistDetail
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
                    sourceId = activeConfig?.id ?: 0L,
                    albumId = albumId,
                    onBack = { route = albumBackRoute },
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
                    sourceId = activeConfig?.id ?: 0L,
                    artistId = artistId,
                    onOpenAlbum = { albumId ->
                        selectedAlbumId = albumId
                        albumBackRoute = Route.ArtistDetail
                        route = Route.AlbumDetail
                    },
                    onBack = { route = Route.Library },
                    onOpenNowPlaying = openNowPlaying,
                )
            }
            Route.NowPlaying -> {
                NowPlayingScreen(
                    controller = container.playbackController,
                    coverArtLoader = container.coverArtLoader,
                    sourceId = activeConfig?.id ?: 0L,
                    onBack = {
                        route = if (previousRoute == Route.NowPlaying) Route.Library else previousRoute
                    },
                )
            }
        }
    }
}

@Composable
fun MiniPlayer(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
) {
    androidx.compose.material3.Surface(
        modifier = Modifier.fillMaxWidth(),
        tonalElevation = 3.dp,
        onClick = onClick,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun EmptyState(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(message, style = MaterialTheme.typography.bodyLarge)
            if (actionLabel != null && onAction != null) {
                androidx.compose.foundation.layout.Spacer(Modifier.padding(8.dp))
                Button(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}
