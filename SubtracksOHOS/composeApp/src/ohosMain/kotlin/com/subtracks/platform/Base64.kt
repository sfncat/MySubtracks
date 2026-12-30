package com.subtracks.platform

/** Minimal standard Base64 decoder for binary payloads crossing the AKInterop boundary. */
internal object Base64Codec {
    private val DECODE = IntArray(128) { -1 }.apply {
        for (i in 'A'..'Z') this[i.code] = i.code - 'A'.code
        for (i in 'a'..'z') this[i.code] = i.code - 'a'.code + 26
        for (i in '0'..'9') this[i.code] = i.code - '0'.code + 52
        this['+'.code] = 62
        this['/'.code] = 63
    }

    fun decode(input: String): ByteArray {
        val clean = input.filter { it != '=' && !it.isWhitespace() }
        val out = ByteArray((clean.length * 3) / 4)
        var acc = 0
        var bits = 0
        var pos = 0
        for (ch in clean) {
            val six = if (ch.code < DECODE.size) DECODE[ch.code] else -1
            if (six < 0) continue
            acc = (acc shl 6) or six
            bits += 6
            if (bits >= 8) {
                bits -= 8
                if (pos < out.size) out[pos++] = ((acc shr bits) and 0xFF).toByte()
            }
        }
        return if (pos == out.size) out else out.copyOf(pos)
    }
}
