package com.subtracks.ui.library

import com.subtracks.data.model.Album
import com.subtracks.data.model.Artist
import com.subtracks.data.model.Playlist
import com.subtracks.data.model.Song
import com.subtracks.resources.Res
import com.subtracks.resources.resources_sort_by_added
import com.subtracks.resources.resources_sort_by_artist
import com.subtracks.resources.resources_sort_by_name
import com.subtracks.resources.resources_sort_by_title
import com.subtracks.resources.resources_sort_by_updated
import com.subtracks.resources.resources_sort_by_year
import org.jetbrains.compose.resources.StringResource

enum class AlbumSort(
    val label: StringResource,
    val descendingByDefault: Boolean = false,
) {
    Name(Res.string.resources_sort_by_name),
    Artist(Res.string.resources_sort_by_artist),
    Year(Res.string.resources_sort_by_year, descendingByDefault = true),
    Added(Res.string.resources_sort_by_added, descendingByDefault = true),
    Starred(Res.string.resources_sort_by_name, descendingByDefault = true),
}

enum class ArtistSort(
    val label: StringResource,
    val descendingByDefault: Boolean = false,
) {
    Name(Res.string.resources_sort_by_name),
    AlbumCount(Res.string.resources_sort_by_name, descendingByDefault = true),
    Starred(Res.string.resources_sort_by_name, descendingByDefault = true),
}

enum class SongSort(
    val label: StringResource,
    val descendingByDefault: Boolean = false,
) {
    Title(Res.string.resources_sort_by_title),
    Artist(Res.string.resources_sort_by_artist),
    Added(Res.string.resources_sort_by_added, descendingByDefault = true),
}

enum class PlaylistSort(
    val label: StringResource,
    val descendingByDefault: Boolean = false,
) {
    Name(Res.string.resources_sort_by_name),
    Added(Res.string.resources_sort_by_added, descendingByDefault = true),
    Updated(Res.string.resources_sort_by_updated, descendingByDefault = true),
}

fun sortAlbums(
    albums: List<Album>,
    sort: AlbumSort,
    ascending: Boolean,
): List<Album> {
    val comparator: Comparator<Album> = when (sort) {
        AlbumSort.Name -> compareBy { it.sortName.ifBlank { it.name }.lowercase() }
        AlbumSort.Artist -> compareBy({ it.albumArtistSort.ifBlank { it.albumArtist.orEmpty() }.lowercase() }, { it.sortName.ifBlank { it.name }.lowercase() })
        AlbumSort.Year -> compareBy { it.year ?: 0L }
        AlbumSort.Added -> compareBy { it.created }
        AlbumSort.Starred -> compareBy { it.starred ?: 0L }
    }
    return albums.sortedWith(if (ascending) comparator else comparator.reversed())
}

fun sortArtists(
    artists: List<Artist>,
    sort: ArtistSort,
    ascending: Boolean,
): List<Artist> {
    val comparator: Comparator<Artist> = when (sort) {
        ArtistSort.Name -> compareBy { it.sortName.ifBlank { it.name }.lowercase() }
        ArtistSort.AlbumCount -> compareBy { it.albumCount }
        ArtistSort.Starred -> compareBy { it.starred ?: 0L }
    }
    return artists.sortedWith(if (ascending) comparator else comparator.reversed())
}

fun sortSongs(
    songs: List<Song>,
    sort: SongSort,
    ascending: Boolean,
): List<Song> {
    val comparator: Comparator<Song> = when (sort) {
        SongSort.Title -> compareBy { it.sortName.ifBlank { it.title }.lowercase() }
        SongSort.Artist -> compareBy({ it.artistSort.ifBlank { it.artist.orEmpty() }.lowercase() }, { it.sortName.ifBlank { it.title }.lowercase() })
        SongSort.Added -> compareBy { it.created }
    }
    return songs.sortedWith(if (ascending) comparator else comparator.reversed())
}

fun sortPlaylists(
    playlists: List<Playlist>,
    sort: PlaylistSort,
    ascending: Boolean,
): List<Playlist> {
    val comparator: Comparator<Playlist> = when (sort) {
        PlaylistSort.Name -> compareBy { it.name.lowercase() }
        PlaylistSort.Added -> compareBy { it.created }
        PlaylistSort.Updated -> compareBy { it.changed }
    }
    return playlists.sortedWith(if (ascending) comparator else comparator.reversed())
}
