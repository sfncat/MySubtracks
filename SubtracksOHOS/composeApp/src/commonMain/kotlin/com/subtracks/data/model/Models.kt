package com.subtracks.data.model

/**
 * Pure Kotlin mirror of MySubtracks' Room entities. Room annotations, FTS5 entities and
 * column type converters were stripped; the SQL schema is kept separately in
 * data/db/Schema.kt so the table definition can be reused verbatim by @ohos.data.sqlite.
 */
data class Source(
    val id: Long = 0,
    val name: String,
    val address: String,
    val isActive: Boolean = false,
    val createdAt: Long,
    val creditsStale: Boolean = true,
)

data class SubsonicCredentials(
    val sourceId: Long,
    val username: String,
    val password: String,
    val useTokenAuth: Boolean = true,
)

data class ArtistRef(
    val id: String,
    val name: String,
)

data class Artist(
    val sourceId: Long,
    val id: String,
    val name: String,
    val albumCount: Long,
    val starred: Long?,
    val coverArt: String? = null,
    val artistImageUrl: String? = null,
    val coverArts: List<String> = emptyList(),
    val downloadedCoverArts: List<String> = emptyList(),
    val playCount: Long = 0,
    val played: Long? = null,
    val songCount: Long = 0,
    val sortName: String = name,
    val credited: Boolean = true,
)

data class ArtistBio(
    val sourceId: Long,
    val artistId: String,
    val biography: String?,
)

data class Album(
    val sourceId: Long,
    val id: String,
    val artistId: String?,
    val name: String,
    val albumArtist: String?,
    val created: Long,
    val coverArt: String?,
    val genre: String?,
    val year: Long?,
    val starred: Long?,
    val songCount: Long,
    val discTitles: Map<Long, String> = emptyMap(),
    val playCount: Long = 0,
    val played: Long? = null,
    val artists: List<ArtistRef> = emptyList(),
    val sortName: String = name,
    val albumArtistSort: String = albumArtist.orEmpty(),
) {
    val artistRefs: List<ArtistRef>
        get() =
            artists.ifEmpty {
                artistId
                    ?.takeIf { it.isNotBlank() }
                    ?.let { listOf(ArtistRef(it, albumArtist.orEmpty())) }
                    .orEmpty()
            }
}

data class ArtistAlbums(
    val albumCredits: List<Album> = emptyList(),
    val appearances: List<Album> = emptyList(),
) {
    val count: Int get() = albumCredits.size + appearances.size
}

data class Disc(
    val sourceId: Long,
    val albumId: String,
    val disc: Long,
    val title: String,
)

data class Playlist(
    val sourceId: Long,
    val id: String,
    val name: String,
    val comment: String?,
    val coverArt: String?,
    val songCount: Long,
    val created: Long,
    val changed: Long = 0,
    val duration: Long = 0,
    val owner: String? = null,
    val shared: Boolean = false,
)

data class PlaylistSong(
    val sourceId: Long,
    val playlistId: String,
    val songId: String,
    val position: Long,
)

data class Song(
    val sourceId: Long,
    val id: String,
    val albumId: String?,
    val artistId: String?,
    val title: String,
    val album: String?,
    val artist: String?,
    val duration: Long?,
    val track: Long?,
    val disc: Long?,
    val starred: Long?,
    val genre: String? = null,
    val created: Long = 0,
    val playCount: Long = 0,
    val played: Long? = null,
    val trackGain: Float? = null,
    val albumGain: Float? = null,
    val trackPeak: Float? = null,
    val albumPeak: Float? = null,
    val genres: List<String> = emptyList(),
    val artists: List<ArtistRef> = emptyList(),
    val sortName: String = title,
    val artistSort: String = artist.orEmpty(),
) {
    val artistRefs: List<ArtistRef>
        get() =
            artists.ifEmpty {
                artistId
                    ?.takeIf { it.isNotBlank() }
                    ?.let { listOf(ArtistRef(it, artist.orEmpty())) }
                    .orEmpty()
            }
}

data class SongGenre(
    val sourceId: Long,
    val songId: String,
    val position: Long,
    val genre: String,
)

data class AlbumArtistRef(
    val sourceId: Long,
    val albumId: String,
    val position: Long,
    val artistId: String,
    val name: String,
)

data class SongArtistRef(
    val sourceId: Long,
    val songId: String,
    val position: Long,
    val artistId: String,
    val name: String,
)

enum class PendingActionKind { Scrobble, Star, Unstar }

data class PendingAction(
    val id: Long = 0,
    val sourceId: Long,
    val kind: PendingActionKind,
    val targetId: String,
    val starType: String? = null,
    val time: Long = 0,
)

sealed interface SongItem {
    val song: Song
    val coverArt: String?
    val playlistPosition: Long? get() = null
}

data class AlbumSongItem(
    override val song: Song,
    override val coverArt: String?,
) : SongItem

data class PlaylistSongItem(
    override val song: Song,
    override val coverArt: String?,
    val position: Long,
) : SongItem {
    override val playlistPosition: Long get() = position
}

data class DiscKey(
    val albumId: String,
    val disc: Long,
)

enum class QueueKind { Playlist, Album, Song, Artist, Genre, Downloaded, Starred }

data class QueueOrigin(
    val kind: QueueKind,
    val sourceId: Long,
    val refId: String,
)

data class PendingSyncOrigin(
    val sourceId: Long,
    val kind: QueueKind,
    val refId: String,
)

data class QueueEntry(
    val id: Long = 0,
    val position: Long,
    val sourceId: Long,
    val kind: QueueKind,
    val refId: String,
    val rangeStart: Long? = null,
    val rangeEnd: Long? = null,
    val originKind: QueueKind? = null,
    val originRefId: String? = null,
    val originOccurrence: Long? = null,
    val originEntryId: Long? = null,
) {
    val offset: Long get() = rangeStart ?: 0
    val count: Long? get() = rangeEnd?.let { (it - offset + 1).coerceAtLeast(0) }
    val origin: QueueOrigin get() = QueueOrigin(originKind ?: kind, sourceId, originRefId ?: refId)
}

data class UpNextEntry(
    val id: Long = 0,
    val position: Long,
    val sourceId: Long,
    val kind: QueueKind,
    val refId: String,
    val rangeStart: Long? = null,
    val rangeEnd: Long? = null,
    val originKind: QueueKind? = null,
    val originRefId: String? = null,
    val originOccurrence: Long? = null,
    val originEntryId: Long? = null,
) {
    val offset: Long get() = rangeStart ?: 0
    val count: Long? get() = rangeEnd?.let { (it - offset + 1).coerceAtLeast(0) }

    fun toQueueEntry(): QueueEntry =
        QueueEntry(
            id,
            position,
            sourceId,
            kind,
            refId,
            rangeStart,
            rangeEnd,
            originKind,
            originRefId,
            originOccurrence,
            originEntryId,
        )

    companion object {
        fun from(entry: QueueEntry): UpNextEntry =
            UpNextEntry(
                entry.id,
                entry.position,
                entry.sourceId,
                entry.kind,
                entry.refId,
                entry.rangeStart,
                entry.rangeEnd,
                entry.originKind,
                entry.originRefId,
                entry.originOccurrence,
                entry.originEntryId,
            )
    }
}

data class PlaybackCursor(
    val id: Long = 1,
    val queuePosition: Long,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
    val shuffleSeed: Long = 0,
    val shuffleSize: Long = 0,
    val positionMs: Long = 0,
    val upNextAnchor: Long = 0,
)

data class ArtworkSeed(
    val cacheKey: String,
    val primary: Int,
    val secondary: Int?,
    val nameBusy: Boolean? = null,
    val sourceId: Long = 0,
    val storedAt: Long = 0,
)

private const val LIST_SEPARATOR = "\u001F"

object ArtistRefsCodec {
    fun encode(refs: List<ArtistRef>): String =
        buildString {
            refs.forEach { ref ->
                append(ref.id.length).append(':').append(ref.id)
                append(ref.name.length).append(':').append(ref.name)
            }
        }

    fun decode(value: String): List<ArtistRef> {
        val refs = mutableListOf<ArtistRef>()
        var index = 0
        while (index < value.length) {
            val idLengthEnd = value.indexOf(':', index)
            if (idLengthEnd < 0) return refs
            val idLength = value.substring(index, idLengthEnd).toIntOrNull() ?: return refs
            val idStart = idLengthEnd + 1
            val idEnd = idStart + idLength
            if (idLength < 0 || idEnd > value.length) return refs
            val nameLengthEnd = value.indexOf(':', idEnd)
            if (nameLengthEnd < 0) return refs
            val nameLength = value.substring(idEnd, nameLengthEnd).toIntOrNull() ?: return refs
            val nameStart = nameLengthEnd + 1
            val nameEnd = nameStart + nameLength
            if (nameLength < 0 || nameEnd > value.length) return refs
            refs += ArtistRef(value.substring(idStart, idEnd), value.substring(nameStart, nameEnd))
            index = nameEnd
        }
        return refs
    }
}

object StringListCodec {
    fun encode(values: List<String>): String = values.joinToString(LIST_SEPARATOR)
    fun decode(value: String): List<String> = if (value.isEmpty()) emptyList() else value.split(LIST_SEPARATOR)
}
