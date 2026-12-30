package com.subtracks.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.subtracks.data.model.DownloadStatus
import com.subtracks.data.model.Song
import com.subtracks.data.source.StarType
import com.subtracks.di.AppContainer
import com.subtracks.platform.epochSeconds
import com.subtracks.resources.Res
import com.subtracks.resources.action_close
import com.subtracks.resources.actions_download
import com.subtracks.resources.actions_star
import com.subtracks.resources.actions_unstar
import com.subtracks.resources.add_to_queue
import com.subtracks.resources.delete_download
import com.subtracks.resources.info
import com.subtracks.resources.info_added
import com.subtracks.resources.info_album
import com.subtracks.resources.info_artist
import com.subtracks.resources.info_close
import com.subtracks.resources.info_disc
import com.subtracks.resources.info_duration
import com.subtracks.resources.info_genre
import com.subtracks.resources.info_last_played
import com.subtracks.resources.info_plays
import com.subtracks.resources.info_starred
import com.subtracks.resources.info_title
import com.subtracks.resources.info_track
import com.subtracks.resources.info_track_number
import com.subtracks.resources.info_yes
import com.subtracks.resources.open_album
import com.subtracks.resources.open_artist
import com.subtracks.resources.play_next
import com.subtracks.resources.retry_download
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun SongActionsDialog(
    song: Song,
    sourceId: Long,
    container: AppContainer,
    onDismiss: () -> Unit,
    onOpenAlbum: ((String) -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val allDownloads by container.downloadRepository.entries.collectAsState()
    val download = remember(allDownloads, sourceId, song.id) {
        allDownloads.firstOrNull { it.sourceId == sourceId && it.songId == song.id }
    }
    var showInfo by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(song.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                MenuAction(stringResource(Res.string.play_next)) {
                    container.playbackController.playNext(song)
                    onDismiss()
                }
                MenuAction(stringResource(Res.string.add_to_queue)) {
                    scope.launch { container.playbackController.addToQueue(song) }
                    onDismiss()
                }
                val status = download?.status
                if (status == DownloadStatus.Completed) {
                    MenuAction(stringResource(Res.string.delete_download)) {
                        scope.launch { container.downloadRepository.deleteSongs(sourceId, listOf(song.id)) }
                        onDismiss()
                    }
                } else if (status == DownloadStatus.Failed) {
                    MenuAction(stringResource(Res.string.retry_download)) {
                        scope.launch { container.downloadRepository.retry(sourceId, listOf(song.id)) }
                        onDismiss()
                    }
                } else if (status == null) {
                    MenuAction(stringResource(Res.string.actions_download)) {
                        scope.launch { container.downloadRepository.downloadSongs(sourceId, listOf(song)) }
                        onDismiss()
                    }
                }
                val starred = song.starred != null
                MenuAction(stringResource(if (starred) Res.string.actions_unstar else Res.string.actions_star)) {
                    scope.launch {
                        runCatching {
                            container.sourceRepository.setStar(sourceId, StarType.Song, song.id, !starred)
                            container.libraryRepository.setSongStar(
                                sourceId,
                                song.id,
                                if (!starred) epochSeconds() else null,
                            )
                        }
                    }
                    onDismiss()
                }
                if (onOpenAlbum != null && !song.albumId.isNullOrBlank()) {
                    MenuAction(stringResource(Res.string.open_album)) {
                        onOpenAlbum(song.albumId)
                        onDismiss()
                    }
                }
                if (onOpenArtist != null && !song.artistId.isNullOrBlank()) {
                    MenuAction(stringResource(Res.string.open_artist)) {
                        onOpenArtist(song.artistId)
                        onDismiss()
                    }
                }
                MenuAction(stringResource(Res.string.info)) {
                    showInfo = true
                }
                MenuAction(stringResource(Res.string.action_close), onDismiss)
            }
        },
        confirmButton = {},
    )

    if (showInfo) {
        SongInfoDialog(song = song, onDismiss = { showInfo = false })
    }
}

@Composable
private fun MenuAction(
    label: String,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    )
}

@Composable
private fun SongInfoDialog(
    song: Song,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.info)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                InfoLine(stringResource(Res.string.info_title), song.title)
                song.artistSubtitle()?.let { InfoLine(stringResource(Res.string.info_artist), it) }
                song.album?.let { InfoLine(stringResource(Res.string.info_album), it) }
                song.genre?.let { InfoLine(stringResource(Res.string.info_genre), it) }
                song.duration?.let { InfoLine(stringResource(Res.string.info_duration), formatTrackTime(it)) }
                if (song.disc != null || song.track != null) {
                    val display =
                        if (song.track != null) {
                            val disc = song.disc ?: 1L
                            "$disc.${song.track.toString().padStart(2, '0')}"
                        } else {
                            song.disc.toString()
                        }
                    InfoLine(stringResource(Res.string.info_track), display)
                }
                if (song.starred != null) {
                    InfoLine(stringResource(Res.string.info_starred), stringResource(Res.string.info_yes))
                }
                if (song.playCount > 0L) {
                    InfoLine(stringResource(Res.string.info_plays), song.playCount.toString())
                }
                if (song.created > 0L) {
                    InfoLine(stringResource(Res.string.info_added), formatEpochDate(song.created))
                }
                song.played?.let {
                    InfoLine(stringResource(Res.string.info_last_played), formatEpochDate(it))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.info_close)) }
        },
    )
}

@Composable
private fun InfoLine(
    label: String,
    value: String,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(0.55f),
        )
    }
}

private fun formatEpochDate(seconds: Long): String {
    val days = seconds / 86400L
    val daySeconds = seconds % 86400L
    val (year, month, day) = civilFromDays(days)
    val hour = daySeconds / 3600L
    val minute = (daySeconds % 3600L) / 60L
    return "$year-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')} " +
        "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
}

private fun civilFromDays(daysSinceEpoch: Long): Triple<Long, Long, Long> {
    val z = daysSinceEpoch + 719468L
    val era = (if (z >= 0) z else z - 146096L) / 146097L
    val doe = z - era * 146097L
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365L
    val y = yoe + era * 400L
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = mp + if (mp < 10) 3 else -9
    return Triple(if (m <= 2) y + 1 else y, m, d)
}
