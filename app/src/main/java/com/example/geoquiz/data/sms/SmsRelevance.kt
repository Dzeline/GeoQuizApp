package com.example.geoquiz.data.sms

import com.example.geoquiz.data.local.database.MessageEntity
import com.example.geoquiz.data.local.database.RiderEntity
import com.example.geoquiz.data.local.database.contact
import com.example.geoquiz.data.local.database.isOutgoing
import com.example.geoquiz.security.SecureSms
import com.example.geoquiz.util.LocationSmsCodec
import com.example.geoquiz.util.PlaceSms
import com.example.geoquiz.util.RideRequestSms
import com.example.geoquiz.util.RideStatusSms
import com.example.geoquiz.util.phoneKey

/**
 * Decides which SMS belong in the app. The phone receives every text (bank alerts, M-Pesa,
 * personal chats), but the app only keeps ride conversations:
 *
 * - messages in the app's own formats (ride requests, shared locations), from anyone;
 * - any other text only from a saved rider, or from someone this phone already messaged
 *   or exchanged a ride request / location with in the app.
 */
object SmsRelevance {

    /** Ride requests and statuses, locations, keys and places: formats only this app sends. */
    fun isAppMessage(body: String): Boolean =
        RideRequestSms.isRideRequest(body) ||
            RideStatusSms.parse(body) != null ||
            LocationSmsCodec.isLocationMessage(body) ||
            LocationSmsCodec.isSealedLocation(body) ||
            LocationSmsCodec.isDescription(body) ||
            SecureSms.isKeyMessage(body) ||
            SecureSms.isNote(body) ||
            PlaceSms.isPlace(body)

    /** Phone keys (see [phoneKey]) of contacts whose ordinary texts belong in the app. */
    fun knownContactKeys(riders: List<RiderEntity>, messages: List<MessageEntity>): Set<String> {
        val riderKeys = riders.map { phoneKey(it.phoneNumber) }
        val conversationKeys = messages
            .filter { it.isOutgoing || isAppMessage(it.message) }
            .map { phoneKey(it.contact) }
        return (riderKeys + conversationKeys).filter { it.isNotEmpty() }.toSet()
    }

    /** True when an incoming SMS from [sender] should be saved in the app. */
    fun shouldSave(sender: String, body: String, knownContactKeys: Set<String>): Boolean =
        isAppMessage(body) || phoneKey(sender) in knownContactKeys
}
