package com.subtracks.data.source.subsonic

/** RFC 3986 percent-encoding: keep only unreserved characters, encode everything else as UTF-8. */
internal fun urlEncode(value: String): String =
    buildString(value.length) {
        for (byte in value.encodeToByteArray()) {
            val unsigned = byte.toInt() and 0xFF
            val c = unsigned.toChar()
            if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '.' || c == '_' || c == '~') {
                append(c)
            } else {
                append('%')
                append(HEX[unsigned ushr 4])
                append(HEX[unsigned and 0x0F])
            }
        }
    }

private const val HEX = "0123456789ABCDEF"
