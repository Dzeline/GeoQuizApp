package com.example.geoquiz.security

import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The encryption used for locations sent by SMS.
 *
 * Two phones that know each other's X25519 public key compute the same shared secret
 * (Diffie–Hellman). From it, HKDF-SHA256 derives a 256-bit key, and each message is sealed
 * with AES-256-GCM, which both hides and authenticates it: a changed or forged message fails
 * to open. A sealed message is `nonce (12 bytes) ‖ ciphertext ‖ tag (16 bytes)`.
 *
 * The key exchange itself (X25519) lives in [IdentityKeyStore]; everything here is plain JVM
 * code so it can be unit-tested.
 */
object CryptoBox {

    const val KEY_BYTES = 32
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private val INFO = "GeoQuiz location v1".toByteArray()
    private val random = SecureRandom()

    /** The message key two phones share, whichever of them computes it. */
    fun deriveKey(sharedSecret: ByteArray, publicA: ByteArray, publicB: ByteArray): ByteArray {
        val (first, second) = sortedPair(publicA, publicB)
        return hkdfSha256(ikm = sharedSecret, salt = first + second, info = INFO, length = KEY_BYTES)
    }

    /** Encrypts [plaintext]; [context] (e.g. "LOC") must match when opening. */
    fun seal(key: ByteArray, plaintext: ByteArray, context: String): ByteArray {
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(context.toByteArray())
        return nonce + cipher.doFinal(plaintext)
    }

    /** Decrypts a [seal]ed message, or returns null if it's damaged, forged or for another key. */
    fun open(key: ByteArray, sealedData: ByteArray, context: String): ByteArray? {
        if (sealedData.size < NONCE_BYTES + TAG_BITS / 8) return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(TAG_BITS, sealedData, 0, NONCE_BYTES),
            )
            cipher.updateAAD(context.toByteArray())
            cipher.doFinal(sealedData, NONCE_BYTES, sealedData.size - NONCE_BYTES)
        } catch (e: GeneralSecurityException) {
            null
        }
    }

    /**
     * A 12-digit code both people see the same, computed from their two public keys. If the
     * codes on both phones match when compared face to face, nobody swapped the keys in transit.
     */
    fun safetyCode(publicA: ByteArray, publicB: ByteArray): String {
        val (first, second) = sortedPair(publicA, publicB)
        val digest = MessageDigest.getInstance("SHA-256").digest(first + second)
        val digits = StringBuilder()
        var i = 0
        while (digits.length < 12) {
            val chunk = ((digest[i].toInt() and 0xFF) shl 8) or (digest[i + 1].toInt() and 0xFF)
            digits.append((chunk % 1000).toString().padStart(3, '0'))
            i += 2
        }
        return digits.chunked(4).joinToString(" ")
    }

    /** HKDF (RFC 5869) with HMAC-SHA256. */
    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(32) else salt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val out = ByteArray(length)
        var previous = ByteArray(0)
        var written = 0
        var counter = 1
        while (written < length) {
            mac.update(previous)
            mac.update(info)
            mac.update(counter.toByte())
            previous = mac.doFinal()
            val n = minOf(previous.size, length - written)
            System.arraycopy(previous, 0, out, written, n)
            written += n
            counter++
        }
        return out
    }

    private fun sortedPair(a: ByteArray, b: ByteArray): Pair<ByteArray, ByteArray> =
        if (compare(a, b) <= 0) a to b else b to a

    private fun compare(a: ByteArray, b: ByteArray): Int {
        for (i in 0 until minOf(a.size, b.size)) {
            val diff = (a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF)
            if (diff != 0) return diff
        }
        return a.size - b.size
    }
}
