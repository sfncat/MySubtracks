package com.subtracks.ui.playback

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.subtracks.data.repo.CoverArtLoader
import com.subtracks.playback.PlaybackController
import com.subtracks.ui.EmptyState
import kotlinx.coroutines.launch

@Composable
fun NowPlayingScreen(
    controller: PlaybackController,
    coverArtLoader: CoverArtLoader,
    sourceId: Long,
    onBack: () -> Unit,
) {
    val state by controller.state.collectAsState()
    val playerStatus by controller.playerStatus.collectAsState()
    val progress by controller.progress.collectAsState()
    val coverArtId by controller.coverArt.collectAsState()
    var artwork by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(sourceId, coverArtId) {
        artwork = coverArtLoader.load(sourceId, coverArtId, thumbnail = false)
    }
    val song = state.current
    Column(
        Modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Button(onClick = onBack, modifier = Modifier.align(Alignment.Start)) { Text("Back") }
        Spacer(Modifier.height(24.dp))
        if (song == null) {
            EmptyState("Nothing is playing")
        } else {
            Text(song.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(song.artist.orEmpty(), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            val art = artwork
            if (art != null) {
                Image(
                    bitmap = art,
                    contentDescription = "Album art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(200.dp),
                )
            } else {
                Spacer(Modifier.size(200.dp))
            }
            Spacer(Modifier.height(16.dp))
            val durationMs = progress.durationMs.coerceAtLeast(1L)
            val fraction = (progress.positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
            Slider(
                value = fraction,
                onValueChange = { controller.seek((it * durationMs).toLong()) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "${formatTime(progress.positionMs)} / ${formatTime(progress.durationMs)}  •  ${state.index + 1} / ${state.queue.size}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text("Status: ${playerStatus.name}", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(24.dp))
            RowOfControls(controller, state.isPlaying)
        }
    }
}

@Composable
private fun RowOfControls(
    controller: PlaybackController,
    isPlaying: Boolean,
) {
    val scope = rememberCoroutineScope()
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(onClick = { scope.launch { controller.previous() } }, enabled = true) { Text("Previous") }
        Button(onClick = { if (isPlaying) controller.pause() else controller.resume() }) {
            Text(if (isPlaying) "Pause" else "Play")
        }
        Button(onClick = { scope.launch { controller.next() } }, enabled = true) { Text("Next") }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}
