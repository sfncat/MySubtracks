package com.subtracks.platform

import com.subtracks.data.db.Schema
import com.subtracks.data.model.Album
import com.subtracks.data.model.Artist
import com.subtracks.data.model.Playlist
import com.subtracks.data.model.PlaylistSong
import com.subtracks.data.model.Song

/**
 * HarmonyOS SQLite store backed by @ohos.data.relationalStore through the AKInterop bridge.
 * DDL comes from commonMain data/db/Schema.kt (single source of truth); writes are batched in
 * 500-row transactions and reads return typed column projections over the JSON FFI boundary.
 */
class OhosLibraryStore : LibraryStore {
    private var schemaReady = false

    private suspend fun ensureSchema() {
        if (schemaReady) return
        withOhosSqlite(
            action = { services, sink ->
                val statements =
                    Schema.CREATE_STATEMENTS.filterNot { it.contains("CREATE VIRTUAL TABLE") }
                        .map { mapOf("sql" to it, "args" to emptyList<Any?>()) }
                services.sqliteExecBatch(MiniJson.stringify(statements), sink)
            },
            decode = { null },
        )
        // FTS5 trigram tables are optional on devices whose RDB build lacks the tokenizer.
        // MVP search reads directly from the base tables; enable triggers once FTS5 is verified.
        for (ddl in Schema.CREATE_STATEMENTS.filter { it.contains("CREATE VIRTUAL TABLE") }) {
            runCatching {
                withOhosSqlite(
                    action = { services, sink ->
                        val payload = listOf(mapOf("sql" to ddl, "args" to emptyList<Any?>()))
                        services.sqliteExecBatch(MiniJson.stringify(payload), sink)
                    },
                    decode = { null },
                )
            }
        }
        schemaReady = true
    }

    override suspend fun replaceArtists(sourceId: Long, rows: List<Artist>) {
        replaceRows(
            sourceId = sourceId,
            table = ARTISTS,
            columns = ARTIST_COLUMNS,
            rows = rows,
            values = { row ->
                listOf(
                    sourceId, row.id, row.name, row.albumCount, row.starred,
                    row.coverArt, row.artistImageUrl, row.playCount, row.played, row.songCount, row.sortName,
                )
            },
        )
    }

    override suspend fun replaceAlbums(sourceId: Long, rows: List<Album>) {
        replaceRows(
            sourceId = sourceId,
            table = ALBUMS,
            columns = ALBUM_COLUMNS,
            rows = rows,
            values = { row ->
                listOf(
                    sourceId, row.id, row.artistId, row.name, row.albumArtist, row.created,
                    row.coverArt, row.genre, row.year, row.starred, row.songCount, row.playCount,
                    row.played, row.sortName, row.albumArtistSort,
                )
            },
        )
    }

    override suspend fun replaceSongs(sourceId: Long, rows: List<Song>) {
        replaceRows(
            sourceId = sourceId,
            table = SONGS,
            columns = SONG_COLUMNS,
            rows = rows,
            values = { row ->
                listOf(
                    sourceId, row.id, row.albumId, row.artistId, row.title, row.album, row.artist,
                    row.duration, row.track, row.disc, row.starred, row.created, row.playCount,
                    row.played, row.trackGain, row.albumGain, row.trackPeak, row.albumPeak,
                    row.sortName, row.artistSort,
                )
            },
        )
    }

    override suspend fun replacePlaylists(sourceId: Long, rows: List<Playlist>) {
        replaceRows(
            sourceId = sourceId,
            table = PLAYLISTS,
            columns = PLAYLIST_COLUMNS,
            rows = rows,
            values = { row ->
                listOf(
                    sourceId, row.id, row.name, row.comment, row.coverArt, row.songCount,
                    row.created, row.changed, row.duration, row.owner, if (row.shared) 1 else 0,
                )
            },
        )
    }

    override suspend fun replacePlaylistSongs(sourceId: Long, rows: List<PlaylistSong>) {
        replaceRows(
            sourceId = sourceId,
            table = PLAYLIST_SONGS,
            columns = PLAYLIST_SONG_COLUMNS,
            rows = rows,
            values = { row -> listOf(sourceId, row.playlistId, row.songId, row.position) },
        )
    }

    override suspend fun artists(sourceId: Long): List<Artist> {
        ensureSchema()
        return selectRows(table = ARTISTS, columns = ARTIST_COLUMNS, where = "sourceId = ?", args = listOf(sourceId)) { m ->
            Artist(
                sourceId = sourceId,
                id = MiniJson.str(m, "id").orEmpty(),
                name = MiniJson.str(m, "name").orEmpty(),
                albumCount = MiniJson.lng(m, "albumCount") ?: 0L,
                starred = MiniJson.lng(m, "starred"),
                coverArt = MiniJson.str(m, "coverArt"),
                artistImageUrl = MiniJson.str(m, "artistImageUrl"),
                playCount = MiniJson.lng(m, "playCount") ?: 0L,
                played = MiniJson.lng(m, "played"),
                songCount = MiniJson.lng(m, "songCount") ?: 0L,
                sortName = MiniJson.str(m, "sortName").orEmpty(),
            )
        }
    }

    override suspend fun albums(sourceId: Long): List<Album> {
        ensureSchema()
        return selectRows(table = ALBUMS, columns = ALBUM_COLUMNS, where = "sourceId = ?", args = listOf(sourceId)) { m ->
            val albumArtist = MiniJson.str(m, "albumArtist")
            Album(
                sourceId = sourceId,
                id = MiniJson.str(m, "id").orEmpty(),
                artistId = MiniJson.str(m, "artistId"),
                name = MiniJson.str(m, "name").orEmpty(),
                albumArtist = albumArtist,
                created = MiniJson.lng(m, "created") ?: 0L,
                coverArt = MiniJson.str(m, "coverArt"),
                genre = MiniJson.str(m, "genre"),
                year = MiniJson.lng(m, "year"),
                starred = MiniJson.lng(m, "starred"),
                songCount = MiniJson.lng(m, "songCount") ?: 0L,
                playCount = MiniJson.lng(m, "playCount") ?: 0L,
                played = MiniJson.lng(m, "played"),
                sortName = MiniJson.str(m, "sortName").orEmpty(),
                albumArtistSort = MiniJson.str(m, "albumArtistSort") ?: albumArtist.orEmpty(),
            )
        }
    }

    override suspend fun songs(sourceId: Long): List<Song> {
        ensureSchema()
        return selectRows(table = SONGS, columns = SONG_COLUMNS, where = "sourceId = ?", args = listOf(sourceId)) { m ->
            decodeSong(sourceId, m)
        }
    }

    override suspend fun albumSongs(sourceId: Long, albumId: String): List<Song> {
        ensureSchema()
        return selectRows(
            table = SONGS,
            columns = SONG_COLUMNS,
            where = "sourceId = ? AND albumId = ?",
            args = listOf(sourceId, albumId),
        ) { m -> decodeSong(sourceId, m) }.sortedWith(
            compareBy<Song>({ it.disc ?: 0L }, { it.track ?: Long.MAX_VALUE }, { it.title }),
        )
    }

    private fun decodeSong(sourceId: Long, m: Map<String, Any?>): Song {
        val artist = MiniJson.str(m, "artist")
        return Song(
            sourceId = sourceId,
            id = MiniJson.str(m, "id").orEmpty(),
            albumId = MiniJson.str(m, "albumId"),
            artistId = MiniJson.str(m, "artistId"),
            title = MiniJson.str(m, "title").orEmpty(),
            album = MiniJson.str(m, "album"),
            artist = artist,
            duration = MiniJson.lng(m, "duration"),
            track = MiniJson.lng(m, "track"),
            disc = MiniJson.lng(m, "disc"),
            starred = MiniJson.lng(m, "starred"),
            created = MiniJson.lng(m, "created") ?: 0L,
            playCount = MiniJson.lng(m, "playCount") ?: 0L,
            played = MiniJson.lng(m, "played"),
            trackGain = MiniJson.flt(m, "trackGain"),
            albumGain = MiniJson.flt(m, "albumGain"),
            trackPeak = MiniJson.flt(m, "trackPeak"),
            albumPeak = MiniJson.flt(m, "albumPeak"),
            sortName = MiniJson.str(m, "sortName").orEmpty(),
            artistSort = MiniJson.str(m, "artistSort") ?: artist.orEmpty(),
        )
    }

    override suspend fun playlists(sourceId: Long): List<Playlist> {
        ensureSchema()
        return selectRows(table = PLAYLISTS, columns = PLAYLIST_COLUMNS, where = "sourceId = ?", args = listOf(sourceId)) { m ->
            Playlist(
                sourceId = sourceId,
                id = MiniJson.str(m, "id").orEmpty(),
                name = MiniJson.str(m, "name").orEmpty(),
                comment = MiniJson.str(m, "comment"),
                coverArt = MiniJson.str(m, "coverArt"),
                songCount = MiniJson.lng(m, "songCount") ?: 0L,
                created = MiniJson.lng(m, "created") ?: 0L,
                changed = MiniJson.lng(m, "changed") ?: 0L,
                duration = MiniJson.lng(m, "duration") ?: 0L,
                owner = MiniJson.str(m, "owner"),
                shared = MiniJson.bool(m, "shared") == true,
            )
        }
    }

    override suspend fun playlistSongs(sourceId: Long, playlistId: String): List<Song> {
        ensureSchema()
        val sql =
            "SELECT ${SONG_COLUMNS.joinToString(", ") { "s.${it.name}" }}" +
                " FROM playlist_songs ps INNER JOIN songs s" +
                " ON s.sourceId = ps.sourceId AND s.id = ps.songId" +
                " WHERE ps.sourceId = ? AND ps.playlistId = ? ORDER BY ps.position ASC"
        return selectRowsRaw(
            sql = sql,
            args = listOf(sourceId, playlistId),
            columns = SONG_COLUMNS,
        ) { m -> decodeSong(sourceId, m) }
    }

    override suspend fun setSongStar(
        sourceId: Long,
        songId: String,
        starred: Long?,
    ) {
        ensureSchema()
        executeBatch(
            listOf(Statement("UPDATE $SONGS SET starred = ? WHERE sourceId = ? AND id = ?", listOf(starred, sourceId, songId))),
        )
    }

    override suspend fun setAlbumStar(
        sourceId: Long,
        albumId: String,
        starred: Long?,
    ) {
        ensureSchema()
        executeBatch(
            listOf(Statement("UPDATE $ALBUMS SET starred = ? WHERE sourceId = ? AND id = ?", listOf(starred, sourceId, albumId))),
        )
    }

    override suspend fun setArtistStar(
        sourceId: Long,
        artistId: String,
        starred: Long?,
    ) {
        ensureSchema()
        executeBatch(
            listOf(Statement("UPDATE $ARTISTS SET starred = ? WHERE sourceId = ? AND id = ?", listOf(starred, sourceId, artistId))),
        )
    }

    private suspend fun <T> replaceRows(
        sourceId: Long,
        table: String,
        columns: List<Column>,
        rows: List<T>,
        values: (T) -> List<Any?>,
    ) {
        ensureSchema()
        val placeholders = columns.joinToString(", ") { "?" }
        val header =
            listOf(
                Statement("INSERT OR IGNORE INTO sources (id, name, address, createdAt) VALUES (?, ?, ?, ?)", listOf(sourceId, "", "", 0L)),
                Statement("DELETE FROM $table WHERE sourceId = ?", listOf(sourceId)),
            )
        if (rows.isEmpty()) {
            executeBatch(header)
            return
        }
        val insertSql = "INSERT OR REPLACE INTO $table (${columns.joinToString(", ") { it.name }}) VALUES ($placeholders)"
        executeBatch(header)
        val pending = ArrayList<Statement>()
        var pendingChars = 0
        for (row in rows) {
            val statement = Statement(insertSql, values(row))
            val statementChars = statement.sql.length + MiniJson.stringify(statement.args).length + 64
            if (pending.isNotEmpty() && pendingChars + statementChars > MAX_PAYLOAD_CHARS) {
                executeBatch(pending)
                pending.clear()
                pendingChars = 0
            }
            pending += statement
            pendingChars += statementChars
        }
        if (pending.isNotEmpty()) executeBatch(pending)
    }

    private suspend fun executeBatch(statements: List<Statement>) {
        val payload = statements.map { mapOf("sql" to it.sql, "args" to it.args) }
        withOhosSqlite(
            action = { services, sink -> execSqliteBatch(services, MiniJson.stringify(payload), sink) },
            decode = { null },
        )
    }

    private suspend fun <T> selectRows(
        table: String,
        columns: List<Column>,
        where: String,
        args: List<Any?>,
        decode: (Map<String, Any?>) -> T,
    ): List<T> {
        val sql = "SELECT ${columns.joinToString(", ") { it.name }} FROM $table WHERE $where"
        return selectRowsRaw(sql, args, columns, decode)
    }

    private suspend fun <T> selectRowsRaw(
        sql: String,
        args: List<Any?>,
        columns: List<Column>,
        decode: (Map<String, Any?>) -> T,
    ): List<T> =
        withOhosSqlite(
            action = { services, sink ->
                val columnPayload = columns.map { mapOf("name" to it.name, "type" to it.type) }
                services.sqliteQuery(sql, MiniJson.stringify(args), MiniJson.stringify(columnPayload), sink)
            },
            decode = { json ->
                if (json.isNullOrBlank()) {
                    emptyList()
                } else {
                    val parsed = MiniJson.parse(json)
                    MiniJson.asList(parsed).mapNotNull { item -> MiniJson.asMap(item)?.let(decode) }
                }
            },
        )

    private data class Column(
        val name: String,
        val type: String,
    )

    private data class Statement(
        val sql: String,
        val args: List<Any?> = emptyList(),
    )

    companion object {
        private const val MAX_PAYLOAD_CHARS = 64_000

        private val ARTISTS = "artists"
        private val ALBUMS = "albums"
        private val SONGS = "songs"
        private val PLAYLISTS = "playlists"
        private val PLAYLIST_SONGS = "playlist_songs"

        private val ARTIST_COLUMNS =
            listOf(
                Column("sourceId", "int"), Column("id", "text"), Column("name", "text"),
                Column("albumCount", "int"), Column("starred", "int"), Column("coverArt", "text"),
                Column("artistImageUrl", "text"), Column("playCount", "int"), Column("played", "int"),
                Column("songCount", "int"), Column("sortName", "text"),
            )

        private val ALBUM_COLUMNS =
            listOf(
                Column("sourceId", "int"), Column("id", "text"), Column("artistId", "text"),
                Column("name", "text"), Column("albumArtist", "text"), Column("created", "int"),
                Column("coverArt", "text"), Column("genre", "text"), Column("year", "int"),
                Column("starred", "int"), Column("songCount", "int"), Column("playCount", "int"),
                Column("played", "int"), Column("sortName", "text"), Column("albumArtistSort", "text"),
            )

        private val SONG_COLUMNS =
            listOf(
                Column("sourceId", "int"), Column("id", "text"), Column("albumId", "text"),
                Column("artistId", "text"), Column("title", "text"), Column("album", "text"),
                Column("artist", "text"), Column("duration", "int"), Column("track", "int"),
                Column("disc", "int"), Column("starred", "int"), Column("created", "int"),
                Column("playCount", "int"), Column("played", "int"), Column("trackGain", "real"),
                Column("albumGain", "real"), Column("trackPeak", "real"), Column("albumPeak", "real"),
                Column("sortName", "text"), Column("artistSort", "text"),
            )

        private val PLAYLIST_COLUMNS =
            listOf(
                Column("sourceId", "int"), Column("id", "text"), Column("name", "text"),
                Column("comment", "text"), Column("coverArt", "text"), Column("songCount", "int"),
                Column("created", "int"), Column("changed", "int"), Column("duration", "int"),
                Column("owner", "text"), Column("shared", "bool"),
            )

        private val PLAYLIST_SONG_COLUMNS =
            listOf(
                Column("sourceId", "int"), Column("playlistId", "text"),
                Column("songId", "text"), Column("position", "int"),
            )
    }
}
