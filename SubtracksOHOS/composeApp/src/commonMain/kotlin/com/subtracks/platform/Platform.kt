package com.subtracks.platform

import com.subtracks.playback.PlayerSink

/** Platform-neutral byte stream, backed by java.io.InputStream on Android and OHOS CAPI on HarmonyOS. */
interface StreamSource {
    fun read(
        buffer: ByteArray,
        offset: Int = 0,
        length: Int = buffer.size,
    ): Int

    fun close()
}

interface HttpResponse : StreamSource {
    val statusCode: Int
}

interface HttpTransport {
    /** Suspends until the full response body is available; never blocks the ArkTS UI thread. */
    suspend fun get(
        url: String,
        timeoutMs: Long? = null,
    ): HttpResponse

    /**
     * Reads the full response as raw bytes (used for cover art). The default implementation
     * streams from [get]; platforms whose text transport cannot carry binary data (HarmonyOS)
     * override this with a dedicated binary channel.
     */
    suspend fun getBytes(
        url: String,
        timeoutMs: Long? = null,
    ): ByteArray {
        val response = get(url, timeoutMs)
        return try {
            var result = ByteArray(0)
            val chunk = ByteArray(16 * 1024)
            while (true) {
                val read = response.read(chunk, 0, chunk.size)
                if (read <= 0) break
                val next = ByteArray(result.size + read)
                result.copyInto(next, 0, 0, result.size)
                chunk.copyInto(next, result.size, 0, read)
                result = next
            }
            result
        } finally {
            response.close()
        }
    }
}

class XmlAttrs(
    private val values: Map<String, String>,
) {
    operator fun get(name: String): String? = values[name]
    fun attr(name: String): String = values[name] ?: ""
    fun longAttr(name: String): Long? = attr(name).takeIf { it.isNotEmpty() }?.toLongOrNull()
    fun boolAttr(name: String): Boolean = attr(name).let { it == "1" || it.equals("true", ignoreCase = true) }
    fun floatAttr(name: String): Float? = attr(name).takeIf { it.isNotEmpty() }?.toFloatOrNull()?.takeIf { it.isFinite() }
}

abstract class XmlHandler {
    /** Set by the handler when the parser can stop reading the current response early. */
    open val stopReading: Boolean get() = false

    open fun onStart(
        name: String,
        attrs: XmlAttrs,
        depth: Int,
    ) = Unit

    open fun onEnd(
        name: String,
        depth: Int,
    ) = Unit

    open fun onText(text: String) = Unit

    open fun onFailure(cause: Throwable) = Unit
}

interface XmlParser {
    fun parse(
        stream: StreamSource,
        handler: XmlHandler,
    )
}

interface KeyValueStore {
    /** Loads all persisted entries in one round-trip (e.g. @ohos.data.preferences getAll). */
    suspend fun loadAll(): Map<String, Any?>
    suspend fun put(
        key: String,
        value: Any?,
    )
    suspend fun remove(key: String)
}

interface LibraryStore {
    suspend fun replaceArtists(sourceId: Long, rows: List<com.subtracks.data.model.Artist>)
    suspend fun replaceAlbums(sourceId: Long, rows: List<com.subtracks.data.model.Album>)
    suspend fun replaceSongs(sourceId: Long, rows: List<com.subtracks.data.model.Song>)
    suspend fun replacePlaylists(sourceId: Long, rows: List<com.subtracks.data.model.Playlist>)
    suspend fun replacePlaylistSongs(sourceId: Long, rows: List<com.subtracks.data.model.PlaylistSong>)
    suspend fun artists(sourceId: Long): List<com.subtracks.data.model.Artist>
    suspend fun albums(sourceId: Long): List<com.subtracks.data.model.Album>
    suspend fun songs(sourceId: Long): List<com.subtracks.data.model.Song>
    suspend fun albumSongs(sourceId: Long, albumId: String): List<com.subtracks.data.model.Song>
    suspend fun playlists(sourceId: Long): List<com.subtracks.data.model.Playlist>
    suspend fun playlistSongs(sourceId: Long, playlistId: String): List<com.subtracks.data.model.Song>
    suspend fun setSongStar(sourceId: Long, songId: String, starred: Long?)
    suspend fun setAlbumStar(sourceId: Long, albumId: String, starred: Long?)
    suspend fun setArtistStar(sourceId: Long, artistId: String, starred: Long?)
}

interface LocalFileStore {
    /** Writes bytes under the app sandbox at [relativePath] and returns the absolute path. */
    suspend fun write(
        relativePath: String,
        bytes: ByteArray,
    ): String

    suspend fun delete(relativePath: String)
}

enum class LogLevel { Debug, Info, Warn, Error }

expect fun createHttpTransport(): HttpTransport
expect fun createXmlParser(): XmlParser
expect fun createKeyValueStore(): KeyValueStore
expect fun createLibraryStore(): LibraryStore
expect fun createPlayerSink(): PlayerSink
expect fun createLocalFileStore(): LocalFileStore
expect fun setKeepScreenOn(enabled: Boolean)
expect fun platformLog(
    level: LogLevel,
    tag: String,
    message: String,
)

expect fun epochSeconds(): Long
