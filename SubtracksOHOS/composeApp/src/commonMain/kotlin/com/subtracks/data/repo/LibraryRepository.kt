package com.subtracks.data.repo

import com.subtracks.data.model.Album
import com.subtracks.data.model.Artist
import com.subtracks.data.model.Playlist
import com.subtracks.data.model.Song
import com.subtracks.platform.LibraryStore

/** Local mirror reader. MVP filters in memory; swap in SQLite FTS5 trigram queries for large libraries. */
class LibraryRepository(
    private val store: LibraryStore,
) {
    suspend fun artists(sourceId: Long): List<Artist> = store.artists(sourceId).sortedBy { it.sortName }

    suspend fun albums(sourceId: Long): List<Album> = store.albums(sourceId).sortedBy { it.sortName }

    suspend fun songs(sourceId: Long): List<Song> = store.songs(sourceId).sortedBy { it.sortName }

    suspend fun playlists(sourceId: Long): List<Playlist> = store.playlists(sourceId).sortedBy { it.name }

    suspend fun albumSongs(
        sourceId: Long,
        albumId: String,
    ): List<Song> =
        store.songs(sourceId)
            .filter { it.albumId == albumId }
            .sortedWith(compareBy<Song>({ it.disc ?: 0L }, { it.track ?: Long.MAX_VALUE }, { it.title }))

    suspend fun playlistSongs(
        sourceId: Long,
        playlistId: String,
    ): List<Song> = store.playlistSongs(sourceId, playlistId)

    suspend fun searchAlbums(
        sourceId: Long,
        query: String,
    ): List<Album> {
        val q = query.trim()
        if (q.isEmpty()) return albums(sourceId)
        return albums(sourceId).filter { it.name.contains(q, ignoreCase = true) || it.albumArtist?.contains(q, ignoreCase = true) == true }
    }

    suspend fun searchArtists(
        sourceId: Long,
        query: String,
    ): List<Artist> {
        val q = query.trim()
        if (q.isEmpty()) return artists(sourceId)
        return artists(sourceId).filter { it.name.contains(q, ignoreCase = true) }
    }

    suspend fun searchSongs(
        sourceId: Long,
        query: String,
    ): List<Song> {
        val q = query.trim()
        if (q.isEmpty()) return songs(sourceId)
        return songs(sourceId).filter { it.title.contains(q, ignoreCase = true) || it.artist?.contains(q, ignoreCase = true) == true }
    }
}
