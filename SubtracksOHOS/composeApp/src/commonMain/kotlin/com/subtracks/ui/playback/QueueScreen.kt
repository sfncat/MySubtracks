package com.subtracks.ui.playback

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subtracks.di.AppContainer
import com.subtracks.resources.Res
import com.subtracks.resources.navigation_back
import com.subtracks.resources.queue_empty
import com.subtracks.resources.queue_remove
import com.subtracks.resources.queue_reorder
import com.subtracks.resources.queue_title
import com.subtracks.ui.components.AppIcons
import com.subtracks.ui.components.EmptyState
import com.subtracks.ui.components.artistSubtitle
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun QueueScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val controller = container.playbackController
    val playback by controller.state.collectAsState()
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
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
                text = stringResource(Res.string.queue_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { controller.clearQueue() },
                enabled = playback.queue.isNotEmpty(),
            ) {
                Icon(
                    imageVector = AppIcons.Delete,
                    contentDescription = stringResource(Res.string.queue_remove),
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        if (playback.queue.isEmpty()) {
            EmptyState(text = stringResource(Res.string.queue_empty), modifier = Modifier.weight(1f))
        } else {
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                itemsIndexed(playback.queue, key = { index, song -> "${song.id}-$index" }) { index, song ->
                    val isCurrent = index == playback.index
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isCurrent) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.background)
                            .clickable { scope.launch { controller.jumpTo(index) } }
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isCurrent) "\u25B6" else (index + 1).toString(),
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.width(32.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else null,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = song.artistSubtitle().orEmpty(),
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        IconButton(
                            onClick = { controller.move(index, index - 1) },
                            enabled = index > 0,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.ArrowUpward,
                                contentDescription = stringResource(Res.string.queue_reorder),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { controller.move(index, index + 1) },
                            enabled = index < playback.queue.lastIndex,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.ArrowDownward,
                                contentDescription = stringResource(Res.string.queue_reorder),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(2.dp))
                        IconButton(
                            onClick = { scope.launch { controller.removeAt(index) } },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = stringResource(Res.string.queue_remove),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
