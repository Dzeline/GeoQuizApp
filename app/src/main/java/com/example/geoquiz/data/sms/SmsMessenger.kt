package com.example.geoquiz.data.sms

import android.Manifest
import android.content.Context
import android.os.Build
import android.telephony.SmsManager
import android.util.Log
import com.example.geoquiz.data.local.database.MessageEntity
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.domain.repository.MessageRepository
import com.example.geoquiz.location.LocationData
import com.example.geoquiz.location.OfflineLocationHelper
import com.example.geoquiz.util.LocationSmsCodec
import com.example.geoquiz.util.RideRequestSms
import com.example.geoquiz.util.RideStatus
import com.example.geoquiz.util.RideStatusSms
import com.example.geoquiz.util.hasPermission
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Outcome of [SmsMessenger.shareLocation]. */
sealed interface ShareLocationResult {
    data class Sent(val location: LocationData) : ShareLocationResult
    data object LocationUnavailable : ShareLocationResult
    data object SendFailed : ShareLocationResult
}

/**
 * Sends chat messages, ride requests and locations by SMS and records them in the chat history.
 * Callers must make sure the SEND_SMS (and, for locations, location) permission is granted.
 */
@Singleton
class SmsMessenger @Inject constructor(
    @ApplicationContext private val context: Context,
    private val messageRepository: MessageRepository,
    private val locationHelper: OfflineLocationHelper,
) {

    /** Sends [text] to [phone] and stores it in the chat. Returns false if the SMS couldn't be sent. */
    suspend fun sendChatMessage(phone: String, text: String): Boolean {
        val body = text.trim()
        if (body.isEmpty() || !sendSms(phone, body)) return false
        messageRepository.insertMessage(MessageEntity.outgoing(to = phone, text = body))
        return true
    }

    suspend fun sendRideRequest(
        phone: String,
        pickup: String,
        destination: String,
        pickupPoint: LatLng? = null,
        destinationPoint: LatLng? = null,
    ): Boolean = sendChatMessage(phone, RideRequestSms.encode(pickup, destination, pickupPoint, destinationPoint))

    /** Tells the passenger how the ride is going (accepted, arrived, completed, cancelled). */
    suspend fun sendRideStatus(phone: String, status: RideStatus): Boolean =
        sendChatMessage(phone, RideStatusSms.encode(status))

    /** Looks up the current location offline and sends it to [phone] in the LOC| format. */
    suspend fun shareLocation(phone: String): ShareLocationResult {
        val location = locationHelper.fetchOfflineLocation()
        if (!location.success) return ShareLocationResult.LocationUnavailable

        val shared = location.toSharedLocation()
        if (!sendSms(phone, LocationSmsCodec.encode(shared))) return ShareLocationResult.SendFailed

        messageRepository.insertMessage(
            MessageEntity.outgoing(to = phone, text = LocationSmsCodec.describe(shared))
        )
        return ShareLocationResult.Sent(location)
    }

    private fun sendSms(phone: String, text: String): Boolean {
        if (!context.hasPermission(Manifest.permission.SEND_SMS)) {
            Log.w(TAG, "SEND_SMS permission not granted.")
            return false
        }
        return try {
            val smsManager = smsManager()
            val parts = smsManager.divideMessage(text)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(phone, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(phone, null, text, null, null)
            }
            Log.d(TAG, "SMS sent to $phone")
            true
        } catch (e: Exception) {
            // IllegalArgumentException for a bad number, SecurityException, no SIM, etc.
            Log.e(TAG, "Failed to send SMS to $phone", e)
            false
        }
    }

    private fun smsManager(): SmsManager =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }

    private companion object {
        const val TAG = "SmsMessenger"
    }
}
