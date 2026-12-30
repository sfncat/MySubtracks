package com.subtracks.platform

/**
 * Minimal dependency-free JSON codec for the ArkTS <-> Kotlin/Native FFI payloads.
 * Kotlin commonMain intentionally avoids kotlinx.serialization until the ohos-compatible
 * artifact is pinned. Supports objects, arrays, strings (with escapes), numbers, booleans, null.
 */
internal object MiniJson {
    fun parse(text: String): Any? {
        val parser = Parser(text)
        val value = parser.parseValue()
        parser.skipWhitespace()
        if (parser.pos != text.length) throw IllegalArgumentException("Trailing JSON at ${parser.pos}")
        return value
    }

    fun stringify(value: Any?): String =
        buildString { appendValue(this, value) }

    fun asMap(value: Any?): Map<String, Any?>? =
        (value as? Map<*, *>)?.let { raw ->
            raw.entries.associate { (k, v) -> k.toString() to v }
        }

    fun asList(value: Any?): List<Any?> =
        value as? List<*> ?: emptyList()

    fun str(
        map: Map<String, Any?>,
        key: String,
    ): String? = map[key] as? String

    fun lng(
        map: Map<String, Any?>,
        key: String,
    ): Long? =
        when (val v = map[key]) {
            is Long -> v
            is Int -> v.toLong()
            is Double -> v.toLong()
            is String -> v.toLongOrNull()
            else -> null
        }

    fun flt(
        map: Map<String, Any?>,
        key: String,
    ): Float? =
        when (val v = map[key]) {
            is Double -> v.toFloat()
            is Long -> v.toFloat()
            is Int -> v.toFloat()
            is String -> v.toFloatOrNull()
            else -> null
        }

    fun bool(
        map: Map<String, Any?>,
        key: String,
    ): Boolean? =
        when (val v = map[key]) {
            is Boolean -> v
            is Long -> v != 0L
            is Double -> v != 0.0
            is String -> v == "true" || v == "1"
            else -> null
        }

    private fun appendValue(
        out: StringBuilder,
        value: Any?,
    ) {
        when (value) {
            null -> out.append("null")
            is Boolean -> out.append(value)
            is Int, is Long, is Short, is Byte -> out.append(value)
            is Float, is Double -> {
                val d = (value as Number).toDouble()
                if (d.isFinite()) out.append(d) else out.append("null")
            }
            is String -> appendString(out, value)
            is Map<*, *> -> {
                out.append('{')
                var first = true
                for ((k, v) in value.entries) {
                    if (!first) out.append(',')
                    first = false
                    appendString(out, k.toString())
                    out.append(':')
                    appendValue(out, v)
                }
                out.append('}')
            }
            is Iterable<*> -> {
                out.append('[')
                var first = true
                for (item in value) {
                    if (!first) out.append(',')
                    first = false
                    appendValue(out, item)
                }
                out.append(']')
            }
            else -> appendString(out, value.toString())
        }
    }

    private fun appendString(
        out: StringBuilder,
        value: String,
    ) {
        out.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else ->
                    if (ch.code < 0x20 || ch.code >= 0x7F) {
                        out.append("\\u")
                        out.append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        out.append(ch)
                    }
            }
        }
        out.append('"')
    }

    private class Parser(
        private val text: String,
    ) {
        var pos: Int = 0
            private set

        fun skipWhitespace() {
            while (pos < text.length && text[pos] in " \t\r\n") pos++
        }

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= text.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (text[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> parseNumber()
            }
        }

        private fun literal(
            word: String,
            value: Any?,
        ): Any? {
            if (!text.startsWith(word, pos)) throw IllegalArgumentException("Invalid literal at $pos")
            pos += word.length
            return value
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val result = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (pos < text.length && text[pos] == '}') {
                pos++
                return result
            }
            while (true) {
                skipWhitespace()
                if (pos >= text.length || text[pos] != '"') throw IllegalArgumentException("Expected key at $pos")
                val key = parseString()
                skipWhitespace()
                if (pos >= text.length || text[pos] != ':') throw IllegalArgumentException("Expected ':' at $pos")
                pos++
                result[key] = parseValue()
                skipWhitespace()
                if (pos >= text.length) throw IllegalArgumentException("Unterminated object")
                when (text[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return result
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val result = ArrayList<Any?>()
            skipWhitespace()
            if (pos < text.length && text[pos] == ']') {
                pos++
                return result
            }
            while (true) {
                result += parseValue()
                skipWhitespace()
                if (pos >= text.length) throw IllegalArgumentException("Unterminated array")
                when (text[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return result
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // '"'
            val out = StringBuilder()
            while (pos < text.length) {
                val ch = text[pos++]
                if (ch == '"') return out.toString()
                if (ch != '\\') {
                    out.append(ch)
                    continue
                }
                if (pos >= text.length) throw IllegalArgumentException("Unterminated escape")
                when (val esc = text[pos++]) {
                    '"' -> out.append('"')
                    '\\' -> out.append('\\')
                    '/' -> out.append('/')
                    'b' -> out.append('\b')
                    'f' -> out.append('\u000C')
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    't' -> out.append('\t')
                    'u' -> {
                        if (pos + 4 > text.length) throw IllegalArgumentException("Short unicode escape")
                        val hex = text.substring(pos, pos + 4)
                        val code = hex.toIntOrNull(16) ?: throw IllegalArgumentException("Bad unicode escape $hex")
                        out.append(code.toChar())
                        pos += 4
                    }
                    else -> throw IllegalArgumentException("Unknown escape \\$esc")
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseNumber(): Any {
            val start = pos
            if (pos < text.length && text[pos] == '-') pos++
            while (pos < text.length && text[pos].isDigit()) pos++
            var floating = false
            if (pos < text.length && text[pos] == '.') {
                floating = true
                pos++
                while (pos < text.length && text[pos].isDigit()) pos++
            }
            if (pos < text.length && (text[pos] == 'e' || text[pos] == 'E')) {
                floating = true
                pos++
                if (pos < text.length && (text[pos] == '+' || text[pos] == '-')) pos++
                while (pos < text.length && text[pos].isDigit()) pos++
            }
            val token = text.substring(start, pos)
            if (token.isEmpty() || token == "-") throw IllegalArgumentException("Invalid number at $start")
            return if (!floating) token.toLongOrNull() ?: token.toDouble() else token.toDouble()
        }
    }
}
