package com.subtracks.crypto

/** RFC 1321 MD5 over UTF-8, used for the Subsonic `t = md5(password + salt)` token scheme. */
object Md5 {
    private val S = intArrayOf(
        7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
        5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
        4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
        6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21,
    )

    private val K = IntArray(64) { i ->
        (kotlin.math.abs(kotlin.math.sin(i + 1.0)) * 4294967296.0).toLong().toInt()
    }

    fun hex(input: String): String {
        val bytes = input.encodeToByteArray()
        val bitLength = bytes.size.toLong() * 8L
        val paddedSize = ((bytes.size + 9 + 63) / 64) * 64
        val message = ByteArray(paddedSize)
        bytes.copyInto(message)
        message[bytes.size] = 0x80.toByte()
        for (i in 0..7) {
            message[paddedSize - 8 + i] = (bitLength ushr (8 * i)).toByte()
        }

        var a0 = 0x67452301
        var b0 = 0xEFCDAB89.toInt()
        var c0 = 0x98BADCFE.toInt()
        var d0 = 0x10325476

        val m = IntArray(16)
        for (offset in message.indices step 64) {
            for (j in 0..15) {
                val p = offset + j * 4
                m[j] =
                    (message[p].toInt() and 0xFF) or
                    ((message[p + 1].toInt() and 0xFF) shl 8) or
                    ((message[p + 2].toInt() and 0xFF) shl 16) or
                    ((message[p + 3].toInt() and 0xFF) shl 24)
            }
            var a = a0
            var b = b0
            var c = c0
            var d = d0
            for (i in 0..63) {
                val f: Int
                val g: Int
                when (i) {
                    in 0..15 -> {
                        f = (b and c) or (b.inv() and d)
                        g = i
                    }
                    in 16..31 -> {
                        f = (d and b) or (d.inv() and c)
                        g = (5 * i + 1) % 16
                    }
                    in 32..47 -> {
                        f = b xor c xor d
                        g = (3 * i + 5) % 16
                    }
                    else -> {
                        f = c xor (b or d.inv())
                        g = (7 * i) % 16
                    }
                }
                val sum = a + f + K[i] + m[g]
                val rotated = sum shl S[i] or (sum ushr (32 - S[i]))
                a = d
                d = c
                c = b
                b = b + rotated
            }
            a0 += a
            b0 += b
            c0 += c
            d0 += d
        }
        return buildString(32) {
            appendHex(a0)
            appendHex(b0)
            appendHex(c0)
            appendHex(d0)
        }
    }

    private fun StringBuilder.appendHex(value: Int) {
        for (shift in 0..24 step 8) {
            val byte = (value ushr shift) and 0xFF
            append(HEX[byte ushr 4])
            append(HEX[byte and 0x0F])
        }
    }

    private const val HEX = "0123456789abcdef"
}
