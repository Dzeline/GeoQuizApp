package com.example.geoquiz.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.example.geoquiz.data.local.database.LocationLogEntity
import com.example.geoquiz.data.local.database.MessageEntity
import com.example.geoquiz.data.sms.SmsRelevance
import com.example.geoquiz.di.SmsReceiverEntryPoint
import com.example.geoquiz.domain.repository.LocationLogRepository
import com.example.geoquiz.domain.repository.MessageRepository
import com.example.geoquiz.data.sms.SmsMessenger
import com.example.geoquiz.security.KeyUpdate
import com.example.geoquiz.security.PointPacking
import com.example.geoquiz.security.SecureChannel
import com.example.geoquiz.security.SecureSms
import com.example.geoquiz.util.LocationSmsCodec
import com.example.geoquiz.util.RideRequestSms
import com.example.geoquiz.util.SharedLocation
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Saves the ride-related SMS among everything the phone receives: location messages (LOC|…,
 * or encrypted LOC#…) go to the location log and the chat; ride requests, places and texts from
 * known contacts go to the chat. Keys in `K:` lines and key messages are stored, and encrypted
 * parts opened, before anything is saved. Anything else (bank alerts, M-Pesa, personal texts)
 * is ignored; see [SmsRelevance].
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (parts.isNullOrEmpty()) {
            Log.w(TAG, "SMS broadcast without messages.")
            return
        }

        // A long SMS arrives as several parts; join them back into one message per sender.
        val messagesBySender: Map<String, String> = parts
            .filterNotNull()
            .filter { it.originatingAddress != null }
            .groupBy { it.originatingAddress!! }
            .mapValues { (_, senderParts) -> senderParts.joinToString(separator = "") { it.messageBody.orEmpty() } }

        if (messagesBySender.isEmpty()) return

        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            SmsReceiverEntryPoint::class.java,
        )
        val messageRepository = entryPoint.messageRepository()
        val locationLogRepository = entryPoint.locationLogRepository()
        val riderRepository = entryPoint.riderRepository()

        // Keep the receiver alive until the database writes are done.
        val pendingResult = goAsync()
        entryPoint.applicationScope().launch {
            try {
                val known = SmsRelevance.knownContactKeys(
                    riders = riderRepository.getAllRiders().first(),
                    messages = messageRepository.getAllMessages().first(),
                )
                messagesBySender.forEach { (sender, body) ->
                    if (SmsRelevance.shouldSave(sender, body, known)) {
                        IncomingSms(sender, messageRepository, locationLogRepository, entryPoint.secureChannel(), entryPoint.smsMessenger())
                            .handle(body)
                    } else {
                        Log.d(TAG, "Ignoring SMS from $sender: not a ride conversation.")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save incoming SMS", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    /** Processes one incoming SMS from [sender]. */
    private class IncomingSms(
        private val sender: String,
        private val messages: MessageRepository,
        private val locationLogs: LocationLogRepository,
        private val secureChannel: SecureChannel,
        private val messenger: SmsMessenger,
    ) {
        private val now = System.currentTimeMillis()

        suspend fun handle(rawBody: String) {
            // 1. A key message: store the key, answer with ours if asked.
            SecureSms.parseKeyMessage(rawBody)?.let { (key, wantReply) ->
                when (secureChannel.rememberKey(sender, key)) {
                    KeyUpdate.NEW -> note(SecureSms.NOTE_KEY_RECEIVED)
                    KeyUpdate.CHANGED -> note(SecureSms.NOTE_KEY_CHANGED)
                    KeyUpdate.SAME, KeyUpdate.INVALID -> Unit
                }
                if (wantReply && !messenger.sendKey(sender, wantReply = false)) {
                    Log.w(TAG, "Could not answer the key request from $sender.")
                }
                return
            }

            // 2. A key riding along in a K: line.
            SecureSms.extractKey(rawBody)?.let { key ->
                if (secureChannel.rememberKey(sender, key) == KeyUpdate.CHANGED) note(SecureSms.NOTE_KEY_CHANGED)
            }
            val body = SecureSms.stripKey(rawBody)

            when {
                LocationSmsCodec.isSealedLocation(body) -> {
                    val location = secureChannel.open(sender, LocationSmsCodec.sealedPart(body), LocationSmsCodec.CRYPTO_CONTEXT)
                        ?.let(PointPacking::unpackLocation)
                    if (location == null) {
                        Log.w(TAG, "Encrypted location from $sender could not be opened.")
                        note(SecureSms.NOTE_LOCKED)
                    } else {
                        saveLocation(location, encrypted = true)
                    }
                }
                LocationSmsCodec.isLocationMessage(body) -> {
                    val location = LocationSmsCodec.decode(body)
                    if (location == null) {
                        Log.e(TAG, "Ignoring malformed location SMS from $sender: $body")
                    } else {
                        saveLocation(location, encrypted = false)
                    }
                }
                RideRequestSms.isRideRequest(body) -> saveRideRequest(body)
                else -> {
                    messages.insertMessage(MessageEntity.incoming(from = sender, text = body, timestamp = now))
                    Log.i(TAG, "Message from $sender saved.")
                }
            }
        }

        /** Opens encrypted points, then stores the request in its readable form. */
        private suspend fun saveRideRequest(body: String) {
            val details = RideRequestSms.parse(body) ?: return
            val sealedData = details.sealedPoints
            if (sealedData == null) {
                messages.insertMessage(MessageEntity.incoming(from = sender, text = body, timestamp = now))
                return
            }
            val points = secureChannel.open(sender, sealedData, RideRequestSms.CRYPTO_CONTEXT)
                ?.let(PointPacking::unpackRidePoints)
            val readable = RideRequestSms.encode(details.pickup, details.destination, points?.first, points?.second)
            messages.insertMessage(
                MessageEntity.incoming(from = sender, text = readable, timestamp = now, encrypted = points != null),
            )
            if (points == null) {
                Log.w(TAG, "Encrypted ride request points from $sender could not be opened.")
                note(SecureSms.NOTE_LOCKED)
            }
        }

        private suspend fun saveLocation(location: SharedLocation, encrypted: Boolean) {
            locationLogs.insertLog(
                LocationLogEntity(
                    timestamp = now,
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracy = location.accuracy,
                    signalDbm = location.signalDbm,
                    timingAdvance = location.timingAdvance,
                    source = sender,
                ),
            )
            messages.insertMessage(
                MessageEntity.incoming(from = sender, text = LocationSmsCodec.describe(location), timestamp = now, encrypted = encrypted),
            )
            Log.i(TAG, "Location from $sender saved (encrypted: $encrypted).")
        }

        private suspend fun note(text: String) {
            messages.insertMessage(MessageEntity.incoming(from = sender, text = text, timestamp = now))
        }
    }

    private companion object {
        const val TAG = "SmsReceiver"
    }
}
