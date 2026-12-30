package com.subtracks.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subtracks.data.model.Album
import com.subtracks.data.model.AlbumSongItem
import com.subtracks.data.model.Artist
import com.subtracks.data.model.HomeFeed
import com.subtracks.data.model.Song
import com.subtracks.di.AppContainer
import com.subtracks.resources.Res
import com.subtracks.resources.controls_more
import com.subtracks.resources.home_decade
import com.subtracks.resources.home_empty
import com.subtracks.resources.home_section_decades
import com.subtracks.resources.home_section_genres
import com.subtracks.resources.home_section_most_played
import com.subtracks.resources.home_section_most_played_artists
import com.subtracks.resources.home_section_recently_added
import com.subtracks.resources.home_section_recently_played_artists
import com.subtracks.resources.home_section_recently_starred
import com.subtracks.resources.home_section_rediscover
import com.subtracks.resources.resources_sort_by_recently_played
import com.subtracks.resources.sync
import com.subtracks.ui.components.AppIcons
import com.subtracks.ui.components.CoverArt
import com.subtracks.ui.components.EmptyState
import com.subtracks.ui.components.LoadingState
import com.subtracks.ui.components.SongRow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

enum class HomeSection(
    val title: StringResource,
    val icon: ImageVector,
) {
    RecentlyPlayedAlbums(Res.string.resources_sort_by_recently_played, AppIcons.Album),
    RecentlyPlayedArtists(Res.string.home_section_recently_played_artists, AppIcons.Person),
    MostPlayedAlbums(Res.string.home_section_most_played, AppIcons.Album),
    MostPlayedArtists(Res.string.home_section_most_played_artists, AppIcons.Person),
    Genres(Res.string.home_section_genres, AppIcons.Tune),
    Decades(Res.string.home_section_decades, AppIcons.Tune),
    RecentlyStarredSongs(Res.string.home_section_recently_starred, AppIcons.Star),
    RecentlyAddedAlbums(Res.string.home_section_recently_added, AppIcons.Album),
    Rediscover(Res.string.home_section_rediscover, AppIcons.PlaylistPlay),
}

@Composable
fun HomeScreen(
    container: AppContainer,
    sourceId: Long,
    feed: HomeFeed?,
    loading: Boolean,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenSection: (HomeSection) -> Unit,
    onOpenGenre: (String) -> Unit,
    onOpenDecade: (Long) -> Unit,
    onPlaySong: (Song) -> Unit,
    onSongMore: (Song) -> Unit,
    onSync: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (loading || feed == null) {
        LoadingState(modifier)
        return
    }
    if (feed.isEmpty) {
        EmptyState(
            text = stringResource(Res.string.home_empty),
            modifier = modifier,
            actionLabel = stringResource(Res.string.sync),
            onAction = onSync,
        )
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp),
    ) {
        albumRow(
            section = HomeSection.RecentlyAddedAlbums,
            albums = feed.recentlyAddedAlbums,
            container = container,
            sourceId = sourceId,
            onOpenAlbum = onOpenAlbum,
            onOpenSection = onOpenSection,
        )
        artistRow(
            section = HomeSection.RecentlyPlayedArtists,
            artists = feed.recentlyPlayedArtists,
            container = container,
            sourceId = sourceId,
            onOpenArtist = onOpenArtist,
            onOpenSection = onOpenSection,
        )
        starredSongsRow(
            section = HomeSection.RecentlyStarredSongs,
            songs = feed.recentlyStarredSongs,
            container = container,
            sourceId = sourceId,
            onPlaySong = onPlaySong,
            onSongMore = onSongMore,
            onOpenSection = onOpenSection,
        )
        albumRow(
            section = HomeSection.MostPlayedAlbums,
            albums = feed.mostPlayedAlbums,
            container = container,
            sourceId = sourceId,
            onOpenAlbum = onOpenAlbum,
            onOpenSection = onOpenSection,
        )
        genreBlock(
            section = HomeSection.Genres,
            genres = feed.genres,
            onOpenGenre = onOpenGenre,
            onOpenSection = onOpenSection,
        )
        albumRow(
            section = HomeSection.RecentlyPlayedAlbums,
            albums = feed.recentlyPlayedAlbums,
            container = container,
            sourceId = sourceId,
            onOpenAlbum = onOpenAlbum,
            onOpenSection = onOpenSection,
        )
        artistRow(
            section = HomeSection.MostPlayedArtists,
            artists = feed.mostPlayedArtists,
            container = container,
            sourceId = sourceId,
            onOpenArtist = onOpenArtist,
            onOpenSection = onOpenSection,
        )
        decadeRow(
            section = HomeSection.Decades,
            decades = feed.decades,
            onOpenDecade = onOpenDecade,
            onOpenSection = onOpenSection,
        )
        albumRow(
            section = HomeSection.Rediscover,
            albums = feed.rediscoverAlbums,
            container = container,
            sourceId = sourceId,
            onOpenAlbum = onOpenAlbum,
            onOpenSection = onOpenSection,
        )
    }
}

@Composable
fun HomeSectionHeader(
    section: HomeSection,
    onMore: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 20.dp, bottom = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = section.icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(section.title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        if (onMore != null) {
            TextButton(onClick = onMore) {
                Text(stringResource(Res.string.controls_more))
            }
        }
    }
}

private fun LazyListScope.albumRow(
    section: HomeSection,
    albums: List<Album>,
    container: AppContainer,
    sourceId: Long,
    onOpenAlbum: (String) -> Unit,
    onOpenSection: (HomeSection) -> Unit,
) {
    if (albums.isEmpty()) return
    item(key = "${section.name}-header") {
        HomeSectionHeader(section) { onOpenSection(section) }
    }
    item(key = "${section.name}-row") {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            items(albums, key = { it.id }) { album ->
                HomeAlbumTile(album, container, sourceId) { onOpenAlbum(album.id) }
            }
        }
    }
}

private fun LazyListScope.artistRow(
    section: HomeSection,
    artists: List<Artist>,
    container: AppContainer,
    sourceId: Long,
    onOpenArtist: (String) -> Unit,
    onOpenSection: (HomeSection) -> Unit,
) {
    if (artists.isEmpty()) return
    item(key = "${section.name}-header") {
        HomeSectionHeader(section) { onOpenSection(section) }
    }
    item(key = "${section.name}-row") {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            items(artists, key = { it.id }) { artist ->
                HomeArtistTile(artist, container, sourceId) { onOpenArtist(artist.id) }
            }
        }
    }
}

private fun LazyListScope.starredSongsRow(
    section: HomeSection,
    songs: List<AlbumSongItem>,
    container: AppContainer,
    sourceId: Long,
    onPlaySong: (Song) -> Unit,
    onSongMore: (Song) -> Unit,
    onOpenSection: (HomeSection) -> Unit,
) {
    if (songs.isEmpty()) return
    item(key = "${section.name}-header") {
        HomeSectionHeader(section) { onOpenSection(section) }
    }
    items(songs, key = { "starred-${it.song.id}" }) { item ->
        SongRow(
            song = item.song,
            container = container,
            sourceId = sourceId,
            coverArtId = item.coverArt,
            onMoreClick = { onSongMore(item.song) },
            onClick = { onPlaySong(item.song) },
        )
    }
}

private fun LazyListScope.genreBlock(
    section: HomeSection,
    genres: List<String>,
    onOpenGenre: (String) -> Unit,
    onOpenSection: (HomeSection) -> Unit,
) {
    if (genres.isEmpty()) return
    item(key = "${section.name}-header") {
        HomeSectionHeader(section) { onOpenSection(section) }
    }
    item(key = "${section.name}-row") {
        val rows = remember(genres) { brickRows(genres, GENRE_ROWS) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rows.forEach { rowGenres ->
                    if (rowGenres.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowGenres.forEach { genre ->
                                HomeChip(text = genre, onClick = { onOpenGenre(genre) })
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.decadeRow(
    section: HomeSection,
    decades: List<Long>,
    onOpenDecade: (Long) -> Unit,
    onOpenSection: (HomeSection) -> Unit,
) {
    if (decades.isEmpty()) return
    item(key = "${section.name}-header") {
        HomeSectionHeader(section) { onOpenSection(section) }
    }
    item(key = "${section.name}-row") {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            items(decades, key = { it }) { decade ->
                HomeChip(text = stringResource(Res.string.home_decade, decade), onClick = { onOpenDecade(decade) })
            }
        }
    }
}

@Composable
private fun HomeChip(
    text: String,
    onClick: () -> Unit,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun HomeAlbumTile(
    album: Album,
    container: AppContainer,
    sourceId: Long,
    onClick: () -> Unit,
) {
    Column(Modifier.width(132.dp).clickable(onClick = onClick)) {
        CoverArt(
            container = container,
            sourceId = sourceId,
            coverArt = album.coverArt,
            name = album.name,
            modifier = Modifier.size(132.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = album.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = album.albumArtist.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HomeArtistTile(
    artist: Artist,
    container: AppContainer,
    sourceId: Long,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier.width(104.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CoverArt(
            container = container,
            sourceId = sourceId,
            coverArt = artist.coverArt,
            name = artist.name,
            modifier = Modifier.size(104.dp),
            corner = 52.dp,
            imageUrl = artist.artistImageUrl,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = artist.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val GENRE_ROWS = 3
private const val GENRE_CHIP_WIDTH = 6

fun brickRows(
    genres: List<String>,
    rows: Int,
): List<List<String>> {
    if (rows < 2) return listOf(genres)
    val balanced = List(rows) { mutableListOf<String>() }
    val widths = LongArray(rows)
    genres.forEach { genre ->
        var shortest = 0
        for (i in 1 until rows) {
            if (widths[i] < widths[shortest]) shortest = i
        }
        balanced[shortest] += genre
        widths[shortest] += genre.length + GENRE_CHIP_WIDTH
    }
    return balanced
}
