package com.example.geoquiz.security

/**
 * URL-safe Base64 without padding (RFC 4648 §5). Only letters, digits, '-' and '_', all of
 * which fit the basic SMS alphabet, so an encrypted blob never forces the costly Unicode mode.
 * Written out here (instead of android.util.Base64) so plain JVM unit tests can run it.
 */
object Base64Url {

    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    private val LOOKUP = IntArray(128) { -1 }.also { table -> ALPHABET.forEachIndexed { i, c -> table[c.code] = i } }

    fun encode(bytes: ByteArray): String {
        val out = StringBuilder((bytes.size * 4 + 2) / 3)
        var i = 0
        while (i + 3 <= bytes.size) {
            val n = (bytes[i].u() shl 16) or (bytes[i + 1].u() shl 8) or bytes[i + 2].u()
            out.append(ALPHABET[n shr 18 and 63]).append(ALPHABET[n shr 12 and 63])
                .append(ALPHABET[n shr 6 and 63]).append(ALPHABET[n and 63])
            i += 3
        }
        when (bytes.size - i) {
            1 -> {
                val n = bytes[i].u() shl 16
                out.append(ALPHABET[n shr 18 and 63]).append(ALPHABET[n shr 12 and 63])
            }
            2 -> {
                val n = (bytes[i].u() shl 16) or (bytes[i + 1].u() shl 8)
                out.append(ALPHABET[n shr 18 and 63]).append(ALPHABET[n shr 12 and 63]).append(ALPHABET[n shr 6 and 63])
            }
        }
        return out.toString()
    }

    /** Decodes [text], or returns null if it isn't valid unpadded URL-safe Base64. */
    fun decode(text: String): ByteArray? {
        val clean = text.trim().trimEnd('=')
        if (clean.length % 4 == 1) return null
        val out = ByteArray(clean.length * 3 / 4)
        var buffer = 0
        var bits = 0
        var index = 0
        for (c in clean) {
            val value = if (c.code < 128) LOOKUP[c.code] else -1
            if (value < 0) return null
            buffer = (buffer shl 6) or value
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out[index++] = (buffer shr bits and 0xFF).toByte()
            }
        }
        return out
    }

    private fun Byte.u(): Int = toInt() and 0xFF
}
