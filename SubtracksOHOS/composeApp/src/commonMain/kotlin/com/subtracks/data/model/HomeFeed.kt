package com.subtracks.data.model

data class HomeFeed(
    val recentlyPlayedAlbums: List<Album> = emptyList(),
    val recentlyPlayedArtists: List<Artist> = emptyList(),
    val mostPlayedAlbums: List<Album> = emptyList(),
    val mostPlayedArtists: List<Artist> = emptyList(),
    val genres: List<String> = emptyList(),
    val decades: List<Long> = emptyList(),
    val recentlyStarredSongs: List<AlbumSongItem> = emptyList(),
    val recentlyAddedAlbums: List<Album> = emptyList(),
    val rediscoverAlbums: List<Album> = emptyList(),
) {
    val isEmpty: Boolean
        get() =
            recentlyPlayedAlbums.isEmpty() &&
                recentlyPlayedArtists.isEmpty() &&
                mostPlayedAlbums.isEmpty() &&
                mostPlayedArtists.isEmpty() &&
                genres.isEmpty() &&
                decades.isEmpty() &&
                recentlyStarredSongs.isEmpty() &&
                recentlyAddedAlbums.isEmpty() &&
                rediscoverAlbums.isEmpty()
}
