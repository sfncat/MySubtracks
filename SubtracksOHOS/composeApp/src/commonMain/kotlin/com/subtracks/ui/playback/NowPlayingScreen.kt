package com.subtracks.ui.playback

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subtracks.di.AppContainer
import com.subtracks.platform.setKeepScreenOn
import com.subtracks.playback.RepeatMode
import com.subtracks.resources.Res
import com.subtracks.resources.controls_next
import com.subtracks.resources.controls_pause
import com.subtracks.resources.controls_play
import com.subtracks.resources.controls_previous
import com.subtracks.resources.controls_queue
import com.subtracks.resources.controls_shuffle
import com.subtracks.resources.navigation_back
import com.subtracks.resources.queue_empty
import com.subtracks.resources.repeat_all
import com.subtracks.resources.repeat_off
import com.subtracks.resources.repeat_one
import com.subtracks.ui.components.AppIcons
import com.subtracks.ui.components.CoverArt
import com.subtracks.ui.components.EmptyState
import com.subtracks.ui.components.artistSubtitle
import com.subtracks.ui.components.formatDurationMs
import com.subtracks.ui.theme.rememberArtworkColors
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun NowPlayingScreen(
    container: AppContainer,
    sourceId: Long,
    onBack: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    val controller = container.playbackController
    val playback by controller.state.collectAsState()
    val progress by controller.progress.collectAsState()
    val coverArtId by controller.coverArt.collectAsState()
    val scope = rememberCoroutineScope()
    val song = playback.current
    var dragFraction by remember(song?.id) { mutableStateOf<Float?>(null) }
    val artworkColors = rememberArtworkColors(container, sourceId, coverArtId)
    val prefs by container.sourceRepository.preferences.collectAsState()
    LaunchedEffect(prefs.keepScreenOn) { setKeepScreenOn(prefs.keepScreenOn) }
    DisposableEffect(Unit) {
        onDispose { setKeepScreenOn(false) }
    }
    val backgroundTop = artworkColors?.surfaceVariant ?: MaterialTheme.colorScheme.background
    val backgroundBottom = artworkColors?.surface ?: MaterialTheme.colorScheme.background

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(backgroundTop, backgroundBottom)))
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = AppIcons.ArrowBack,
                    contentDescription = stringResource(Res.string.navigation_back),
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = song?.album.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onOpenQueue) {
                Icon(
                    imageVector = AppIcons.QueueMusic,
                    contentDescription = stringResource(Res.string.controls_queue),
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        if (song == null) {
            EmptyState(text = stringResource(Res.string.queue_empty), modifier = Modifier.weight(1f))
            return@Column
        }

        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            CoverArt(
                container = container,
                sourceId = sourceId,
                coverArt = coverArtId,
                name = song.album ?: song.title,
                thumbnail = false,
                modifier = Modifier.fillMaxWidth(0.78f).aspectRatio(1f),
                corner = 12.dp,
            )
        }

        Text(
            text = song.title,
            style = MaterialTheme.typography.headlineSmall,
            color = artworkColors?.onSurface ?: MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = song.artistSubtitle().orEmpty(),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))

        val durationMs = progress.durationMs.coerceAtLeast(1L)
        val actualFraction = (progress.positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
        Slider(
            value = dragFraction ?: actualFraction,
            onValueChange = { dragFraction = it },
            onValueChangeFinished = {
                dragFraction?.let { controller.seek((it * durationMs).toLong()) }
                dragFraction = null
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatDurationMs(progress.positionMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatDurationMs(progress.durationMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { controller.toggleShuffle() }) {
                Icon(
                    imageVector = AppIcons.Shuffle,
                    contentDescription = stringResource(Res.string.controls_shuffle),
                    tint = if (playback.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(
                onClick = { scope.launch { controller.previous() } },
                enabled = playback.hasPrevious || playback.repeatMode == RepeatMode.All,
            ) {
                Icon(
                    imageVector = AppIcons.SkipPrevious,
                    contentDescription = stringResource(Res.string.controls_previous),
                    modifier = Modifier.size(32.dp),
                )
            }
            Surface(
                onClick = { if (playback.isPlaying) controller.pause() else controller.resume() },
                shape = CircleShape,
                color = artworkColors?.primary ?: MaterialTheme.colorScheme.primary,
                contentColor = artworkColors?.onPrimary ?: MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(64.dp),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (playback.isPlaying) AppIcons.Pause else AppIcons.PlayArrow,
                        contentDescription = stringResource(if (playback.isPlaying) Res.string.controls_pause else Res.string.controls_play),
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
            IconButton(
                onClick = { scope.launch { controller.next() } },
                enabled = playback.hasNext || playback.repeatMode == RepeatMode.All,
            ) {
                Icon(
                    imageVector = AppIcons.SkipNext,
                    contentDescription = stringResource(Res.string.controls_next),
                    modifier = Modifier.size(32.dp),
                )
            }
            IconButton(onClick = { controller.cycleRepeat() }) {
                Icon(
                    imageVector = if (playback.repeatMode == RepeatMode.One) AppIcons.RepeatOne else AppIcons.Repeat,
                    contentDescription = when (playback.repeatMode) {
                        RepeatMode.Off -> stringResource(Res.string.repeat_off)
                        RepeatMode.All -> stringResource(Res.string.repeat_all)
                        RepeatMode.One -> stringResource(Res.string.repeat_one)
                    },
                    tint = if (playback.repeatMode != RepeatMode.Off) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Text(
            text = "${playback.index + 1} / ${playback.queue.size}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        )
    }
}
