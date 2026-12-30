package com.subtracks.data.sync

import com.subtracks.data.repo.SourceRepository
import com.subtracks.platform.LibraryStore
import com.subtracks.platform.LogLevel
import com.subtracks.platform.platformLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.toList
import kotlin.concurrent.atomics.AtomicBoolean

/**
 * Mirrors MySubtracks' SyncManager coalescing semantics: a request arriving while a sync is
 * running collapses into a single follow-up run. Entity order (artists, albums, songs, playlists,
 * playlist songs) and the 500-row streaming batches from SubsonicSource are preserved.
 *
 * TODO(ohos): replace the whole-list replace calls with the batched upsert + prune diff from
 * MySubtracks SyncService once @ohos.data.sqlite transactions are wired in OhosLibraryStore.
 */
class SyncManager(
    private val sourceRepository: SourceRepository,
    private val store: LibraryStore,
) {
    sealed interface Status {
        data object Idle : Status
        data object Running : Status
        data object Success : Status
        data class Failed(
            val message: String,
        ) : Status
    }

    private val _status = MutableStateFlow<Status>(Status.Idle)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val running = AtomicBoolean(false)
    private val followUp = AtomicBoolean(false)

    suspend fun sync() {
        if (!running.compareAndSet(expectedValue = false, newValue = true)) {
            followUp.store(true)
            return
        }
        try {
            do {
                followUp.store(false)
                _status.value = Status.Running
                val result =
                    runCatching { performSync() }
                        .onFailure { platformLog(LogLevel.Error, "sync", "sync failed: ${it.message}") }
                _status.value =
                    result.fold(
                        onSuccess = { Status.Success },
                        onFailure = { Status.Failed(it.message ?: "Sync failed") },
                    )
            } while (followUp.load())
        } finally {
            running.store(false)
        }
    }

    private suspend fun performSync() {
        check(!sourceRepository.preferences.value.offlineMode) { "Offline mode is on" }
        val config = sourceRepository.activeConfig() ?: return
        val (source, _) = sourceRepository.buildSource(config)
        val sourceId = config.id
        source.ping()

        val artists = source.artists().toList().flatten()
        store.replaceArtists(sourceId, artists)

        val albums = source.albums().toList().flatten()
        store.replaceAlbums(sourceId, albums)

        val songs = source.songs().toList().flatten()
        store.replaceSongs(sourceId, songs)

        val playlists = source.playlists().toList().flatten()
        store.replacePlaylists(sourceId, playlists)

        val playlistSongs = source.playlistSongs(playlists.map { it.id }).toList().flatten()
        store.replacePlaylistSongs(sourceId, playlistSongs)
    }
}
