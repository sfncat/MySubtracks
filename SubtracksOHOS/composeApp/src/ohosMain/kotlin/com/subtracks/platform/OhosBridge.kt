package com.subtracks.platform

import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.cpf.kotlin.akinterop.annotation.KNExportFunction
import org.cpf.kotlin.akinterop.annotation.KNExportInterface

/**
 * AKInterop FFI surface between Kotlin/Native (libkn.so) and the ArkTS host (libentry.so).
 *
 * Direction: ArkTS creates [OhosPlatformServices] (implementing @ohos.net.http,
 * @ohos.data.relationalStore, @ohos.data.preferences and @ohos.multimedia.media.AVPlayer)
 * and passes it to [installOhosPlatformServices] from EntryAbility.
 * Kotlin then calls back into ArkTS through the annotation-generated NAPI bridge, and supplies
 * [OhosHttpSink] / [OhosBinarySink] / [OhosSqliteSink] / [OhosPrefsSink] callbacks so ArkTS async completions resume
 * Kotlin coroutines without blocking the ArkTS UI thread. For playback, Kotlin passes a persistent
 * [OhosPlayerEventSink] through which ArkTS pushes AVPlayer state/progress/errors and AVSession
 * control commands back to Kotlin.
 *
 * All payloads crossing the boundary are plain JSON strings:
 *   - statementsJson: [{"sql":"INSERT ...","args":[1,"foo"]}, ...]
 *   - argsJson:       [1,"foo"]
 *   - columnsJson:    [{"name":"id","type":"text"}, ...]   type in {text,int,real,bool}
 *   - rowsJson:       [{"id":"...","songCount":12}, ...]   null fields omitted/JSON null
 *   - entriesJson:    {"sources_json":"...","scrobbling":true,...}
 *   - valueJson:      "text" | 123 | true | null
 *   - eventJson:      {"type":"state","state":"playing"} | {"type":"progress","positionMs":..,"durationMs":..}
 *                     | {"type":"error","message":"..."} | {"type":"command","command":"next"}
 *   - bodyBase64:     base64-encoded raw bytes for binary GET (cover art)
 */
@KNExportInterface
interface OhosHttpSink {
    fun onResponse(statusCode: Int, body: String?, error: String?)
}

/** Binary HTTP response carrier; ArkTS returns base64 of the ArrayBuffer body. */
@KNExportInterface
interface OhosBinarySink {
    fun onResponse(statusCode: Int, bodyBase64: String?, error: String?)
}

@KNExportInterface
interface OhosSqliteSink {
    fun onResult(rowsJson: String?, error: String?)
}

@KNExportInterface
interface OhosPrefsSink {
    fun onResult(entriesJson: String?, error: String?)
}

/** Result of a sandbox file write/delete; on write [path] is the absolute sandbox path. */
@KNExportInterface
interface OhosFileSink {
    fun onResult(path: String?, error: String?)
}

/** Persistent ArkTS -> Kotlin callback for AVPlayer state machine, progress and AVSession commands. */
@KNExportInterface
interface OhosPlayerEventSink {
    fun onEvent(eventJson: String)
}

@KNExportInterface
interface OhosPlatformServices {
    fun httpGet(url: String, timeoutMs: Int, sink: OhosHttpSink)
    fun httpGetBytes(url: String, timeoutMs: Int, sink: OhosBinarySink)
    fun sqliteExecBatch(statementsJson: String, sink: OhosSqliteSink)
    fun sqliteQuery(
        sql: String,
        argsJson: String,
        columnsJson: String,
        sink: OhosSqliteSink,
    )
    fun prefsLoadAll(sink: OhosPrefsSink)
    fun prefsPut(
        key: String,
        valueJson: String,
        sink: OhosPrefsSink,
    )
    fun prefsRemove(
        key: String,
        sink: OhosPrefsSink,
    )
    fun fileWriteBase64(
        relativePath: String,
        bodyBase64: String,
        sink: OhosFileSink,
    )
    fun fileDelete(
        relativePath: String,
        sink: OhosFileSink,
    )
    fun playerPlay(
        streamUrl: String,
        title: String,
        artist: String?,
        coverUrl: String?,
        sink: OhosPlayerEventSink,
    )
    fun playerPause()
    fun playerResume()
    fun playerStop()
    fun playerSeek(positionMs: Int)
    fun playerRelease()
    fun setKeepScreenOn(enabled: Boolean)
}

private var installedServices: OhosPlatformServices? = null

/** Called by ArkTS EntryAbility.onCreate before any Kotlin repository is used. */
@KNExportFunction
fun installOhosPlatformServices(services: OhosPlatformServices) {
    installedServices = services
}

/** Called by ArkTS Index.onBackPress before falling back to the system default. */
@KNExportFunction
fun handleBackNavigation(): Int {
    val result = if (com.subtracks.ui.BackNavigation.handler?.invoke() == true) 1 else 0
    platformLog(LogLevel.Info, "back", "handleBackNavigation result=$result")
    return result
}

internal fun platformServices(): OhosPlatformServices =
    installedServices ?: error("OhosPlatformServices not installed; call installOhosPlatformServices from EntryAbility")

/** Serializes writes so multiple coroutines never interleave batches on the single SQLite write connection. */
internal val ohosDbMutex = Mutex()

/** Awaits a [OhosSqliteSink] result while serializing access to the single write connection. */
internal suspend inline fun <T> withOhosSqlite(
    crossinline action: (OhosPlatformServices, OhosSqliteSink) -> Unit,
    crossinline decode: (String?) -> T,
): T =
    ohosDbMutex.withLock {
        kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            val sink =
                object : OhosSqliteSink {
                    override fun onResult(rowsJson: String?, error: String?) {
                        if (!cont.isActive) return
                        if (error != null) {
                            cont.resumeWithException(IllegalStateException("SQLite: $error"))
                        } else {
                            runCatching { decode(rowsJson) }
                                .onSuccess { cont.resume(it) }
                                .onFailure { cont.resumeWithException(it) }
                        }
                    }
                }
            try {
                action(platformServices(), sink)
            } catch (failure: Throwable) {
                if (cont.isActive) cont.resumeWithException(failure)
            }
        }
    }

/** Serializes preference writes independently of the SQLite write connection. */
internal val ohosPrefsMutex = Mutex()

/** Awaits a [OhosPrefsSink] result without blocking the ArkTS thread. */
internal suspend inline fun <T> withOhosPrefs(
    crossinline action: (OhosPlatformServices, OhosPrefsSink) -> Unit,
    crossinline decode: (String?) -> T,
): T =
    ohosPrefsMutex.withLock {
        kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            val sink =
                object : OhosPrefsSink {
                    override fun onResult(entriesJson: String?, error: String?) {
                        if (!cont.isActive) return
                        if (error != null) {
                            cont.resumeWithException(IllegalStateException("Preferences: $error"))
                        } else {
                            runCatching { decode(entriesJson) }
                                .onSuccess { cont.resume(it) }
                                .onFailure { cont.resumeWithException(it) }
                        }
                    }
                }
            try {
                action(platformServices(), sink)
            } catch (failure: Throwable) {
                if (cont.isActive) cont.resumeWithException(failure)
            }
        }
    }
