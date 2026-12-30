package com.subtracks.data.source.subsonic

import com.subtracks.UiMessage
import com.subtracks.crypto.Md5
import com.subtracks.platform.HttpTransport
import com.subtracks.platform.LogLevel
import com.subtracks.platform.StreamSource
import com.subtracks.platform.StreamingXmlParser
import com.subtracks.platform.platformLog
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.random.Random

open class SubsonicException(
    val code: Int,
    message: String,
    val uiMessage: UiMessage? = null,
) : Exception(message)

/**
 * KMP port of MySubtracks' SubsonicClient. The auth scheme (v, c, u, s, t = md5(password + salt)),
 * token-auth fallback on server codes 41/42 and the streaming callback shape are unchanged;
 * only OkHttp was replaced by the platform HttpTransport seam.
 */
class SubsonicClient(
    private val baseUrl: String,
    private val username: String,
    private val password: String,
    useTokenAuth: Boolean,
    private val http: HttpTransport,
    private val onTokenAuthUnsupported: suspend () -> Unit = {},
) {
    private val tokenAuth = AtomicBoolean(useTokenAuth)

    fun uri(
        method: String,
        params: Map<String, String> = emptyMap(),
    ): String {
        val normalizedBase = baseUrl.trimEnd('/')
        val query = buildList {
            add("v" to API_VERSION)
            add("c" to CLIENT)
            add("u" to username)
            if (tokenAuth.load()) {
                val salt = randomSalt()
                add("s" to salt)
                add("t" to Md5.hex(password + salt))
            } else {
                add("p" to password)
            }
            params.forEach { add(it.key to it.value) }
        }
        return query.joinToString("&", prefix = "$normalizedBase/rest/$method.view?") { (key, value) ->
            "${urlEncode(key)}=${urlEncode(value)}"
        }
    }

    suspend fun check(
        method: String,
        params: Map<String, String> = emptyMap(),
    ) {
        stream(method, params) { SubsonicXml(StreamingXmlParser()).readStatus(it) }
    }

    suspend fun <T> stream(
        method: String,
        params: Map<String, String> = emptyMap(),
        timeoutMs: Long? = null,
        body: (StreamSource) -> T,
    ): T {
        val usedTokenAuth = tokenAuth.load()
        return try {
            execute(method, params, timeoutMs, body)
        } catch (failure: SubsonicException) {
            if (failure.code !in TOKEN_AUTH_UNSUPPORTED_CODES || !usedTokenAuth) {
                platformLog(LogLevel.Warn, "http", "$method failed: server code ${failure.code} \"${failure.message}\"")
                throw failure
            }
            platformLog(LogLevel.Warn, "http", "$method: token auth unsupported (${failure.code}), retrying with plaintext")
            disableTokenAuth()
            execute(method, params, timeoutMs, body)
        }
    }

    private suspend fun <T> execute(
        method: String,
        params: Map<String, String>,
        timeoutMs: Long?,
        body: (StreamSource) -> T,
    ): T {
        val response = http.get(uri(method, params), timeoutMs)
        try {
            if (response.statusCode !in 200..299) {
                throw SubsonicException(
                    -1,
                    "HTTP ${response.statusCode}",
                    UiMessage.Plain("error_http", listOf(response.statusCode)),
                )
            }
            return body(response)
        } finally {
            response.close()
        }
    }

    private suspend fun disableTokenAuth() {
        if (tokenAuth.compareAndSet(expectedValue = true, newValue = false)) onTokenAuthUnsupported()
    }

    companion object {
        // Airsonic/Airsonic-Advanced cap at 1.15.0 and reject a newer client with error 30.
        const val API_VERSION = "1.15.0"
        const val CLIENT = "subtracks"

        // Classic Subsonic uses 41; OpenSubsonic servers (lms) answer 42.
        val TOKEN_AUTH_UNSUPPORTED_CODES = setOf(41, 42)

        private fun randomSalt(): String = buildString(4) {
            repeat(4) { append(('a'..'z').random(Random)) }
        }
    }
}
