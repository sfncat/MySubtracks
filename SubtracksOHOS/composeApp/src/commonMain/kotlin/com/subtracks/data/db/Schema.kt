package com.subtracks.data.db

/**
 * Core SQLite DDL for the MVP local mirror, aligned with the pure Kotlin entities in data/model.
 * The full schema (all indices, COLLATE NOCASE, FTS5 trigram triggers and migration chain) lives
 * in MySubtracks/app/src/main/kotlin/com/subtracks/data/db/{SubtracksDatabase,Migrations}.kt
 * and its exported schemas; port those statements verbatim to @ohos.data.sqlite before shipping.
 */
object Schema {
    const val VERSION = 1

    val CREATE_STATEMENTS: List<String> =
        listOf(
            """
            CREATE TABLE IF NOT EXISTS sources (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                address TEXT NOT NULL,
                isActive INTEGER NOT NULL DEFAULT 0,
                createdAt INTEGER NOT NULL,
                creditsStale INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS subsonic_sources (
                sourceId INTEGER PRIMARY KEY NOT NULL,
                username TEXT NOT NULL,
                password TEXT NOT NULL,
                useTokenAuth INTEGER NOT NULL DEFAULT 1,
                FOREIGN KEY(sourceId) REFERENCES sources(id) ON DELETE CASCADE
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS artists (
                sourceId INTEGER NOT NULL,
                id TEXT NOT NULL,
                name TEXT NOT NULL COLLATE NOCASE,
                albumCount INTEGER NOT NULL,
                starred INTEGER,
                coverArt TEXT,
                artistImageUrl TEXT,
                playCount INTEGER NOT NULL DEFAULT 0,
                played INTEGER,
                songCount INTEGER NOT NULL DEFAULT 0,
                sortName TEXT NOT NULL DEFAULT '' COLLATE NOCASE,
                PRIMARY KEY(sourceId, id),
                FOREIGN KEY(sourceId) REFERENCES sources(id) ON DELETE CASCADE
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS albums (
                sourceId INTEGER NOT NULL,
                id TEXT NOT NULL,
                artistId TEXT,
                name TEXT NOT NULL COLLATE NOCASE,
                albumArtist TEXT COLLATE NOCASE,
                created INTEGER NOT NULL,
                coverArt TEXT,
                genre TEXT,
                year INTEGER,
                starred INTEGER,
                songCount INTEGER NOT NULL,
                playCount INTEGER NOT NULL DEFAULT 0,
                played INTEGER,
                sortName TEXT NOT NULL DEFAULT '' COLLATE NOCASE,
                albumArtistSort TEXT NOT NULL DEFAULT '' COLLATE NOCASE,
                PRIMARY KEY(sourceId, id),
                FOREIGN KEY(sourceId) REFERENCES sources(id) ON DELETE CASCADE
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS songs (
                sourceId INTEGER NOT NULL,
                id TEXT NOT NULL,
                albumId TEXT,
                artistId TEXT,
                title TEXT NOT NULL COLLATE NOCASE,
                album TEXT,
                artist TEXT COLLATE NOCASE,
                duration INTEGER,
                track INTEGER,
                disc INTEGER,
                starred INTEGER,
                created INTEGER NOT NULL DEFAULT 0,
                playCount INTEGER NOT NULL DEFAULT 0,
                played INTEGER,
                trackGain REAL,
                albumGain REAL,
                trackPeak REAL,
                albumPeak REAL,
                sortName TEXT NOT NULL DEFAULT '' COLLATE NOCASE,
                artistSort TEXT NOT NULL DEFAULT '' COLLATE NOCASE,
                PRIMARY KEY(sourceId, id),
                FOREIGN KEY(sourceId) REFERENCES sources(id) ON DELETE CASCADE
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS playlists (
                sourceId INTEGER NOT NULL,
                id TEXT NOT NULL,
                name TEXT NOT NULL COLLATE NOCASE,
                comment TEXT,
                coverArt TEXT,
                songCount INTEGER NOT NULL,
                created INTEGER NOT NULL,
                changed INTEGER NOT NULL DEFAULT 0,
                duration INTEGER NOT NULL DEFAULT 0,
                owner TEXT,
                shared INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(sourceId, id),
                FOREIGN KEY(sourceId) REFERENCES sources(id) ON DELETE CASCADE
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS playlist_songs (
                sourceId INTEGER NOT NULL,
                playlistId TEXT NOT NULL,
                songId TEXT NOT NULL,
                position INTEGER NOT NULL,
                PRIMARY KEY(sourceId, playlistId, position),
                FOREIGN KEY(sourceId) REFERENCES sources(id) ON DELETE CASCADE
            )
            """.trimIndent(),
            // FTS5 trigram external-content tables: >=3 chars search by trigram, <=2 by instr(lower(...)).
            """
            CREATE VIRTUAL TABLE IF NOT EXISTS album_search USING fts5(
                name, albumArtist, sortName, albumArtistSort,
                content='albums', content_rowid='rowid', tokenize='trigram'
            )
            """.trimIndent(),
            """
            CREATE VIRTUAL TABLE IF NOT EXISTS artist_search USING fts5(
                name, sortName,
                content='artists', content_rowid='rowid', tokenize='trigram'
            )
            """.trimIndent(),
            """
            CREATE VIRTUAL TABLE IF NOT EXISTS playlist_search USING fts5(
                name,
                content='playlists', content_rowid='rowid', tokenize='trigram'
            )
            """.trimIndent(),
            """
            CREATE VIRTUAL TABLE IF NOT EXISTS song_search USING fts5(
                title, artist, sortName, artistSort,
                content='songs', content_rowid='rowid', tokenize='trigram'
            )
            """.trimIndent(),
        )
}
