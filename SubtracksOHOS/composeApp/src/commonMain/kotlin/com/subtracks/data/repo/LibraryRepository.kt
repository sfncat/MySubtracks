package com.subtracks.data.repo

import com.subtracks.data.model.Album
import com.subtracks.data.model.Artist
import com.subtracks.data.model.ArtistAlbums
import com.subtracks.data.model.Playlist
import com.subtracks.data.model.Song
import com.subtracks.platform.LibraryStore

/** Local mirror reader. MVP filters in memory; swap in SQLite FTS5 trigram queries for large libraries. */
class LibraryRepository(
    private val store: LibraryStore,
) {
    suspend fun artists(sourceId: Long): List<Artist> = store.artists(sourceId).sortedBy { it.sortName.ifBlank { it.name }.lowercase() }

    suspend fun albums(sourceId: Long): List<Album> = store.albums(sourceId).sortedBy { it.sortName.ifBlank { it.name }.lowercase() }

    suspend fun songs(sourceId: Long): List<Song> = store.songs(sourceId).sortedBy { it.sortName.ifBlank { it.title }.lowercase() }

    suspend fun playlists(sourceId: Long): List<Playlist> = store.playlists(sourceId).sortedBy { it.name.lowercase() }

    suspend fun album(
        sourceId: Long,
        albumId: String,
    ): Album? = store.albums(sourceId).firstOrNull { it.id == albumId }

    suspend fun artist(
        sourceId: Long,
        artistId: String,
    ): Artist? = store.artists(sourceId).firstOrNull { it.id == artistId }

    suspend fun playlist(
        sourceId: Long,
        playlistId: String,
    ): Playlist? = store.playlists(sourceId).firstOrNull { it.id == playlistId }

    suspend fun albumSongs(
        sourceId: Long,
        albumId: String,
    ): List<Song> = store.albumSongs(sourceId, albumId)

    suspend fun playlistSongs(
        sourceId: Long,
        playlistId: String,
    ): List<Song> = store.playlistSongs(sourceId, playlistId)

    suspend fun artistAlbums(
        sourceId: Long,
        artistId: String,
    ): ArtistAlbums {
        val artist = artist(sourceId, artistId)
        val artistName = artist?.name
        val credited = mutableListOf<Album>()
        val appearances = mutableListOf<Album>()
        for (album in albums(sourceId)) {
            val directMatch =
                album.artistId == artistId ||
                    album.artists.firstOrNull()?.id == artistId ||
                    (artistName != null && album.albumArtist == artistName)
            when {
                directMatch -> credited += album
                album.artists.any { it.id == artistId } -> appearances += album
            }
        }
        return ArtistAlbums(albumCredits = credited, appearances = appearances)
    }

    suspend fun artistSongs(
        sourceId: Long,
        artistId: String,
    ): List<Song> {
        val albums = artistAlbums(sourceId, artistId)
        val result = mutableListOf<Song>()
        val seen = mutableSetOf<String>()
        for (album in albums.albumCredits + albums.appearances) {
            for (song in store.albumSongs(sourceId, album.id)) {
                if (seen.add(song.id)) result += song
            }
        }
        return result
    }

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
        return songs(sourceId).filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist?.contains(q, ignoreCase = true) == true ||
                it.album?.contains(q, ignoreCase = true) == true
        }
    }

    suspend fun searchPlaylists(
        sourceId: Long,
        query: String,
    ): List<Playlist> {
        val q = query.trim()
        if (q.isEmpty()) return playlists(sourceId)
        return playlists(sourceId).filter { it.name.contains(q, ignoreCase = true) }
    }
}
