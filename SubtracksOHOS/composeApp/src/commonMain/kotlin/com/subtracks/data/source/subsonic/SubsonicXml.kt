package com.subtracks.data.source.subsonic

import com.subtracks.UiMessage
import com.subtracks.platform.StreamSource
import com.subtracks.platform.XmlAttrs
import com.subtracks.platform.XmlHandler
import com.subtracks.platform.XmlParser

private const val ROOT_TAG = "subsonic-response"

/**
 * KMP port of MySubtracks' streaming Subsonic XML reader. SAX XMLReader is replaced by the
 * platform-supplied [XmlParser], while the root/status validation, error classification and
 * entity/level rules are preserved verbatim so a captive portal can never be mistaken for
 * an empty library.
 */
class SubsonicXml(
    private val parser: XmlParser,
) {
    fun readStatus(stream: StreamSource) {
        parse(stream, SubsonicResponseHandler())
    }

    fun <T> readEntities(
        stream: StreamSource,
        entityTag: String,
        create: (XmlAttrs) -> T,
        onChild: (T, String, XmlAttrs, Int) -> Unit = { _, _, _, _ -> },
        onEnd: (T) -> Unit,
    ) {
        parse(stream, EntityHandler(entityTag, create, onChild, onEnd, stopAfterFirst = false))
    }

    fun containsEntity(
        stream: StreamSource,
        entityTag: String,
    ): Boolean {
        val handler = EntityHandler(entityTag, { Unit }, { _, _, _, _ -> }, {}, stopAfterFirst = true)
        parse(stream, handler)
        return handler.found
    }

    fun artistBiography(stream: StreamSource): String? {
        val handler = ArtistBiographyHandler()
        parse(stream, handler)
        return handler.biography
    }

    private fun parse(
        stream: StreamSource,
        handler: SubsonicResponseHandler,
    ) {
        try {
            parser.parse(stream, handler)
        } catch (failure: SubsonicException) {
            throw failure
        } catch (failure: Throwable) {
            throw SubsonicException(
                -1,
                failure.message ?: "Malformed response from the server",
                UiMessage.ServerMalformed,
            )
        }
        handler.failure?.let { throw it }
        handler.finish()
    }
}

private open class SubsonicResponseHandler : XmlHandler() {
    private var depth = 0
    private var statusFailed = false
    var failure: SubsonicException? = null
        private set

    override val stopReading: Boolean
        get() = failure != null

    final override fun onStart(
        name: String,
        attrs: XmlAttrs,
        depth: Int,
    ) {
        this.depth++
        val currentDepth = this.depth
        if (currentDepth == 1) {
            if (name != ROOT_TAG) {
                failure = SubsonicException(-1, "Unexpected response from the server", UiMessage.ServerUnexpected)
                return
            }
            if (attrs["status"] == "failed") statusFailed = true
        }
        if (name == "error") {
            failure = SubsonicException(
                attrs["code"]?.toIntOrNull() ?: -1,
                attrs["message"] ?: "Unknown error",
            )
            return
        }
        onElementStart(name, attrs, currentDepth)
    }

    final override fun onEnd(
        name: String,
        depth: Int,
    ) {
        onElementEnd(name, depth)
        this.depth--
    }

    open fun finish() {
        if (statusFailed) {
            failure = SubsonicException(-1, "Unknown error", UiMessage.ServerUnknown)
        }
    }

    protected open fun onElementStart(
        name: String,
        attrs: XmlAttrs,
        depth: Int,
    ) = Unit

    protected open fun onElementEnd(
        name: String,
        depth: Int,
    ) = Unit
}

private class ArtistBiographyHandler : SubsonicResponseHandler() {
    private var biographyDepth = -1
    private val text = StringBuilder()

    var biography: String? = null
        private set

    override fun onText(content: String) {
        if (biographyDepth >= 0) text.append(content)
    }

    override fun onElementStart(
        name: String,
        attrs: XmlAttrs,
        depth: Int,
    ) {
        if (name == "biography" && biographyDepth < 0) biographyDepth = depth
    }

    override fun onElementEnd(
        name: String,
        depth: Int,
    ) {
        if (name == "biography" && depth == biographyDepth) {
            biography = text.toString().trim().takeIf { it.isNotEmpty() }
            biographyDepth = -1
        }
    }
}

private class EntityHandler<T>(
    private val entityTag: String,
    private val create: (XmlAttrs) -> T,
    private val onChild: (T, String, XmlAttrs, Int) -> Unit,
    private val onEnd: (T) -> Unit,
    private val stopAfterFirst: Boolean,
) : SubsonicResponseHandler() {
    private var current: T? = null
    private var entityDepth = -1

    var found = false
        private set

    override val stopReading: Boolean
        get() = super.stopReading || (stopAfterFirst && found)

    override fun onElementStart(
        name: String,
        attrs: XmlAttrs,
        depth: Int,
    ) {
        val active = current
        if (active == null) {
            if (name == entityTag) {
                current = create(attrs)
                entityDepth = depth
            }
        } else if (depth > entityDepth) {
            onChild(active, name, attrs, depth - entityDepth)
        }
    }

    override fun onElementEnd(
        name: String,
        depth: Int,
    ) {
        val active = current ?: return
        if (name == entityTag && depth == entityDepth) {
            onEnd(active)
            found = true
            current = null
            entityDepth = -1
        }
    }
}
