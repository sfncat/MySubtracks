package com.subtracks.data.repo

import com.subtracks.data.model.Source
import com.subtracks.data.model.SubsonicCredentials
import com.subtracks.data.model.SubsonicConfig
import com.subtracks.data.prefs.AppPreferences
import com.subtracks.data.prefs.DEFAULT_SYNC_CONCURRENCY
import com.subtracks.data.prefs.MAX_REPLAY_GAIN_PREAMP_DB
import com.subtracks.data.prefs.MIN_REPLAY_GAIN_PREAMP_DB
import com.subtracks.data.prefs.ReplayGainMode
import com.subtracks.data.prefs.SongTapBehavior
import com.subtracks.data.prefs.SortNameMode
import com.subtracks.data.prefs.StreamQuality
import com.subtracks.data.prefs.SyncMode
import com.subtracks.data.source.subsonic.SubsonicClient
import com.subtracks.data.source.subsonic.SubsonicSource
import com.subtracks.data.source.subsonic.SubsonicXml
import com.subtracks.platform.HttpTransport
import com.subtracks.platform.KeyValueStore
import com.subtracks.platform.XmlParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages configured servers and builds the active SubsonicSource with freshly salted URLs.
 *
 * Preferences are loaded once via [initialize] into an in-memory snapshot so synchronous reads
 * (activeConfig, StateFlow collectors) never block the ArkTS thread; every mutation is written
 * through to [KeyValueStore] and only then applied to the snapshot.
 */
class SourceRepository(
    private val prefs: KeyValueStore,
    private val http: HttpTransport,
    private val xmlParser: XmlParser,
) {
    private var cached: Map<String, Any?> = emptyMap()

    private val _sources = MutableStateFlow<List<Source>>(emptyList())
    val sources: StateFlow<List<Source>> = _sources.asStateFlow()

    private val _preferences = MutableStateFlow(AppPreferences())
    val preferences: StateFlow<AppPreferences> = _preferences.asStateFlow()

    /** Call once before rendering the UI so persisted servers/settings are available. */
    suspend fun initialize() {
        cached = prefs.loadAll()
        _sources.value = loadSources()
        _preferences.value = loadPreferences()
    }

    fun activeConfig(): SubsonicConfig? {
        val source = _sources.value.firstOrNull { it.isActive } ?: return null
        val credentials = loadCredentials(source.id) ?: return null
        return SubsonicConfig(
            id = source.id,
            name = source.name,
            address = source.address,
            username = credentials.username,
            password = credentials.password,
            useTokenAuth = credentials.useTokenAuth,
        )
    }

    suspend fun addServer(
        name: String,
        address: String,
        username: String,
        password: String,
        useTokenAuth: Boolean = true,
    ): SubsonicConfig {
        val id = (_sources.value.maxOfOrNull { it.id } ?: 0L) + 1L
        val normalizedAddress = normalizeServerAddress(address)
        val source =
            Source(
                id = id,
                name = name.trim().ifBlank { normalizedAddress },
                address = normalizedAddress,
                isActive = true,
                createdAt = currentEpochSeconds(),
            )
        val updated = _sources.value.map { it.copy(isActive = false) } + source
        put("sources_json", encodeSourcesJson(updated))
        saveCredentials(id, SubsonicCredentials(id, username.trim(), password, useTokenAuth))
        _sources.value = updated
        _preferences.value = _preferences.value.copy(activeSourceId = id)
        return activeConfig()!!
    }

    suspend fun sourceConfigOnce(id: Long): SubsonicConfig? {
        val source = _sources.value.firstOrNull { it.id == id } ?: return null
        val credentials = loadCredentials(id) ?: return null
        return SubsonicConfig(
            id = source.id,
            name = source.name,
            address = source.address,
            username = credentials.username,
            password = credentials.password,
            useTokenAuth = credentials.useTokenAuth,
        )
    }

    suspend fun updateServer(
        id: Long,
        name: String,
        address: String,
        username: String,
        password: String,
        useTokenAuth: Boolean,
    ) {
        val existing = _sources.value.firstOrNull { it.id == id } ?: return
        val updatedSource = existing.copy(
            name = name.trim().ifBlank { normalizeServerAddress(address) },
            address = normalizeServerAddress(address),
        )
        val updated = _sources.value.map { if (it.id == id) updatedSource else it }
        put("sources_json", encodeSourcesJson(updated))
        saveCredentials(id, SubsonicCredentials(id, username.trim(), password, useTokenAuth))
        _sources.value = updated
    }

    suspend fun deleteSource(id: Long): Boolean {
        val source = _sources.value.firstOrNull { it.id == id } ?: return true
        if (source.isActive) return false
        val updated = _sources.value.filterNot { it.id == id }
        put("sources_json", encodeSourcesJson(updated))
        remove("subsonic_${id}_username")
        remove("subsonic_${id}_password")
        remove("subsonic_${id}_token_auth")
        _sources.value = updated
        return true
    }

    suspend fun artistBiography(
        sourceId: Long,
        artistId: String,
    ): String? {
        val config = sourceConfigOnce(sourceId) ?: return null
        if (_preferences.value.offlineMode) return null
        val (source, _) = buildSource(config)
        return runCatching { source.artistBiography(artistId) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    suspend fun setStar(
        sourceId: Long,
        type: com.subtracks.data.source.StarType,
        id: String,
        starred: Boolean,
    ) {
        val config = sourceConfigOnce(sourceId) ?: return
        val (source, _) = buildSource(config)
        source.setStar(type, id, starred)
    }

    suspend fun ping(
        address: String,
        username: String,
        password: String,
        useTokenAuth: Boolean,
    ): Result<Boolean> {
        if (_preferences.value.offlineMode) {
            return Result.failure(IllegalStateException("Offline mode is on"))
        }
        var fellBack = false
        return runCatching {
            val client =
                SubsonicClient(
                    baseUrl = normalizeServerAddress(address),
                    username = username.trim(),
                    password = password,
                    useTokenAuth = useTokenAuth,
                    http = http,
                    onTokenAuthUnsupported = { fellBack = true },
                )
            client.check("ping")
            fellBack
        }
    }

    suspend fun setActive(sourceId: Long) {
        val updated = _sources.value.map { it.copy(isActive = it.id == sourceId) }
        put("sources_json", encodeSourcesJson(updated))
        _sources.value = updated
        _preferences.value = _preferences.value.copy(activeSourceId = sourceId)
    }

    suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        val next = transform(_preferences.value)
        put("offline_mode", next.offlineMode)
        put("scrobbling", next.scrobbling)
        put("sync_interval_minutes", next.syncIntervalMinutes.coerceAtLeast(1))
        put("replay_gain_mode", next.replayGainMode.name)
        put("replay_gain_preamp_db", sanitizePreamp(next.replayGainPreampDb))
        put("stream_quality_wifi", encodeQuality(next.wifiQuality))
        put("stream_quality_mobile", encodeQuality(next.mobileQuality))
        put("download_quality", encodeQuality(next.downloadQuality))
        put("download_over_metered", next.downloadOverMetered)
        put("sync_concurrency", next.syncConcurrency.coerceAtLeast(1))
        put("sync_mode", next.syncMode.name)
        put("sort_name_mode", next.sortNameMode.name)
        put("song_tap_behavior", next.songTapBehavior.name)
        put("keep_screen_on", next.keepScreenOn)
        put("verbose_logging", next.verboseLogging)
        _preferences.value = next
    }

    fun buildSource(config: SubsonicConfig): Pair<SubsonicSource, SubsonicXml> {
        val client =
            SubsonicClient(
                baseUrl = config.address,
                username = config.username,
                password = config.password,
                useTokenAuth = config.useTokenAuth,
                http = http,
                onTokenAuthUnsupported = {
                    val stored = loadCredentials(config.id)
                    if (stored != null) saveCredentials(config.id, stored.copy(useTokenAuth = false))
                },
            )
        val xml = SubsonicXml(xmlParser)
        val quality = effectiveQuality()
        val source =
            SubsonicSource(
                id = config.id,
                client = client,
                xml = xml,
                maxBitrate = quality.maxBitrate,
                streamFormat = quality.format,
            )
        return source to xml
    }

    fun effectiveQuality() =
        if (isMeteredNetwork()) _preferences.value.mobileQuality else _preferences.value.wifiQuality

    fun isMeteredNetwork(): Boolean = false // TODO(ohos): @ohos.net.connection / NetworkMonitor

    private fun stringAt(key: String): String? = cached[key] as? String

    private fun boolAt(
        key: String,
        default: Boolean,
    ): Boolean =
        when (val v = cached[key]) {
            is Boolean -> v
            is Number -> v.toDouble() != 0.0
            is String -> v == "true" || v == "1"
            else -> default
        }

    private fun intAt(
        key: String,
        default: Int,
    ): Int =
        when (val v = cached[key]) {
            is Number -> v.toInt()
            is String -> v.toIntOrNull() ?: default
            else -> default
        }

    private suspend fun put(
        key: String,
        value: Any?,
    ) {
        prefs.put(key, value)
        cached = cached + (key to value)
    }

    private suspend fun remove(key: String) {
        prefs.remove(key)
        cached = cached - key
    }

    private fun loadSources(): List<Source> {
        val raw = stringAt("sources_json") ?: return emptyList()
        return parseSourcesJson(raw)
    }

    private fun loadCredentials(sourceId: Long): SubsonicCredentials? {
        val username = stringAt("subsonic_${sourceId}_username") ?: return null
        val password = stringAt("subsonic_${sourceId}_password") ?: return null
        return SubsonicCredentials(
            sourceId = sourceId,
            username = username,
            password = password,
            useTokenAuth = boolAt("subsonic_${sourceId}_token_auth", default = true),
        )
    }

    private suspend fun saveSource(
        source: Source,
        credentials: SubsonicCredentials?,
    ) {
        val merged =
            _sources.value.map { if (it.id == source.id) source else it }
                .let { if (it.any { s -> s.id == source.id }) it else it + source }
        put("sources_json", encodeSourcesJson(merged))
        if (credentials != null) saveCredentials(source.id, credentials)
    }

    private suspend fun saveCredentials(
        sourceId: Long,
        credentials: SubsonicCredentials,
    ) {
        put("subsonic_${sourceId}_username", credentials.username)
        put("subsonic_${sourceId}_password", credentials.password)
        put("subsonic_${sourceId}_token_auth", credentials.useTokenAuth)
    }

    private fun loadPreferences(): AppPreferences =
        AppPreferences(
            activeSourceId = _sources.value.firstOrNull { it.isActive }?.id,
            offlineMode = boolAt("offline_mode", default = false),
            scrobbling = boolAt("scrobbling", default = true),
            syncIntervalMinutes = intAt("sync_interval_minutes", AppPreferences().syncIntervalMinutes).coerceAtLeast(1),
            replayGainMode =
                stringAt("replay_gain_mode")?.let { runCatching { enumValueOf<ReplayGainMode>(it) }.getOrNull() }
                    ?: ReplayGainMode.Auto,
            replayGainPreampDb =
                sanitizePreamp(
                    (stringAt("replay_gain_preamp_db") ?: stringAt("replay_gain_preamp"))?.toFloatOrNull() ?: 0f,
                ),
            wifiQuality = stringAt("stream_quality_wifi")?.let(::decodeQuality) ?: StreamQuality(),
            mobileQuality =
                stringAt("stream_quality_mobile")?.let(::decodeQuality)
                    ?: StreamQuality(maxBitrate = 192, format = "mp3"),
            downloadQuality = stringAt("download_quality")?.let(::decodeQuality) ?: StreamQuality(),
            downloadOverMetered = boolAt("download_over_metered", default = false),
            syncConcurrency = intAt("sync_concurrency", DEFAULT_SYNC_CONCURRENCY).coerceAtLeast(1),
            syncMode =
                stringAt("sync_mode")?.let { stored -> SyncMode.entries.firstOrNull { it.name == stored } }
                    ?: SyncMode.WifiOnly,
            sortNameMode =
                stringAt("sort_name_mode")?.let { stored -> SortNameMode.entries.firstOrNull { it.name == stored } }
                    ?: SortNameMode.Name,
            songTapBehavior =
                stringAt("song_tap_behavior")?.let { stored -> SongTapBehavior.entries.firstOrNull { it.name == stored } }
                    ?: SongTapBehavior.InOrder,
            keepScreenOn = boolAt("keep_screen_on", default = false),
            verboseLogging = boolAt("verbose_logging", default = false),
        )
}

private fun sanitizePreamp(value: Float): Float =
    value.takeIf { it.isFinite() }?.coerceIn(MIN_REPLAY_GAIN_PREAMP_DB, MAX_REPLAY_GAIN_PREAMP_DB) ?: 0f

private fun encodeQuality(quality: StreamQuality): String = "${quality.maxBitrate}|${quality.format.orEmpty()}"

private fun decodeQuality(stored: String): StreamQuality {
    val parts = stored.split('|')
    val maxBitrate = parts.getOrNull(0)?.toIntOrNull() ?: 0
    val format = parts.getOrNull(1)?.takeIf { it.isNotEmpty() }
    return StreamQuality(maxBitrate.coerceAtLeast(0), format)
}

private fun normalizeServerAddress(address: String): String {
    val trimmed = address.trim()
    if (trimmed.isEmpty()) return trimmed
    val withScheme =
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed
        } else {
            "http://$trimmed"
        }
    return withScheme.trimEnd('/')
}

private fun currentEpochSeconds(): Long = com.subtracks.platform.epochSeconds()

// Minimal key=value JSON-free encoding for the scaffold; replace with kotlinx.serialization
// once the ohos-compatible artifact is pinned.
private fun encodeSourcesJson(sources: List<Source>): String =
    sources.joinToString(";") { listOf(it.id, it.name, it.address, it.isActive, it.createdAt).joinToString("|") }

private fun parseSourcesJson(raw: String): List<Source> =
    raw.split(';').filter { it.isNotEmpty() }.mapNotNull { entry ->
        val parts = entry.split('|')
        if (parts.size != 5) return@mapNotNull null
        Source(
            id = parts[0].toLongOrNull() ?: return@mapNotNull null,
            name = parts[1],
            address = parts[2],
            isActive = parts[3] == "true",
            createdAt = parts[4].toLongOrNull() ?: 0L,
        )
    }
