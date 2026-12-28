package com.subtracks.data.repo

import com.subtracks.data.model.Source
import com.subtracks.data.model.SubsonicCredentials
import com.subtracks.data.model.SubsonicConfig
import com.subtracks.data.prefs.AppPreferences
import com.subtracks.data.prefs.ReplayGainMode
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
        val source =
            Source(
                id = id,
                name = name.ifBlank { address },
                address = address.trimEnd('/'),
                isActive = _sources.value.isEmpty(),
                createdAt = currentEpochSeconds(),
            )
        val credentials = SubsonicCredentials(id, username, password, useTokenAuth)
        saveSource(source, credentials)
        _sources.value = _sources.value + source
        return activeConfig()!!
    }

    suspend fun setActive(sourceId: Long) {
        val updated = _sources.value.map { it.copy(isActive = it.id == sourceId) }
        updated.forEach { saveSource(it, loadCredentials(it.id)) }
        _sources.value = updated
        _preferences.value = _preferences.value.copy(activeSourceId = sourceId)
    }

    suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        val next = transform(_preferences.value)
        put("offline_mode", next.offlineMode)
        put("scrobbling", next.scrobbling)
        put("sync_interval_minutes", next.syncIntervalMinutes)
        put("replay_gain_mode", next.replayGainMode.name)
        put("replay_gain_preamp", next.replayGainPreampDb.toString())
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
            syncIntervalMinutes = intAt("sync_interval_minutes", AppPreferences().syncIntervalMinutes),
            replayGainMode =
                stringAt("replay_gain_mode")?.let { runCatching { enumValueOf<ReplayGainMode>(it) }.getOrNull() }
                    ?: ReplayGainMode.Auto,
            replayGainPreampDb = stringAt("replay_gain_preamp")?.toFloatOrNull() ?: 0f,
        )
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
