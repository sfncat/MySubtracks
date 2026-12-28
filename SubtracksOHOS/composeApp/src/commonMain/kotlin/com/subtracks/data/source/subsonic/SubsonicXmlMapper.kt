package com.subtracks.data.source.subsonic

import com.subtracks.data.model.Album
import com.subtracks.data.model.Artist
import com.subtracks.data.model.ArtistRef
import com.subtracks.data.model.Playlist
import com.subtracks.data.model.PlaylistSong
import com.subtracks.data.model.Song
import com.subtracks.platform.XmlAttrs

internal fun XmlAttrs.dateAttr(name: String): Long? = attr(name).takeIf { it.isNotEmpty() }?.let(IsoDate::parse)

/** Direct port of MySubtracks' SubsonicXml entity mapping; only SAX Attributes -> XmlAttrs changed. */
object SubsonicXmlMapper {
    fun artist(
        sourceId: Long,
        attrs: XmlAttrs,
    ): Artist =
        Artist(
            sourceId = sourceId,
            id = attrs.attr("id"),
            name = attrs.attr("name"),
            albumCount = attrs.longAttr("albumCount") ?: 0L,
            starred = attrs.dateAttr("starred"),
            coverArt = attrs.attr("coverArt").ifEmpty { null },
            artistImageUrl = attrs.attr("artistImageUrl").ifEmpty { null },
            sortName = attrs.attr("sortName").takeIf { it.isNotBlank() } ?: attrs.attr("name"),
        )

    fun albumDraft(
        sourceId: Long,
        attrs: XmlAttrs,
    ): AlbumDraft =
        AlbumDraft(
            sourceId = sourceId,
            id = attrs.attr("id"),
            artistId = attrs.attr("artistId").ifEmpty { null },
            name = attrs.attr("name"),
            albumArtist = attrs.attr("artist").ifEmpty { null },
            displayArtist = attrs.attr("displayArtist").ifEmpty { null },
            sortName = attrs.attr("sortName").ifEmpty { null },
            created = attrs.dateAttr("created") ?: 0L,
            coverArt = attrs.attr("coverArt").ifEmpty { null },
            genre = attrs.attr("genre").ifEmpty { null },
            year = attrs.longAttr("year"),
            starred = attrs.dateAttr("starred"),
            songCount = attrs.longAttr("songCount") ?: 0L,
        )

    fun song(
        sourceId: Long,
        attrs: XmlAttrs,
    ): Song = songDraft(sourceId, attrs).toSong()

    fun songDraft(
        sourceId: Long,
        attrs: XmlAttrs,
    ): SongDraft =
        SongDraft(
            sourceId = sourceId,
            id = attrs.attr("id"),
            albumId = attrs.attr("albumId").ifEmpty { null },
            artistId = attrs.attr("artistId").ifEmpty { null },
            title = attrs.attr("title"),
            album = attrs.attr("album").ifEmpty { null },
            artist = attrs.attr("artist").ifEmpty { null },
            displayArtist = attrs.attr("displayArtist").ifEmpty { null },
            sortName = attrs.attr("sortName").ifEmpty { null },
            duration = attrs.longAttr("duration"),
            track = attrs.longAttr("track"),
            disc = attrs.longAttr("discNumber"),
            starred = attrs.dateAttr("starred"),
            genre = attrs.attr("genre").ifEmpty { null },
            created = attrs.dateAttr("created") ?: 0L,
            playCount = attrs.longAttr("playCount") ?: 0L,
            played = attrs.dateAttr("played"),
        )

    fun songChild(
        entity: SongDraft,
        name: String,
        attrs: XmlAttrs,
        level: Int,
    ) {
        when (name) {
            "genres" -> if (level == 1) entity.addGenre(attrs)
            "replayGain" -> if (level == 1) entity.addReplayGain(attrs)
            "artists" -> if (level == 1) entity.addArtists(attrs)
            "albumArtists" -> entity.clearNestedArtists()
            "artist" -> if (level == 2) entity.addNestedArtist(attrs)
            else -> if (level == 1) entity.clearNestedArtists()
        }
    }

    fun albumChild(
        entity: AlbumDraft,
        name: String,
        attrs: XmlAttrs,
        level: Int,
    ) {
        when (name) {
            "discTitles" -> if (level == 1) entity.addDiscTitle(attrs)
            "artists" -> if (level == 1) entity.addArtists(attrs)
            "artist" -> if (level == 2) entity.addNestedArtist(attrs)
            else -> if (level == 1) entity.clearArtists()
        }
    }

    fun playlist(
        sourceId: Long,
        attrs: XmlAttrs,
    ): Playlist =
        Playlist(
            sourceId = sourceId,
            id = attrs.attr("id"),
            name = attrs.attr("name"),
            comment = attrs.attr("comment").ifEmpty { null },
            coverArt = attrs.attr("coverArt").ifEmpty { null },
            songCount = attrs.longAttr("songCount") ?: 0L,
            created = attrs.dateAttr("created") ?: 0L,
            changed = attrs.dateAttr("changed") ?: 0L,
            duration = attrs.longAttr("duration") ?: 0L,
            owner = attrs.attr("owner").ifEmpty { null },
            shared = attrs.boolAttr("public"),
        )

    fun playlistSong(
        sourceId: Long,
        playlistId: String,
        position: Long,
        attrs: XmlAttrs,
    ): PlaylistSong =
        PlaylistSong(
            sourceId = sourceId,
            playlistId = playlistId,
            songId = attrs.attr("id"),
            position = position,
        )
}

class AlbumDraft(
    val sourceId: Long,
    var id: String = "",
    var artistId: String? = null,
    var name: String = "",
    var albumArtist: String? = null,
    var displayArtist: String? = null,
    var sortName: String? = null,
    var created: Long = 0L,
    var coverArt: String? = null,
    var genre: String? = null,
    var year: Long? = null,
    var starred: Long? = null,
    var songCount: Long = 0L,
    val discTitles: MutableMap<Long, String> = mutableMapOf(),
) {
    private val artists = mutableListOf<ArtistRef>()
    private var artistContainer = false

    fun addDiscTitle(attrs: XmlAttrs) {
        val disc = attrs.longAttr("disc") ?: return
        val title = attrs.attr("title").takeIf { it.isNotBlank() } ?: return
        discTitles[disc] = title
    }

    fun addArtists(attrs: XmlAttrs) {
        val ref = attrs.artistRef()
        if (ref == null) {
            artistContainer = true
        } else {
            artists += ref
            artistContainer = false
        }
    }

    fun addNestedArtist(attrs: XmlAttrs) {
        if (artistContainer) attrs.artistRef()?.let { artists += it }
    }

    fun clearArtists() {
        artistContainer = false
    }

    fun toAlbum(): Album {
        val refs = artistFallback(artists, artistId, albumArtist)
        return Album(
            sourceId = sourceId,
            id = id,
            artistId = artistId,
            name = name,
            albumArtist = displayName(albumArtist, displayArtist, refs),
            created = created,
            coverArt = coverArt,
            genre = genre,
            year = year,
            starred = starred,
            songCount = songCount,
            discTitles = discTitles.toMap(),
            artists = refs,
            sortName = sortName?.takeIf { it.isNotBlank() } ?: name,
        )
    }
}

class SongDraft(
    private val sourceId: Long,
    private val id: String = "",
    private val albumId: String? = null,
    private val artistId: String? = null,
    private val title: String = "",
    private val album: String? = null,
    private val artist: String? = null,
    private val displayArtist: String? = null,
    private val sortName: String? = null,
    private val duration: Long? = null,
    private val track: Long? = null,
    private val disc: Long? = null,
    private val starred: Long? = null,
    private val genre: String? = null,
    private val created: Long = 0L,
    private val playCount: Long = 0L,
    private val played: Long? = null,
    private var trackGain: Float? = null,
    private var albumGain: Float? = null,
    private var trackPeak: Float? = null,
    private var albumPeak: Float? = null,
    private val genres: MutableList<String> = mutableListOf(),
) {
    private val artists = mutableListOf<ArtistRef>()
    private var nestedArtists: MutableList<ArtistRef>? = null

    fun addGenre(attrs: XmlAttrs) {
        attrs
            .attr("name")
            .trim()
            .takeIf { it.isNotEmpty() }
            ?.let { genres += it }
    }

    fun addReplayGain(attrs: XmlAttrs) {
        attrs.floatAttr("trackGain")?.let { trackGain = it }
        attrs.floatAttr("albumGain")?.let { albumGain = it }
        attrs.floatAttr("trackPeak")?.let { trackPeak = it }
        attrs.floatAttr("albumPeak")?.let { albumPeak = it }
    }

    fun addArtists(attrs: XmlAttrs) {
        val ref = attrs.artistRef()
        if (ref == null) {
            nestedArtists = artists
        } else {
            artists += ref
            nestedArtists = null
        }
    }

    fun clearNestedArtists() {
        nestedArtists = null
    }

    fun addNestedArtist(attrs: XmlAttrs) {
        nestedArtists?.let { list -> attrs.artistRef()?.let { list += it } }
    }

    fun toSong(): Song {
        val refs = artistFallback(artists, artistId, artist)
        return Song(
            sourceId = sourceId,
            id = id,
            albumId = albumId,
            artistId = artistId,
            title = title,
            album = album,
            artist = displayName(artist, displayArtist, refs),
            duration = duration,
            track = track,
            disc = disc,
            starred = starred,
            genre = genre,
            created = created,
            playCount = playCount,
            played = played,
            trackGain = trackGain,
            albumGain = albumGain,
            trackPeak = trackPeak,
            albumPeak = albumPeak,
            genres = genres.toList(),
            artists = refs,
            sortName = sortName?.takeIf { it.isNotBlank() } ?: title,
        )
    }
}

private fun XmlAttrs.artistRef(): ArtistRef? {
    val id = attr("id")
    val name = attr("name")
    if (id.isEmpty() && name.isEmpty()) return null
    return ArtistRef(id, name)
}

private fun artistFallback(
    parsed: List<ArtistRef>,
    artistId: String?,
    name: String?,
): List<ArtistRef> {
    val refs = parsed.filter { it.id.isNotBlank() }.distinctBy { it.id }
    if (refs.isNotEmpty()) return refs
    if (artistId.isNullOrBlank()) return emptyList()
    return listOf(ArtistRef(artistId, name.orEmpty()))
}

private const val ARTIST_JOINER = " • "

private fun displayName(
    legacy: String?,
    openSubsonic: String?,
    refs: List<ArtistRef>,
): String? =
    legacy?.takeIf { it.isNotBlank() }
        ?: openSubsonic?.takeIf { it.isNotBlank() }
        ?: refs
            .map { it.name }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(ARTIST_JOINER)
            .takeIf { it.isNotEmpty() }

/** ISO-8601 parsing without java.time, covering Subsonic timestamps and date-only strings. */
internal object IsoDate {
    private val pattern = Regex(
        "^(\\d{4})-(\\d{2})-(\\d{2})(?:[Tt ](\\d{2}):(\\d{2})(?::(\\d{2}))?(?:\\.(\\d+))?)?(Z|[+-]\\d{2}:?\\d{2})?$",
        RegexOption.IGNORE_CASE,
    )

    fun parse(value: String): Long? {
        val match = pattern.matchEntire(value.trim()) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31) return null
        val hour = match.groupValues[4].ifEmpty { "0" }.toIntOrNull() ?: return null
        val minute = match.groupValues[5].ifEmpty { "0" }.toIntOrNull() ?: return null
        val second = match.groupValues[6].ifEmpty { "0" }.toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59 || second !in 0..59) return null

        val days = daysFromCivil(year, month, day)
        var epoch = days * 86400L + hour * 3600L + minute * 60L + second
        val zone = match.groupValues[8]
        if (zone.isNotEmpty() && !zone.equals("Z", ignoreCase = true)) {
            val sign = if (zone[0] == '+') 1 else -1
            val digits = zone.drop(1).replace(":", "")
            val offsetHours = digits.take(2).toIntOrNull() ?: return null
            val offsetMinutes = digits.drop(2).toIntOrNull() ?: return null
            epoch -= sign * (offsetHours * 3600L + offsetMinutes * 60L)
        }
        return epoch
    }

    private fun daysFromCivil(
        y: Int,
        m: Int,
        d: Int,
    ): Long {
        val year = if (m <= 2) y - 1 else y
        val era = (if (year >= 0) year else year - 399) / 400
        val yoe = year - era * 400
        val mp = (m + if (m > 2) -3 else 9).toLong()
        val doy = (153 * mp + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era.toLong() * 146097 + doe - 719468
    }
}
