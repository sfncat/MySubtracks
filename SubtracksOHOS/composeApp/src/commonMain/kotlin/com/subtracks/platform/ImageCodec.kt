package com.subtracks.platform

import androidx.compose.ui.graphics.ImageBitmap

/** Decodes encoded image bytes (JPEG/PNG/WebP) into a Compose ImageBitmap on each platform. */
expect fun decodeImageBitmap(bytes: ByteArray): ImageBitmap?
