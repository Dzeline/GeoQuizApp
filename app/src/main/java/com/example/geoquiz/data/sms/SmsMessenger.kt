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
import com.example.geoquiz.security.PointPacking
import com.example.geoquiz.security.SecureChannel
import com.example.geoquiz.security.SecureSms
import com.example.geoquiz.util.LocationSmsCodec
import com.example.geoquiz.util.PlaceSms
import com.example.geoquiz.util.RideRequestSms
import com.example.geoquiz.util.RideStatus
import com.example.geoquiz.util.RideStatusSms
import com.example.geoquiz.util.SharedPlace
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
 * Sends chat messages, ride requests, locations and places by SMS and records them in the chat
 * history. Locations and points are encrypted when the contact's key is known (see
 * [SecureChannel]); the chat stores the readable version either way.
 * Callers must make sure the SEND_SMS (and, for locations, location) permission is granted.
 */
@Singleton
class SmsMessenger @Inject constructor(
    @ApplicationContext private val context: Context,
    private val messageRepository: MessageRepository,
    private val locationHelper: OfflineLocationHelper,
    private val secureChannel: SecureChannel,
) {

    /** Sends [text] to [phone] and stores it in the chat. Returns false if the SMS couldn't be sent. */
    suspend fun sendChatMessage(phone: String, text: String): Boolean {
        val body = text.trim()
        if (body.isEmpty()) return false
        return sendAndStore(phone, wire = body, stored = body)
    }

    /**
     * Sends a ride request. Exact points go encrypted when the rider's key is known, otherwise as
     * Plus Codes; our key is attached until the rider has it. Returns false if sending failed.
     */
    suspend fun sendRideRequest(
        phone: String,
        pickup: String,
        destination: String,
        pickupPoint: LatLng? = null,
        destinationPoint: LatLng? = null,
    ): Boolean {
        val sealedData = if (pickupPoint != null || destinationPoint != null) {
            secureChannel.seal(phone, PointPacking.packRidePoints(pickupPoint, destinationPoint), RideRequestSms.CRYPTO_CONTEXT)
        } else {
            null
        }
        val wire = RideRequestSms.encode(
            pickup = pickup,
            destination = destination,
            pickupPoint = pickupPoint.takeIf { sealedData == null },
            destinationPoint = destinationPoint.takeIf { sealedData == null },
            sealedPoints = sealedData,
            senderKeyLine = secureChannel.keyLineFor(phone),
        )
        val stored = RideRequestSms.encode(pickup, destination, pickupPoint, destinationPoint)
        return sendAndStore(phone, wire, stored, encrypted = sealedData != null)
    }

    /**
     * Tells the passenger how the ride is going (accepted, arrived, completed, cancelled).
     * "Accepted" carries our key, so the passenger can encrypt locations from then on.
     */
    suspend fun sendRideStatus(phone: String, status: RideStatus): Boolean {
        val keyLine = if (status == RideStatus.ACCEPTED) secureChannel.keyLineFor(phone) else null
        return sendAndStore(phone, RideStatusSms.encode(status, keyLine), RideStatusSms.encode(status))
    }

    /** Looks up the current location offline and sends it to [phone], encrypted when possible. */
    suspend fun shareLocation(phone: String): ShareLocationResult {
        val location = locationHelper.fetchOfflineLocation()
        if (!location.success) return ShareLocationResult.LocationUnavailable

        val shared = location.toSharedLocation()
        val sealedData = secureChannel.seal(phone, PointPacking.packLocation(shared), LocationSmsCodec.CRYPTO_CONTEXT)
        val wire = sealedData?.let { LocationSmsCodec.SEALED_PREFIX + it } ?: LocationSmsCodec.encode(shared)
        if (!sendAndStore(phone, wire, LocationSmsCodec.describe(shared), encrypted = sealedData != null)) {
            return ShareLocationResult.SendFailed
        }
        return ShareLocationResult.Sent(location)
    }

    /** Sends our public key; with [wantReply] the other phone answers with its key automatically. */
    suspend fun sendKey(phone: String, wantReply: Boolean): Boolean =
        sendAndStore(phone, SecureSms.encodeKeyMessage(secureChannel.myKeyText(), wantReply), SecureSms.NOTE_KEY_SENT)

    /** Shares a saved place (name, kind, Plus Code). Places are meant to be public, so not encrypted. */
    suspend fun sendPlace(phone: String, place: SharedPlace): Boolean {
        val text = PlaceSms.encode(place)
        return sendAndStore(phone, text, text)
    }

    private suspend fun sendAndStore(phone: String, wire: String, stored: String, encrypted: Boolean = false): Boolean {
        if (!sendSms(phone, wire)) return false
        messageRepository.insertMessage(MessageEntity.outgoing(to = phone, text = stored, encrypted = encrypted))
        return true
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
