package com.subtracks.ui.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.subtracks.di.AppContainer

@Composable
internal fun AlbumCover(
    container: AppContainer,
    sourceId: Long,
    coverArt: String?,
) {
    var artwork by remember(coverArt) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(sourceId, coverArt) {
        artwork = container.coverArtLoader.load(sourceId, coverArt, thumbnail = true)
    }
    val bitmap = artwork
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Album art",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(120.dp),
        )
    } else {
        Box(
            Modifier.fillMaxWidth().height(120.dp)
                .background(Color(0xFF2B2930))
        )
    }
}
