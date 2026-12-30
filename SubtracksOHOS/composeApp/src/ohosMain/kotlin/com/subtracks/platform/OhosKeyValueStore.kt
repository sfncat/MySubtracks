package com.subtracks.platform

/**
 * HarmonyOS settings store backed by @ohos.data.preferences through the AKInterop bridge.
 *
 * [loadAll] uses preferences.getAll() in one FFI round-trip; each [put] / [remove] flushes via
 * ArkTS so server credentials and settings survive process restarts. All values crossing the
 * boundary are JSON-encoded; a null value is mapped to delete because preferences accepts only
 * number | string | boolean.
 */
class OhosKeyValueStore : KeyValueStore {
    override suspend fun loadAll(): Map<String, Any?> =
        withOhosPrefs(
            action = { services, sink -> services.prefsLoadAll(sink) },
            decode = { json ->
                if (json.isNullOrBlank()) {
                    emptyMap()
                } else {
                    MiniJson.asMap(MiniJson.parse(json)) ?: emptyMap()
                }
            },
        )

    override suspend fun put(
        key: String,
        value: Any?,
    ) {
        if (value == null) {
            remove(key)
            return
        }
        withOhosPrefs(
            action = { services, sink -> services.prefsPut(key, MiniJson.stringify(value), sink) },
            decode = { null },
        )
    }

    override suspend fun remove(key: String) {
        withOhosPrefs(
            action = { services, sink -> services.prefsRemove(key, sink) },
            decode = { null },
        )
    }
}
