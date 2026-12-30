package com.subtracks.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subtracks.data.model.Album
import com.subtracks.data.model.Artist
import com.subtracks.data.model.DownloadStatus
import com.subtracks.data.model.DownloadedSong
import com.subtracks.data.model.Playlist
import com.subtracks.data.model.Song
import com.subtracks.di.AppContainer
import com.subtracks.resources.Res
import com.subtracks.resources.resources_album_count
import com.subtracks.resources.resources_song_count
import org.jetbrains.compose.resources.pluralStringResource

@Composable
fun SongRow(
    song: Song,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    container: AppContainer? = null,
    sourceId: Long = 0L,
    coverArtId: String? = null,
    isPlaying: Boolean = false,
    trackNumber: Long? = null,
    durationSeconds: Long? = song.duration,
    download: DownloadedSong? = null,
    onMoreClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (container != null && (coverArtId != null || song.albumId != null)) {
            Box(Modifier.size(48.dp)) {
                CoverArt(
                    container = container,
                    sourceId = sourceId,
                    coverArt = coverArtId ?: song.albumId,
                    name = song.album ?: song.title,
                    modifier = Modifier.size(48.dp),
                    dim = isPlaying,
                )
                if (isPlaying) {
                    Icon(
                        imageVector = AppIcons.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.Center).size(24.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
        } else {
            Box(Modifier.width(36.dp), contentAlignment = Alignment.CenterStart) {
                if (isPlaying) {
                    Icon(
                        imageVector = AppIcons.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Text(
                        text = trackNumber?.toString().orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isPlaying) FontWeight.SemiBold else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = song.artistSubtitle().orEmpty(),
                color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (download != null) {
            val badge =
                when (download.status) {
                    DownloadStatus.Completed -> "\u2713"
                    DownloadStatus.Failed -> "!"
                    DownloadStatus.Running, DownloadStatus.Queued ->
                        download.progress?.let { "${(it * 100).toInt()}%" } ?: "\u2193"
                }
            Spacer(Modifier.width(6.dp))
            Text(
                text = badge,
                style = MaterialTheme.typography.bodySmall,
                color = if (download.status == DownloadStatus.Failed) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
        }
        val time = formatTrackTime(durationSeconds)
        if (time.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = time,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onMoreClick != null) {
            IconButton(onClick = onMoreClick, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = AppIcons.MoreHoriz,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun AlbumRow(
    album: Album,
    container: AppContainer,
    sourceId: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(
            container = container,
            sourceId = sourceId,
            coverArt = album.coverArt,
            name = album.name,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(4.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = album.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
            )
            val subtitle = listOfNotNull(
                album.albumArtist?.takeIf { it.isNotBlank() },
                album.year?.takeIf { it > 0 }?.toString(),
            ).joinToString(" \u00B7 ")
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
fun ArtistRow(
    artist: Artist,
    container: AppContainer,
    sourceId: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(
            container = container,
            sourceId = sourceId,
            coverArt = artist.coverArt,
            name = artist.name,
            modifier = Modifier.size(52.dp),
            corner = 26.dp,
            imageUrl = artist.artistImageUrl,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = artist.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = pluralStringResource(Res.plurals.resources_album_count, artist.albumCount.toInt(), artist.albumCount),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
fun PlaylistRow(
    playlist: Playlist,
    container: AppContainer,
    sourceId: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(
            container = container,
            sourceId = sourceId,
            coverArt = playlist.coverArt,
            name = playlist.name,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(4.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = pluralStringResource(Res.plurals.resources_song_count, playlist.songCount.toInt(), playlist.songCount),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
