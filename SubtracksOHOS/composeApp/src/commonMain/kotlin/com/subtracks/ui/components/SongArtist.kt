package com.subtracks.ui.components

import com.subtracks.data.model.ArtistRef
import com.subtracks.data.model.Song

private const val ARTIST_SEPARATOR = " \u00B7 "

fun Song.artistSubtitle(): String? = artistSubtitle(artist, artists)

fun Song.artistNames(): List<String> = artistNames(artist, artists)

fun artistNames(
    artist: String?,
    artists: List<ArtistRef>,
): List<String> {
    val names = artists.map { it.name }.filter { it.isNotBlank() }.distinct()
    return names.ifEmpty { listOfNotNull(artist?.takeIf { it.isNotBlank() }) }
}

fun artistSubtitle(
    artist: String?,
    artists: List<ArtistRef>,
): String? {
    val names = artistNames(artist, artists)
    if (names.isEmpty()) return null
    val primary = artist?.takeIf { it in names }
    return buildList {
        primary?.let(::add)
        addAll(names.filterNot { it == primary })
    }.joinToString(ARTIST_SEPARATOR)
}

fun formatTrackTime(seconds: Long?): String {
    if (seconds == null || seconds < 0) return ""
    val totalSeconds = seconds
    val minutes = totalSeconds / 60
    val secs = totalSeconds % 60
    return if (minutes >= 60) {
        val hours = minutes / 60
        val mins = minutes % 60
        "$hours:${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
    } else {
        "$minutes:${secs.toString().padStart(2, '0')}"
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    return formatTrackTime(totalSeconds)
}
