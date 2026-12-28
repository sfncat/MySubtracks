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
            if (reader.peek() == '?') {
                reader.skipUntil("?>")
                continue
            }
            if (reader.peek() == '!') {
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
            if (reader.peek() == '/') {
                reader.consume()
                val name = reader.readName()
                reader.expect('>')
                depth--
                handler.onEnd(name, depth)
                continue
            }

            val name = reader.readName()
            depth++
            val attrs = LinkedHashMap<String, String>()
            var selfClosing = false
            while (true) {
                reader.skipWhitespace()
                when (reader.peek()) {
                    '>' -> {
                        reader.consume()
                        break
                    }
                    '/' -> {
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
            }
            if (handler.stopReading) return

            while (true) {
                reader.mark()
                val c = reader.consume()
                if (c == -1) throw XmlParseException("Truncated XML document")
                if (c == '<') {
                    reader.reset()
                    break
                }
                if (c == '&') {
                    text.append(reader.readEntity())
                } else {
                    text.append(c.toChar())
                }
            }
        }
        if (depth != 0) throw XmlParseException("Unclosed XML element at depth $depth")
    }
}

class XmlParseException(
    message: String,
) : Exception(message)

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

    fun peek(): Int = peek(1).first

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
        limit = markLimit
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

    fun readUntil(quote: Int): String {
        val sb = StringBuilder()
        while (true) {
            val c = consume()
            if (c == -1) throw XmlParseException("Truncated attribute value")
            if (c == quote) return sb.toString()
            if (c == '&') sb.append(readEntity()) else sb.append(c.toChar())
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
        return when (sb.toString()) {
            "&amp;" -> "&"
            "&lt;" -> "<"
            "&gt;" -> ">"
            "&quot;" -> "\""
            "&apos;" -> "'"
            else -> throw XmlParseException("Unsupported XML entity: $sb")
        }
    }
}
