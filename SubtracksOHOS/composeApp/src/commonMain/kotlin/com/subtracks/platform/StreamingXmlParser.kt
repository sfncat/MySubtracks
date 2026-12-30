package com.subtracks.platform

/**
 * Pure Kotlin streaming XML parser for Subsonic responses. Avoids a platform SAX dependency on
 * HarmonyOS and guarantees identical entity/level semantics on both targets. DOCTYPE and external
 * entities are rejected; only the five predefined XML entities are decoded.
 */
class StreamingXmlParser : XmlParser {
    override fun parse(
        stream: StreamSource,
        handler: XmlHandler,
    ) {
        val reader = ByteReader(stream)
        var depth = 0
        val text = StringBuilder()

        fun flushText() {
            if (text.isNotEmpty()) {
                handler.onText(text.toString())
                text.clear()
            }
        }

        while (true) {
            if (handler.stopReading) return
            val start = reader.skipWhitespaceAndRead() ?: break
            if (start != '<'.code) throw XmlParseException("Unexpected character before root element")
            flushText()
            if (reader.peek() == '?'.code) {
                reader.skipUntil("?>")
                continue
            }
            if (reader.peek() == '!'.code) {
                val marker = reader.peek(2)
                if (marker.startsWith("--")) {
                    reader.skipUntil("-->")
                    continue
                }
                if (marker.startsWith("DOCTYPE") || marker.startsWith("[CDATA[")) {
                    throw XmlParseException("Unsupported XML declaration: $marker")
                }
                reader.skipUntil(">")
                continue
            }
            if (reader.peek() == '/'.code) {
                reader.consume()
                val name = reader.readName()
                reader.expect('>')
                handler.onEnd(name, depth)
                depth--
                continue
            }

            val name = reader.readName()
            depth++
            val attrs = LinkedHashMap<String, String>()
            var selfClosing = false
            while (true) {
                reader.skipWhitespace()
                when (reader.peek()) {
                    '>'.code -> {
                        reader.consume()
                        break
                    }
                    '/'.code -> {
                        reader.consume()
                        reader.expect('>')
                        selfClosing = true
                        break
                    }
                    -1 -> throw XmlParseException("Truncated element <$name>")
                    else -> {
                        val attrName = reader.readName()
                        reader.skipWhitespace()
                        reader.expect('=')
                        reader.skipWhitespace()
                        val quote = reader.consume()
                        if (quote != '"'.code && quote != '\''.code) {
                            throw XmlParseException("Invalid attribute quote for $attrName")
                        }
                        attrs[attrName] = reader.readUntil(quote)
                    }
                }
            }
            handler.onStart(name, XmlAttrs(attrs), depth)
            if (selfClosing) {
                handler.onEnd(name, depth)
                depth--
                if (depth == 0) return
            }
            if (handler.stopReading) return

            while (true) {
                val c = reader.peek()
                if (c == -1) throw XmlParseException("Truncated XML document")
                if (c == '<'.code) {
                    break
                }
                if (c == '&'.code) {
                    reader.consume()
                    text.append(reader.readEntity())
                } else {
                    appendCodePoint(text, reader.consumeUtf8())
                }
            }
        }
        if (depth != 0) throw XmlParseException("Unclosed XML element at depth $depth")
    }
}

class XmlParseException(
    message: String,
) : Exception(message)

private fun appendCodePoint(
    sb: StringBuilder,
    codePoint: Int,
) {
    if (codePoint < 0 || codePoint == 0xFFFD) {
        sb.append('\uFFFD')
        return
    }
    if (codePoint <= 0xFFFF) {
        sb.append(codePoint.toChar())
    } else {
        val v = codePoint - 0x10000
        sb.append((0xD800 + (v shr 10)).toChar())
        sb.append((0xDC00 + (v and 0x3FF)).toChar())
    }
}

private class ByteReader(
    private val stream: StreamSource,
) {
    private val buffer = ByteArray(8192)
    private var position = 0
    private var limit = 0
    private var markPosition = -1
    private var markLimit = -1

    private fun fill(): Boolean {
        if (position < limit) return true
        if (markPosition >= 0) {
            val remaining = limit - markPosition
            buffer.copyInto(buffer, 0, markPosition, limit)
            position = remaining
            limit = remaining
            markPosition = 0
            markLimit = remaining
        } else {
            position = 0
            limit = 0
        }
        val read = stream.read(buffer, limit, buffer.size - limit)
        if (read <= 0) return false
        limit += read
        return true
    }

    fun peek(): Int = peek(1).firstOrNull()?.code ?: -1

    fun peek(count: Int): String {
        val sb = StringBuilder()
        var i = 0
        while (i < count) {
            val c = peekAt(i)
            if (c == -1) break
            sb.append(c.toChar())
            i++
        }
        return sb.toString()
    }

    private fun peekAt(offset: Int): Int {
        var attempts = 0
        while (position + offset >= limit) {
            if (!fill() || ++attempts > 4) return -1
        }
        return buffer[position + offset].toInt() and 0xFF
    }

    fun consume(): Int {
        if (!fill()) return -1
        return buffer[position++].toInt() and 0xFF
    }

    fun expect(expected: Char) {
        val c = consume()
        if (c != expected.code) throw XmlParseException("Expected '$expected', got ${if (c == -1) "EOF" else c.toChar().toString()}")
    }

    fun mark() {
        markPosition = position
        markLimit = limit
    }

    fun reset() {
        if (markPosition < 0) throw XmlParseException("Mark not set")
        position = markPosition
        markPosition = -1
        markLimit = -1
    }

    fun skipWhitespace() {
        while (true) {
            val c = peek()
            if (c == ' '.code || c == '\t'.code || c == '\n'.code || c == '\r'.code) consume() else return
        }
    }

    fun skipWhitespaceAndRead(): Int? {
        while (true) {
            val c = peek()
            if (c == -1) return null
            if (c == ' '.code || c == '\t'.code || c == '\n'.code || c == '\r'.code) {
                consume()
                continue
            }
            return consume()
        }
    }

    fun skipUntil(delimiter: String) {
        while (true) {
            if (peek(delimiter.length) == delimiter) {
                repeat(delimiter.length) { consume() }
                return
            }
            if (consume() == -1) throw XmlParseException("Truncated XML before '$delimiter'")
        }
    }

    fun readName(): String {
        skipWhitespace()
        val sb = StringBuilder()
        while (true) {
            val c = peek()
            if (c == -1 || c == ' '.code || c == '>'.code || c == '/'.code || c == '='.code || c == '?'.code || c == '\t'.code || c == '\n'.code || c == '\r'.code) {
                break
            }
            sb.append(consume().toChar())
        }
        if (sb.isEmpty()) throw XmlParseException("Expected XML name")
        return sb.toString()
    }

    fun consumeUtf8(): Int {
        val first = consume()
        if (first < 0) return -1
        if (first < 0x80) return first
        val extra: Int
        var code: Int
        when {
            first and 0xE0 == 0xC0 -> {
                extra = 1
                code = first and 0x1F
            }
            first and 0xF0 == 0xE0 -> {
                extra = 2
                code = first and 0x0F
            }
            first and 0xF8 == 0xF0 -> {
                extra = 3
                code = first and 0x07
            }
            else -> return 0xFFFD
        }
        repeat(extra) {
            val next = peek()
            if (next < 0 || (next and 0xC0) != 0x80) return 0xFFFD
            consume()
            code = (code shl 6) or (next and 0x3F)
        }
        return code
    }

    fun readUntil(quote: Int): String {
        val sb = StringBuilder()
        while (true) {
            val c = peek()
            if (c == -1) throw XmlParseException("Truncated attribute value")
            if (c == quote) {
                consume()
                return sb.toString()
            }
            if (c == '&'.code) {
                consume()
                sb.append(readEntity())
            } else {
                appendCodePoint(sb, consumeUtf8())
            }
        }
    }

    fun readEntity(): String {
        val sb = StringBuilder("&")
        while (true) {
            val c = consume()
            if (c == -1) throw XmlParseException("Truncated entity")
            sb.append(c.toChar())
            if (c == ';'.code) break
            if (sb.length > 12) throw XmlParseException("Unsupported entity")
        }
        val entity = sb.toString()
        return when {
            entity == "&amp;" -> "&"
            entity == "&lt;" -> "<"
            entity == "&gt;" -> ">"
            entity == "&quot;" -> "\""
            entity == "&apos;" -> "'"
            entity.startsWith("&#x") || entity.startsWith("&#X") -> {
                val code = entity.substring(3, entity.length - 1).toIntOrNull(16)
                    ?: throw XmlParseException("Unsupported XML entity: $entity")
                codePointToString(code)
            }
            entity.startsWith("&#") -> {
                val code = entity.substring(2, entity.length - 1).toIntOrNull()
                    ?: throw XmlParseException("Unsupported XML entity: $entity")
                codePointToString(code)
            }
            else -> throw XmlParseException("Unsupported XML entity: $entity")
        }
    }
}

private fun codePointToString(codePoint: Int): String =
    if (codePoint in 0..0x10FFFF) {
        buildString {
            appendCodePoint(this, codePoint)
        }
    } else {
        throw XmlParseException("Unsupported XML code point: $codePoint")
    }
