package com.subtracks.platform

import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * HarmonyOS HTTP transport backed by @ohos.net.http through the AKInterop bridge.
 * ArkTS calls http.createHttp().request(...) and reports the decoded UTF-8 body back via
 * [OhosHttpSink]; the coroutine is resumed without blocking the ArkTS thread.
 */
class OhosHttpTransport : HttpTransport {
    /** Binary GET via expectDataType=ARRAY_BUFFER; the HTTP text transport cannot carry raw bytes. */
    override suspend fun getBytes(
        url: String,
        timeoutMs: Long?,
    ): ByteArray =
        suspendCancellableCoroutine { cont ->
            val sink =
                object : OhosBinarySink {
                    override fun onResponse(statusCode: Int, bodyBase64: String?, error: String?) {
                        if (!cont.isActive) return
                        if (error != null) {
                            cont.resumeWithException(IllegalStateException("HTTP binary GET failed: $error"))
                        } else if (statusCode !in 200..299) {
                            cont.resumeWithException(IllegalStateException("HTTP binary GET status $statusCode"))
                        } else {
                            runCatching { Base64Codec.decode(bodyBase64.orEmpty()) }
                                .onSuccess { cont.resume(it) }
                                .onFailure { cont.resumeWithException(it) }
                        }
                    }
                }
            val timeout = (timeoutMs ?: DEFAULT_TIMEOUT_MS).toInt().coerceIn(1, MAX_TIMEOUT_MS)
            try {
                platformServices().httpGetBytes(url, timeout, sink)
            } catch (failure: Throwable) {
                if (cont.isActive) cont.resumeWithException(failure)
            }
        }

    override suspend fun get(
        url: String,
        timeoutMs: Long?,
    ): HttpResponse =
        suspendCancellableCoroutine { cont ->
            val sink =
                object : OhosHttpSink {
                    override fun onResponse(statusCode: Int, body: String?, error: String?) {
                        if (!cont.isActive) return
                        if (error != null) {
                            cont.resumeWithException(IllegalStateException("HTTP GET failed: $error"))
                        } else {
                            cont.resume(
                                ByteArrayHttpResponse(
                                    statusCode = statusCode,
                                    bytes = body.orEmpty().encodeToByteArray(),
                                ),
                            )
                        }
                    }
                }
            val timeout = (timeoutMs ?: DEFAULT_TIMEOUT_MS).toInt().coerceIn(1, MAX_TIMEOUT_MS)
            try {
                platformServices().httpGet(url, timeout, sink)
            } catch (failure: Throwable) {
                if (cont.isActive) cont.resumeWithException(failure)
            }
        }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 30_000
        const val MAX_TIMEOUT_MS = 600_000
    }
}

/** StreamSource over the response body delivered by ArkTS; streaming XML parses this directly. */
internal class ByteArrayHttpResponse(
    override val statusCode: Int,
    private val bytes: ByteArray,
) : HttpResponse {
    private var position = 0
    private var closed = false

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (closed || position >= bytes.size) return -1
        require(offset >= 0 && length >= 0 && offset + length <= buffer.size) { "Invalid read bounds" }
        val count = minOf(length, bytes.size - position)
        bytes.copyInto(buffer, offset, position, position + count)
        position += count
        return count
    }

    override fun close() {
        closed = true
    }
}
