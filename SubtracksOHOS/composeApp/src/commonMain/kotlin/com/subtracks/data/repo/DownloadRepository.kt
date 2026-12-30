package com.subtracks.data.repo

import com.subtracks.data.model.DownloadList
import com.subtracks.data.model.DownloadStatus
import com.subtracks.data.model.DownloadedSong
import com.subtracks.data.model.Song
import com.subtracks.platform.HttpTransport
import com.subtracks.platform.KeyValueStore
import com.subtracks.platform.LocalFileStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Simplified HarmonyOS download manager: writes completed tracks into the app sandbox through
 * [LocalFileStore] and keeps metadata in Preferences. Unlike Android's resumable DownloadEngine it
 * downloads a whole track body per request and persists state after each transition.
 */
class DownloadRepository(
    private val prefs: KeyValueStore,
    private val http: HttpTransport,
    private val library: LibraryRepository,
    private val sources: SourceRepository,
    private val files: LocalFileStore,
) {
    private val _entries = MutableStateFlow<List<DownloadedSong>>(emptyList())
    val entries: StateFlow<List<DownloadedSong>> = _entries.asStateFlow()

    private val initMutex = Mutex()
    private val downloadMutex = Mutex()
    private val persistMutex = Mutex()
    private var initialized = false

    suspend fun initialize() {
        initMutex.withLock {
            if (initialized) return
            val raw = prefs.loadAll()[DOWNLOADS_META_KEY] as? String
            _entries.value = decodeEntries(raw)
            initialized = true
        }
    }

    fun localPath(
        sourceId: Long,
        songId: String,
    ): String? {
        val entry = _entries.value.firstOrNull { it.sourceId == sourceId && it.songId == songId }
        return entry?.localPath?.takeIf { entry.status == DownloadStatus.Completed && it.isNotBlank() }
    }

    fun entry(
        sourceId: Long,
        songId: String,
    ): DownloadedSong? = _entries.value.firstOrNull { it.sourceId == sourceId && it.songId == songId }

    fun entriesFor(sourceId: Long): List<DownloadedSong> = _entries.value.filter { it.sourceId == sourceId }

    suspend fun downloadSongs(
        sourceId: Long,
        songs: List<Song>,
        list: DownloadList? = null,
        refId: String? = null,
        refName: String? = null,
        refCoverArt: String? = null,
    ) {
        initialize()
        if (songs.isEmpty()) return
        downloadMutex.withLock {
            val config = sources.activeConfig()?.takeIf { it.id == sourceId } ?: return@withLock
            if (sources.preferences.value.offlineMode) {
                for (song in songs) {
                    updateEntry(
                        baseEntry(sourceId, song, list, refId, refName, refCoverArt).copy(
                            status = DownloadStatus.Failed,
                            error = "Offline mode is on",
                        ),
                    )
                }
                persist()
                return@withLock
            }
            val (source, _) = sources.buildSource(config)
            val albumCovers = library.albums(sourceId).associate { it.id to it.coverArt }
            for (song in songs) {
                val existing = entry(sourceId, song.id)
                if (existing?.status == DownloadStatus.Completed && existing.localPath != null) continue
                val base =
                    baseEntry(sourceId, song, list, refId, refName, refCoverArt).copy(
                        albumCoverArt = song.albumId?.let { albumCovers[it] },
                    )
                updateEntry(base.copy(status = DownloadStatus.Running, error = null, bytes = 0L))
                persist()
                val result =
                    runCatching {
                        val bytes = http.getBytes(source.streamUri(song.id), timeoutMs = DOWNLOAD_TIMEOUT_MS)
                        val relativePath = "downloads/$sourceId/${safeFileName(song.id)}.audio"
                        val absolutePath = files.write(relativePath, bytes)
                        bytes.size.toLong() to absolutePath
                    }
                result.fold(
                    onSuccess = { (size, absolutePath) ->
                        updateEntry(
                            base.copy(
                                status = DownloadStatus.Completed,
                                bytes = size,
                                total = size,
                                size = size,
                                error = null,
                                localPath = absolutePath,
                            ),
                        )
                    },
                    onFailure = { failure ->
                        updateEntry(
                            base.copy(
                                status = DownloadStatus.Failed,
                                bytes = 0L,
                                total = 0L,
                                error = failure.message ?: "Download failed",
                                localPath = null,
                            ),
                        )
                    },
                )
                persist()
            }
        }
    }

    suspend fun deleteSongs(
        sourceId: Long,
        songIds: List<String>,
    ) {
        initialize()
        if (songIds.isEmpty()) return
        val ids = songIds.toSet()
        val removed = _entries.value.filter { it.sourceId == sourceId && it.songId in ids }
        for (entry in removed) {
            deleteLocalFile(sourceId, entry.songId)
        }
        _entries.value = _entries.value.filterNot { it.sourceId == sourceId && it.songId in ids }
        persist()
    }

    suspend fun deleteCompleted(sourceId: Long) {
        initialize()
        val completed = _entries.value.filter { it.sourceId == sourceId && it.status == DownloadStatus.Completed }
        for (entry in completed) {
            deleteLocalFile(sourceId, entry.songId)
        }
        _entries.value = _entries.value.filterNot { it.sourceId == sourceId && it.status == DownloadStatus.Completed }
        persist()
    }

    suspend fun removeSource(sourceId: Long) {
        initialize()
        val sourceEntries = _entries.value.filter { it.sourceId == sourceId }
        for (entry in sourceEntries) {
            deleteLocalFile(sourceId, entry.songId)
        }
        _entries.value = _entries.value.filterNot { it.sourceId == sourceId }
        persist()
    }

    suspend fun retry(
        sourceId: Long,
        songIds: List<String>,
    ) {
        initialize()
        val ids = songIds.toSet()
        val failed = _entries.value.filter { it.sourceId == sourceId && it.songId in ids }
        val songs =
            failed.map { entry ->
                Song(
                    sourceId = sourceId,
                    id = entry.songId,
                    albumId = entry.albumId,
                    artistId = entry.artistId,
                    title = entry.title,
                    album = entry.albumName,
                    artist = entry.artistName,
                    duration = null,
                    track = entry.track,
                    disc = null,
                    starred = null,
                )
            }
        downloadSongs(sourceId, songs)
    }

    private suspend fun deleteLocalFile(
        sourceId: Long,
        songId: String,
    ) {
        runCatching { files.delete("downloads/$sourceId/${safeFileName(songId)}.audio") }
    }

    private fun baseEntry(
        sourceId: Long,
        song: Song,
        list: DownloadList?,
        refId: String?,
        refName: String?,
        refCoverArt: String?,
    ): DownloadedSong =
        DownloadedSong(
            sourceId = sourceId,
            songId = song.id,
            title = song.title,
            albumId = song.albumId,
            albumName = song.album,
            artistId = song.artistId,
            artistName = song.artist,
            status = DownloadStatus.Queued,
            songSort = song.sortName.ifBlank { song.title },
            artistSort = song.artistSort.ifBlank { song.artist.orEmpty() },
            albumSort = song.album.orEmpty(),
            track = song.track,
            requestList = list,
            requestRefId = refId,
            requestName = refName,
            requestCoverArt = refCoverArt,
        )

    private fun updateEntry(entry: DownloadedSong) {
        val next = _entries.value.toMutableList()
        val index = next.indexOfFirst { it.sourceId == entry.sourceId && it.songId == entry.songId }
        if (index >= 0) next[index] = entry else next += entry
        _entries.value = next
    }

    private suspend fun persist() {
        persistMutex.withLock {
            prefs.put(DOWNLOADS_META_KEY, encodeEntries(_entries.value))
        }
    }

    private fun safeFileName(id: String): String {
        val cleaned = id.map { ch -> if (ch.isLetterOrDigit() || ch == '-' || ch == '_') ch else '_' }.joinToString("")
        return cleaned.ifBlank { "song" }
    }

    companion object {
        const val DOWNLOADS_META_KEY = "downloads_meta"
        const val DOWNLOAD_TIMEOUT_MS = 300_000L
    }
}

private const val FIELD_SEPARATOR = '|'
private const val RECORD_SEPARATOR = ';'

private fun escapeField(value: String): String =
    value
        .replace("%", "%25")
        .replace("|", "%7C")
        .replace(";", "%3B")

private fun unescapeField(value: String): String =
    value
        .replace("%3B", ";")
        .replace("%7C", "|")
        .replace("%25", "%")

private fun encodeEntries(entries: List<DownloadedSong>): String =
    entries.joinToString(RECORD_SEPARATOR.toString()) { entry ->
        listOf(
            entry.sourceId.toString(),
            entry.songId,
            entry.title,
            entry.albumId.orEmpty(),
            entry.albumName.orEmpty(),
            entry.artistId.orEmpty(),
            entry.artistName.orEmpty(),
            entry.status.name,
            entry.size.toString(),
            entry.bytes.toString(),
            entry.total.toString(),
            entry.error.orEmpty(),
            entry.artistSort,
            entry.albumSort,
            entry.songSort,
            entry.track?.toString().orEmpty(),
            entry.albumCoverArt.orEmpty(),
            entry.artistCoverArt.orEmpty(),
            entry.requestList?.name.orEmpty(),
            entry.requestRefId.orEmpty(),
            entry.requestName.orEmpty(),
            entry.requestCoverArt.orEmpty(),
            entry.localPath.orEmpty(),
        ).joinToString(FIELD_SEPARATOR.toString()) { escapeField(it) }
    }

private fun decodeEntries(raw: String?): List<DownloadedSong> {
    if (raw.isNullOrEmpty()) return emptyList()
    return raw.split(RECORD_SEPARATOR).mapNotNull { record ->
        val fields = record.split(FIELD_SEPARATOR).map(::unescapeField)
        if (fields.size < 23) return@mapNotNull null
        val sourceId = fields[0].toLongOrNull() ?: return@mapNotNull null
        val songId = fields[1]
        if (songId.isEmpty()) return@mapNotNull null
        DownloadedSong(
            sourceId = sourceId,
            songId = songId,
            title = fields[2],
            albumId = fields[3].ifEmpty { null },
            albumName = fields[4].ifEmpty { null },
            artistId = fields[5].ifEmpty { null },
            artistName = fields[6].ifEmpty { null },
            status = DownloadStatus.entries.firstOrNull { it.name == fields[7] } ?: DownloadStatus.Failed,
            size = fields[8].toLongOrNull() ?: 0L,
            bytes = fields[9].toLongOrNull() ?: 0L,
            total = fields[10].toLongOrNull() ?: 0L,
            error = fields[11].ifEmpty { null },
            artistSort = fields[12],
            albumSort = fields[13],
            songSort = fields[14],
            track = fields[15].toLongOrNull(),
            albumCoverArt = fields[16].ifEmpty { null },
            artistCoverArt = fields[17].ifEmpty { null },
            requestList = DownloadList.entries.firstOrNull { it.name == fields[18] },
            requestRefId = fields[19].ifEmpty { null },
            requestName = fields[20].ifEmpty { null },
            requestCoverArt = fields[21].ifEmpty { null },
            localPath = fields[22].ifEmpty { null },
        )
    }
}
