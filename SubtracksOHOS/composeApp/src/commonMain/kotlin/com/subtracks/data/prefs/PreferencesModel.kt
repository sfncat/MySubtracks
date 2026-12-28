package com.subtracks.data.prefs

enum class ReplayGainMode { Off, Track, Album, Auto }

data class StreamQuality(
    val maxBitrate: Int = 0,
    val format: String? = null,
) {
    val transcodes: Boolean get() = maxBitrate > 0 || !format.isNullOrEmpty()
}

const val DEFAULT_SYNC_INTERVAL_MINUTES = 24 * 60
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
    val mobileQuality: StreamQuality = StreamQuality(),
)
