package com.example.geoquiz.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import com.google.crypto.tink.subtle.X25519
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * This phone's X25519 key pair for encrypted locations.
 *
 * The private key is made once and stored encrypted by an AES key that lives in the Android
 * Keystore (hardware-backed on most phones), so it never sits in storage in the clear. The
 * public key is what the app sends to contacts in `K:` lines.
 *
 * X25519 itself comes from Google's Tink library, because Android only offers it from API 31.
 */
@Singleton
class IdentityKeyStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val privateKey: ByteArray by lazy { loadOrCreate() }

    /** Raw 32-byte public key. First use reads the Keystore, so call it off the main thread. */
    val publicKey: ByteArray by lazy { X25519.publicFromPrivate(privateKey) }

    /** [publicKey] as sent in SMS (43 characters). */
    val publicKeyText: String by lazy { Base64Url.encode(publicKey) }

    /** Diffie–Hellman secret with [peerPublic], or null if that key is unusable. */
    fun sharedSecret(peerPublic: ByteArray): ByteArray? = try {
        X25519.computeSharedSecret(privateKey, peerPublic)
    } catch (e: GeneralSecurityException) {
        Log.w(TAG, "Unusable peer key", e)
        null
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "Unusable peer key", e)
        null
    }

    private fun loadOrCreate(): ByteArray {
        prefs.getString(KEY_WRAPPED, null)?.let { stored ->
            unwrap(stored)?.let { return it }
            Log.e(TAG, "Stored identity key could not be opened; making a new one.")
        }
        val fresh = X25519.generatePrivateKey()
        prefs.edit().putString(KEY_WRAPPED, wrap(fresh)).apply()
        return fresh
    }

    /** "ks:" + Base64(iv ‖ ciphertext) with the Keystore key, or "raw:" + key if the Keystore fails. */
    private fun wrap(secret: ByteArray): String = try {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keystoreKey())
        "ks:" + Base64Url.encode(cipher.iv + cipher.doFinal(secret))
    } catch (e: Exception) {
        // Some phones have a broken Keystore. App-private storage is the fallback.
        Log.e(TAG, "Android Keystore unavailable; storing the identity key in app-private storage.", e)
        "raw:" + Base64Url.encode(secret)
    }

    private fun unwrap(stored: String): ByteArray? = try {
        when {
            stored.startsWith("ks:") -> {
                val data = Base64Url.decode(stored.removePrefix("ks:")) ?: return null
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, data, 0, IV_BYTES))
                cipher.doFinal(data, IV_BYTES, data.size - IV_BYTES)
            }
            stored.startsWith("raw:") -> Base64Url.decode(stored.removePrefix("raw:"))
            else -> null
        }?.takeIf { it.size == 32 }
    } catch (e: Exception) {
        Log.e(TAG, "Could not unwrap identity key", e)
        null
    }

    private fun keystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEYSTORE_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val TAG = "IdentityKeyStore"
        const val PREFS = "geoquiz_identity"
        const val KEY_WRAPPED = "x25519_private"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEYSTORE_ALIAS = "geoquiz_identity_wrap_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}
