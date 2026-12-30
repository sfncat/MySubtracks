package com.subtracks.data.prefs

enum class ReplayGainMode { Off, Track, Album, Auto }

enum class SortNameMode { SortName, Name, NonLatin }

enum class SyncMode { Off, WifiOnly, Always }

enum class SongTapBehavior { InOrder, KeepShuffle, Shuffle }

data class StreamQuality(
    val maxBitrate: Int = 0,
    val format: String? = null,
) {
    val transcodes: Boolean get() = maxBitrate > 0 || !format.isNullOrEmpty()
}

const val DEFAULT_SYNC_INTERVAL_MINUTES = 24 * 60
const val DEFAULT_SYNC_CONCURRENCY = 4
const val MIN_REPLAY_GAIN_PREAMP_DB = -15f
const val MAX_REPLAY_GAIN_PREAMP_DB = 15f

data class AppPreferences(
    val activeSourceId: Long? = null,
    val offlineMode: Boolean = false,
    val scrobbling: Boolean = true,
    val syncIntervalMinutes: Int = DEFAULT_SYNC_INTERVAL_MINUTES,
    val replayGainMode: ReplayGainMode = ReplayGainMode.Auto,
    val replayGainPreampDb: Float = 0f,
    val wifiQuality: StreamQuality = StreamQuality(),
    val mobileQuality: StreamQuality = StreamQuality(maxBitrate = 192, format = "mp3"),
    val downloadQuality: StreamQuality = StreamQuality(),
    val downloadOverMetered: Boolean = false,
    val syncConcurrency: Int = DEFAULT_SYNC_CONCURRENCY,
    val syncMode: SyncMode = SyncMode.WifiOnly,
    val sortNameMode: SortNameMode = SortNameMode.Name,
    val songTapBehavior: SongTapBehavior = SongTapBehavior.InOrder,
    val keepScreenOn: Boolean = false,
    val verboseLogging: Boolean = false,
)
