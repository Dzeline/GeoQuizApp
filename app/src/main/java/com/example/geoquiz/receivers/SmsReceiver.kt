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
import com.example.geoquiz.util.LocationSmsCodec
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Saves the ride-related SMS among everything the phone receives: location messages (LOC|...)
 * go to the location log and the chat; ride requests and texts from known contacts go to the
 * chat. Anything else (bank alerts, M-Pesa, personal texts) is ignored; see [SmsRelevance].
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
                        handleMessage(sender, body, messageRepository, locationLogRepository)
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

    private suspend fun handleMessage(
        sender: String,
        body: String,
        messageRepository: MessageRepository,
        locationLogRepository: LocationLogRepository,
    ) {
        val now = System.currentTimeMillis()

        if (LocationSmsCodec.isLocationMessage(body)) {
            val location = LocationSmsCodec.decode(body)
            if (location == null) {
                Log.e(TAG, "Ignoring malformed location SMS from $sender: $body")
                return
            }
            locationLogRepository.insertLog(
                LocationLogEntity(
                    timestamp = now,
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracy = location.accuracy,
                    signalDbm = location.signalDbm,
                    timingAdvance = location.timingAdvance,
                    source = sender,
                )
            )
            messageRepository.insertMessage(
                MessageEntity.incoming(from = sender, text = LocationSmsCodec.describe(location), timestamp = now)
            )
            Log.i(TAG, "Location from $sender saved.")
        } else {
            messageRepository.insertMessage(MessageEntity.incoming(from = sender, text = body, timestamp = now))
            Log.i(TAG, "Message from $sender saved.")
        }
    }

    private companion object {
        const val TAG = "SmsReceiver"
    }
}
