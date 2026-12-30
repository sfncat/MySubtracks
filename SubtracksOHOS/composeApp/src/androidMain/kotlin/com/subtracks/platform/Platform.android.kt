package com.subtracks.platform

import com.subtracks.data.model.Album
import com.subtracks.data.model.Artist
import com.subtracks.data.model.Playlist
import com.subtracks.data.model.PlaylistSong
import com.subtracks.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** JVM/Android reference implementation; lets commonMain protocol logic be tested without DevEco. */
actual fun createHttpTransport(): HttpTransport = JvmHttpTransport()

actual fun createXmlParser(): XmlParser = StreamingXmlParser()

actual fun createKeyValueStore(): KeyValueStore = InMemoryKeyValueStore()

actual fun createLibraryStore(): LibraryStore = InMemoryLibraryStore()

/** JVM/Android reference sink; production Android uses Media3 ExoPlayer + MediaSessionService. */
actual fun createLocalFileStore(): LocalFileStore = JvmLocalFileStore()

private class JvmLocalFileStore : LocalFileStore {
    private val files = LinkedHashMap<String, ByteArray>()

    override suspend fun write(
        relativePath: String,
        bytes: ByteArray,
    ): String {
        files[relativePath] = bytes
        return "memory://$relativePath"
    }

    override suspend fun delete(relativePath: String) {
        files.remove(relativePath)
    }
}

actual fun createPlayerSink(): PlayerSink =
    object : PlayerSink {
        override fun play(streamUrl: String, title: String, artist: String?, coverUrl: String?) =
            println("[PlayerSink][JVM] play $title <- $streamUrl")
        override fun pause() = println("[PlayerSink][JVM] pause")
        override fun resume() = println("[PlayerSink][JVM] resume")
        override fun stop() = println("[PlayerSink][JVM] stop")
    }

actual fun setKeepScreenOn(enabled: Boolean) = Unit

actual fun epochSeconds(): Long = System.currentTimeMillis() / 1000L

actual fun platformLog(
    level: LogLevel,
    tag: String,
    message: String,
) {
    println("[${level.name}][$tag] $message")
}

private class JvmHttpTransport : HttpTransport {
    override suspend fun get(
        url: String,
        timeoutMs: Long?,
    ): HttpResponse =
        withContext(Dispatchers.IO) {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            timeoutMs?.let {
                connection.connectTimeout = it.toInt().coerceAtLeast(1)
                connection.readTimeout = it.toInt().coerceAtLeast(1)
            }
            val status = connection.responseCode
            val body: InputStream? = if (status in 200..299) connection.inputStream else connection.errorStream
            object : HttpResponse {
                override val statusCode: Int = status

                override fun read(
                    buffer: ByteArray,
                    offset: Int,
                    length: Int,
                ): Int = body?.read(buffer, offset, length) ?: -1

                override fun close() {
                    body?.close()
                    connection.disconnect()
                }
            }
        }
}

private class InMemoryKeyValueStore : KeyValueStore {
    private val values = LinkedHashMap<String, Any?>()

    override suspend fun loadAll(): Map<String, Any?> = values.toMap()
    override suspend fun put(key: String, value: Any?) { values[key] = value }
    override suspend fun remove(key: String) { values.remove(key) }
}

/** Test/mirror store; production Android uses Room 3, HarmonyOS uses @ohos.data.sqlite. */
private class InMemoryLibraryStore : LibraryStore {
    private val artists = LinkedHashMap<Pair<Long, String>, Artist>()
    private val albums = LinkedHashMap<Pair<Long, String>, Album>()
    private val songs = LinkedHashMap<Pair<Long, String>, Song>()
    private val playlists = LinkedHashMap<Pair<Long, String>, Playlist>()
    private val playlistSongs = LinkedHashMap<Triple<Long, String, Long>, PlaylistSong>()

    override suspend fun replaceArtists(sourceId: Long, rows: List<Artist>) {
        artists.keys.removeAll { it.first == sourceId }
        rows.forEach { artists[sourceId to it.id] = it }
    }

    override suspend fun replaceAlbums(sourceId: Long, rows: List<Album>) {
        albums.keys.removeAll { it.first == sourceId }
        rows.forEach { albums[sourceId to it.id] = it }
    }

    override suspend fun replaceSongs(sourceId: Long, rows: List<Song>) {
        songs.keys.removeAll { it.first == sourceId }
        rows.forEach { songs[sourceId to it.id] = it }
    }

    override suspend fun replacePlaylists(sourceId: Long, rows: List<Playlist>) {
        playlists.keys.removeAll { it.first == sourceId }
        rows.forEach { playlists[sourceId to it.id] = it }
    }

    override suspend fun replacePlaylistSongs(sourceId: Long, rows: List<PlaylistSong>) {
        playlistSongs.keys.removeAll { it.first == sourceId }
        rows.forEach { playlistSongs[Triple(sourceId, it.playlistId, it.position)] = it }
    }

    override suspend fun artists(sourceId: Long): List<Artist> = artists.filterKeys { it.first == sourceId }.values.toList()
    override suspend fun albums(sourceId: Long): List<Album> = albums.filterKeys { it.first == sourceId }.values.toList()
    override suspend fun songs(sourceId: Long): List<Song> = songs.filterKeys { it.first == sourceId }.values.toList()
    override suspend fun playlists(sourceId: Long): List<Playlist> = playlists.filterKeys { it.first == sourceId }.values.toList()

    override suspend fun playlistSongs(sourceId: Long, playlistId: String): List<Song> {
        val ids = playlistSongs.filterKeys { it.first == sourceId && it.second == playlistId }.values
            .sortedBy { it.position }.map { it.songId }.toSet()
        return songs.filterKeys { it.first == sourceId && it.second in ids }.values.toList()
    }

    override suspend fun setSongStar(sourceId: Long, songId: String, starred: Long?) {
        val key = sourceId to songId
        songs[key]?.let { songs[key] = it.copy(starred = starred) }
    }

    override suspend fun setAlbumStar(sourceId: Long, albumId: String, starred: Long?) {
        val key = sourceId to albumId
        albums[key]?.let { albums[key] = it.copy(starred = starred) }
    }

    override suspend fun setArtistStar(sourceId: Long, artistId: String, starred: Long?) {
        val key = sourceId to artistId
        artists[key]?.let { artists[key] = it.copy(starred = starred) }
    }
}
