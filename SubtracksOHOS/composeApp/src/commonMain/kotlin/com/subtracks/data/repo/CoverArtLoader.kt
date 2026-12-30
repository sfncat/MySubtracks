package com.subtracks.data.repo

import androidx.compose.ui.graphics.ImageBitmap
import com.subtracks.data.model.coverArtKey
import com.subtracks.platform.HttpTransport
import com.subtracks.platform.LogLevel
import com.subtracks.platform.decodeImageBitmap
import com.subtracks.platform.platformLog
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Loads and caches Subsonic cover art in memory, keyed by [coverArtKey].
 *
 * Reuses the authenticated [HttpTransport] used for XML so token auth, fallback and timeout
 * behavior stay identical to the protocol layer. The LRU cache is bounded to avoid unlimited
 * native heap growth on HarmonyOS.
 */
class CoverArtLoader(
    private val sources: SourceRepository,
    private val http: HttpTransport,
    private val maxEntries: Int = 96,
) {
    private val mutex = Mutex()
    // Insertion-ordered LinkedHashMap with manual move-to-end; Kotlin/Native's common
    // LinkedHashMap has no java.util accessOrder constructor, so LRU is maintained explicitly.
    private val cache = LinkedHashMap<String, ImageBitmap>()

    suspend fun load(
        sourceId: Long,
        coverArt: String?,
        thumbnail: Boolean = false,
    ): ImageBitmap? {
        if (coverArt.isNullOrBlank()) return null
        val key = coverArtKey(sourceId, coverArt, thumbnail)
        mutex.withLock { cache.remove(key)?.also { cache[key] = it } }?.let { return it }

        val config = sources.activeConfig() ?: return null
        val (source, _) = sources.buildSource(config)
        val url = source.coverArtUri(coverArt, thumbnail) ?: return null
        return runCatching {
            val bytes = http.getBytes(url, timeoutMs = COVER_TIMEOUT_MS)
            decodeImageBitmap(bytes)
        }.onFailure {
            platformLog(LogLevel.Warn, "coverart", "load failed for $key: ${it.message}")
        }.getOrNull().also { bitmap ->
            if (bitmap != null) {
                mutex.withLock {
                    cache[key] = bitmap
                    while (cache.size > maxEntries) {
                        val eldest = cache.keys.first()
                        cache.remove(eldest)
                    }
                }
            }
        }
    }

    suspend fun loadUrl(url: String?): ImageBitmap? {
        if (url.isNullOrBlank()) return null
        val key = "url:$url"
        mutex.withLock { cache.remove(key)?.also { cache[key] = it } }?.let { return it }
        return runCatching {
            val bytes = http.getBytes(url, timeoutMs = COVER_TIMEOUT_MS)
            decodeImageBitmap(bytes)
        }.onFailure {
            platformLog(LogLevel.Warn, "coverart", "load url failed for $key: ${it.message}")
        }.getOrNull().also { bitmap ->
            if (bitmap != null) {
                mutex.withLock {
                    cache[key] = bitmap
                    while (cache.size > maxEntries) {
                        val eldest = cache.keys.first()
                        cache.remove(eldest)
                    }
                }
            }
        }
    }

    suspend fun clear() = mutex.withLock { cache.clear() }

    companion object {
        const val COVER_TIMEOUT_MS = 15_000L
    }
}
