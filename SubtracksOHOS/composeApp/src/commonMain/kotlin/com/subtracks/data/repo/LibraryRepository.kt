package com.subtracks.data.repo

import com.subtracks.data.model.Album
import com.subtracks.data.model.AlbumSongItem
import com.subtracks.data.model.Artist
import com.subtracks.data.model.ArtistAlbums
import com.subtracks.data.model.HomeFeed
import com.subtracks.data.model.Playlist
import com.subtracks.data.model.Song
import com.subtracks.platform.LibraryStore
import com.subtracks.platform.epochSeconds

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

    suspend fun setSongStar(sourceId: Long, songId: String, starred: Long?) {
        store.setSongStar(sourceId, songId, starred)
    }

    suspend fun setAlbumStar(sourceId: Long, albumId: String, starred: Long?) {
        store.setAlbumStar(sourceId, albumId, starred)
    }

    suspend fun setArtistStar(sourceId: Long, artistId: String, starred: Long?) {
        store.setArtistStar(sourceId, artistId, starred)
    }

    suspend fun homeFeed(
        sourceId: Long,
        rowLimit: Int = HOME_ROW_LIMIT,
        starredLimit: Int = HOME_STARRED_LIMIT,
    ): HomeFeed {
        val albums = store.albums(sourceId)
        val artists = store.artists(sourceId)
        val songs = store.songs(sourceId)
        val covers = albums.associate { it.id to it.coverArt }
        val hasPlayData = albums.any { it.playCount > 0L || it.played != null }

        val recentAlbums =
            if (!hasPlayData) {
                emptyList()
            } else {
                albums.filter { it.played != null }
                    .sortedWith(compareByDescending<Album> { it.played }.thenBy { it.sortName.ifBlank { it.name }.lowercase() })
                    .take(rowLimit)
            }
        val recentArtists =
            if (!hasPlayData) {
                emptyList()
            } else {
                artists.filter { it.played != null }
                    .sortedWith(compareByDescending<Artist> { it.played }.thenBy { it.sortName.ifBlank { it.name }.lowercase() })
                    .take(rowLimit)
            }
        val frequentAlbums =
            albums.filter { it.playCount > 0L }
                .sortedWith(compareByDescending<Album> { it.playCount }.thenBy { it.sortName.ifBlank { it.name }.lowercase() })
                .take(rowLimit)
        val frequentArtists =
            artists.filter { it.playCount > 0L }
                .sortedWith(compareByDescending<Artist> { it.playCount }.thenBy { it.sortName.ifBlank { it.name }.lowercase() })
                .take(rowLimit)

        val genrePlayCounts = mutableMapOf<String, Long>()
        for (song in songs) {
            val songGenres =
                if (song.genres.isNotEmpty()) {
                    song.genres
                } else {
                    listOfNotNull(song.genre?.takeIf { it.isNotBlank() })
                }
            for (genre in songGenres) {
                genrePlayCounts[genre] = (genrePlayCounts[genre] ?: 0L) + song.playCount
            }
        }
        val genres =
            genrePlayCounts.entries
                .sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key.lowercase() })
                .map { it.key }

        val decades =
            albums.mapNotNull { it.year?.takeIf { year -> year > 0 } }
                .map { (it / 10L) * 10L }
                .distinct()
                .sorted()

        val starredSongs =
            songs.filter { it.starred != null }
                .sortedWith(compareByDescending<Song> { it.starred }.thenBy { it.sortName.ifBlank { it.title }.lowercase() })
                .take(starredLimit)
                .map { AlbumSongItem(it, it.albumId?.let { albumId -> covers[albumId] }) }

        val addedAlbums =
            albums.sortedWith(compareByDescending<Album> { it.created }.thenBy { it.sortName.ifBlank { it.name }.lowercase() })
                .take(rowLimit)

        val cutoff = epochSeconds() - REDISCOVER_WINDOW_SECONDS
        val rediscover =
            albums.filter { it.played != null && it.played < cutoff }
                .sortedWith(compareBy<Album> { it.played }.thenBy { it.sortName.ifBlank { it.name }.lowercase() })
                .take(rowLimit)

        return HomeFeed(
            recentlyPlayedAlbums = recentAlbums,
            recentlyPlayedArtists = recentArtists,
            mostPlayedAlbums = frequentAlbums,
            mostPlayedArtists = frequentArtists,
            genres = genres,
            decades = decades,
            recentlyStarredSongs = starredSongs,
            recentlyAddedAlbums = addedAlbums,
            rediscoverAlbums = rediscover,
        )
    }

    suspend fun genreSongs(
        sourceId: Long,
        genre: String,
    ): List<AlbumSongItem> {
        val albums = store.albums(sourceId)
        val covers = albums.associate { it.id to it.coverArt }
        return store.songs(sourceId)
            .filter { song ->
                val songGenres =
                    if (song.genres.isNotEmpty()) {
                        song.genres
                    } else {
                        listOfNotNull(song.genre?.takeIf { it.isNotBlank() })
                    }
                songGenres.any { it.equals(genre, ignoreCase = true) }
            }
            .sortedWith(compareBy<Song> { it.sortName.ifBlank { it.title }.lowercase() }.thenBy { it.id })
            .map { AlbumSongItem(it, it.albumId?.let { albumId -> covers[albumId] }) }
    }

    suspend fun decadeAlbums(
        sourceId: Long,
        decade: Long,
    ): List<Album> =
        albums(sourceId).filter { album ->
            val year = album.year ?: 0L
            year > 0L && (year / 10L) * 10L == decade
        }

    companion object {
        const val HOME_ROW_LIMIT = 10
        const val HOME_STARRED_LIMIT = 5
        const val REDISCOVER_WINDOW_SECONDS = 60L * 24 * 60 * 60
    }
}
