package com.subtracks.data.model

enum class DownloadStatus { Queued, Running, Completed, Failed }

enum class DownloadList { Album, Playlist, Artist }

data class DownloadedSong(
    val sourceId: Long,
    val songId: String,
    val title: String,
    val albumId: String? = null,
    val albumName: String? = null,
    val artistId: String? = null,
    val artistName: String? = null,
    val status: DownloadStatus = DownloadStatus.Queued,
    val size: Long = 0L,
    val bytes: Long = 0L,
    val total: Long = 0L,
    val error: String? = null,
    val artistSort: String = artistName.orEmpty(),
    val albumSort: String = albumName.orEmpty(),
    val songSort: String = title,
    val track: Long? = null,
    val albumCoverArt: String? = null,
    val artistCoverArt: String? = null,
    val requestList: DownloadList? = null,
    val requestRefId: String? = null,
    val requestName: String? = null,
    val requestCoverArt: String? = null,
    val localPath: String? = null,
) {
    val progress: Float?
        get() = total.takeIf { it > 0L }?.let { (bytes.toFloat() / it).coerceIn(0f, 1f) }
}

fun DownloadedSong.toSong(): Song =
    Song(
        sourceId = sourceId,
        id = songId,
        albumId = albumId,
        artistId = artistId,
        title = title,
        album = albumName,
        artist = artistName,
        duration = null,
        track = track,
        disc = null,
        starred = null,
        sortName = songSort,
        artistSort = artistSort,
    )
