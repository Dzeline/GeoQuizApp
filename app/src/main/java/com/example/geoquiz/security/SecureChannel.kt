package com.example.geoquiz.security

import com.example.geoquiz.data.local.database.ContactKeyDao
import com.example.geoquiz.data.local.database.ContactKeyEntity
import com.example.geoquiz.di.IoDispatcher
import com.example.geoquiz.util.phoneKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class SecureState {
    /** We don't have their key yet: locations to them go unencrypted. */
    NO_KEY,

    /** Locations are encrypted; safety codes not compared yet. */
    READY,

    /** Locations are encrypted and both people compared safety codes in person. */
    VERIFIED,

    /** Their key changed since we last saw it; locations are encrypted to the new key. */
    KEY_CHANGED,
}

data class SecureStatus(
    val state: SecureState = SecureState.NO_KEY,
    /** Both phones show the same code; null until there is a key. */
    val safetyCode: String? = null,
) {
    val isEncrypted: Boolean get() = state != SecureState.NO_KEY
}

/**
 * Encrypts and decrypts locations for one contact at a time, and keeps track of contacts' keys.
 * Keys arrive automatically in `K:` lines (see [SecureSms]); the first location to a new
 * contact goes unencrypted, later ones are encrypted.
 */
@Singleton
class SecureChannel @Inject constructor(
    private val identity: IdentityKeyStore,
    private val contactKeys: ContactKeyDao,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    /** Message keys by phone key + public key, so each is derived only once. */
    private val messageKeys = ConcurrentHashMap<String, ByteArray>()

    suspend fun myKeyText(): String = withContext(io) { identity.publicKeyText }

    /** A `K:` line to add to messages for [phone], or null once they clearly have our key. */
    suspend fun keyLineFor(phone: String): String? {
        val record = contactKeys.get(phoneKey(phone))
        return if (record?.peerHasMyKey == true) null else SecureSms.keyLine(myKeyText())
    }

    /**
     * Stores [keyText] as [phone]'s key. Returns what changed, so the chat can say so.
     */
    suspend fun rememberKey(phone: String, keyText: String): KeyUpdate = withContext(io) {
        val raw = Base64Url.decode(keyText)
        if (raw == null || raw.size != 32 || keyText == identity.publicKeyText) return@withContext KeyUpdate.INVALID
        val id = phoneKey(phone)
        val existing = contactKeys.get(id)
        val now = System.currentTimeMillis()
        when {
            existing == null -> {
                contactKeys.upsert(ContactKeyEntity(phoneKey = id, phone = phone, publicKey = keyText, updatedAt = now))
                KeyUpdate.NEW
            }
            existing.publicKey == keyText -> KeyUpdate.SAME
            else -> {
                contactKeys.upsert(
                    existing.copy(
                        phone = phone,
                        publicKey = keyText,
                        updatedAt = now,
                        verified = false,
                        keyChanged = true,
                        peerHasMyKey = false,
                    ),
                )
                KeyUpdate.CHANGED
            }
        }
    }

    /** Encrypts [plaintext] for [phone] (Base64 text), or null if we have no key for them. */
    suspend fun seal(phone: String, plaintext: ByteArray, context: String): String? = withContext(io) {
        val key = messageKey(phone) ?: return@withContext null
        Base64Url.encode(CryptoBox.seal(key, plaintext, context))
    }

    /** Decrypts a message from [phone], or returns null if it can't be opened. */
    suspend fun open(phone: String, sealedText: String, context: String): ByteArray? = withContext(io) {
        val key = messageKey(phone) ?: return@withContext null
        val sealedData = Base64Url.decode(sealedText) ?: return@withContext null
        val plain = CryptoBox.open(key, sealedData, context) ?: return@withContext null
        // Only someone holding our public key could have made this: stop sending K: lines.
        contactKeys.get(phoneKey(phone))?.takeIf { !it.peerHasMyKey }?.let {
            contactKeys.upsert(it.copy(peerHasMyKey = true))
        }
        plain
    }

    fun status(phone: String): Flow<SecureStatus> = contactKeys.observe(phoneKey(phone)).map { record ->
        val raw = record?.let { Base64Url.decode(it.publicKey) }
        when {
            record == null || raw == null -> SecureStatus()
            else -> SecureStatus(
                state = when {
                    record.keyChanged -> SecureState.KEY_CHANGED
                    record.verified -> SecureState.VERIFIED
                    else -> SecureState.READY
                },
                safetyCode = CryptoBox.safetyCode(identity.publicKey, raw),
            )
        }
    }.flowOn(io)

    /** After comparing safety codes in person. */
    suspend fun markVerified(phone: String) {
        val record = contactKeys.get(phoneKey(phone)) ?: return
        contactKeys.upsert(record.copy(verified = true, keyChanged = false))
    }

    private suspend fun messageKey(phone: String): ByteArray? {
        val record = contactKeys.get(phoneKey(phone)) ?: return null
        val cacheKey = record.phoneKey + record.publicKey
        messageKeys[cacheKey]?.let { return it }
        val peer = Base64Url.decode(record.publicKey) ?: return null
        val secret = identity.sharedSecret(peer) ?: return null
        return CryptoBox.deriveKey(secret, identity.publicKey, peer).also { messageKeys[cacheKey] = it }
    }
}

enum class KeyUpdate { NEW, SAME, CHANGED, INVALID }
