package com.example.geoquiz.ui.common

import com.example.geoquiz.data.local.database.MessageEntity
import com.example.geoquiz.data.local.database.RiderEntity
import com.example.geoquiz.data.local.database.contact
import com.example.geoquiz.data.local.database.isOutgoing
import com.example.geoquiz.data.sms.SmsRelevance
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.util.LocationSmsCodec
import com.example.geoquiz.util.PlaceSms
import com.example.geoquiz.util.RideRequestSms
import com.example.geoquiz.util.RideStatusSms
import com.example.geoquiz.util.phoneKey
import com.example.geoquiz.util.samePhoneNumber

/** One row in the Riders or Chats lists. */
data class Conversation(
    val phone: String,
    val name: String,
    val isSavedRider: Boolean,
    val isAvailable: Boolean,
    /** One-line preview of the latest message, or empty when there are none. */
    val preview: String,
    /** Time of the latest message, or 0 when there are none. */
    val lastTimestamp: Long,
    val unread: Int,
)

/** An incoming ride request, for the rider's Requests tab and the pinned card in a chat. */
data class RideRequest(
    val id: Int,
    val phone: String,
    val name: String,
    val pickup: String,
    val destination: String,
    val timestamp: Long,
    /** True when the passenger pinned the pickup or sent their location around the same time. */
    val hasLocation: Boolean,
    /** Exact pickup point, from the request itself or a location sent with it. */
    val pickupPoint: LatLng? = null,
    val destinationPoint: LatLng? = null,
)

/** Saved riders, with their latest message and unread count; for the passenger's Riders tab. */
fun buildRiderRows(
    riders: List<RiderEntity>,
    messages: List<MessageEntity>,
    lastRead: Map<String, Long>,
    unreadBaseline: Long,
): List<Conversation> {
    val threads = messages.groupBy { phoneKey(it.contact) }
    return riders
        .map { rider ->
            val thread = threads[phoneKey(rider.phoneNumber)].orEmpty()
            conversationOf(
                phone = rider.phoneNumber,
                name = rider.displayName(),
                isSavedRider = true,
                isAvailable = rider.isAvailable,
                thread = thread,
                readSince = maxOf(unreadBaseline, lastRead[phoneKey(rider.phoneNumber)] ?: 0L),
            )
        }
        .sortedWith(compareByDescending<Conversation> { it.lastTimestamp }.thenBy { it.name.lowercase() })
}

/**
 * Ride conversations, newest first, saved rider or not; for the Chats tab.
 * Texts from unrelated senders (banks, M-Pesa, friends) are left out: see [SmsRelevance].
 */
fun buildChatRows(
    riders: List<RiderEntity>,
    messages: List<MessageEntity>,
    lastRead: Map<String, Long>,
    unreadBaseline: Long,
): List<Conversation> {
    val ridersByKey = riders.associateBy { phoneKey(it.phoneNumber) }
    val known = SmsRelevance.knownContactKeys(riders, messages)
    return messages
        .groupBy { phoneKey(it.contact) }
        .filterKeys { it in known }
        .map { (key, thread) ->
            val rider = ridersByKey[key]
            val phone = rider?.phoneNumber ?: thread.last().contact
            conversationOf(
                phone = phone,
                name = rider?.displayName() ?: phone,
                isSavedRider = rider != null,
                isAvailable = rider?.isAvailable ?: true,
                thread = thread,
                readSince = maxOf(unreadBaseline, lastRead[key] ?: 0L),
            )
        }
        .sortedByDescending { it.lastTimestamp }
}

/** Total unread messages across the ride conversations, for the Chats tab badge. */
fun totalUnread(
    riders: List<RiderEntity>,
    messages: List<MessageEntity>,
    lastRead: Map<String, Long>,
    unreadBaseline: Long,
): Int {
    val known = SmsRelevance.knownContactKeys(riders, messages)
    return messages.count { message ->
        val key = phoneKey(message.contact)
        !message.isOutgoing &&
            key in known &&
            message.timestamp > maxOf(unreadBaseline, lastRead[key] ?: 0L)
    }
}

/** Incoming ride requests, newest first. */
fun buildRideRequests(messages: List<MessageEntity>, riders: List<RiderEntity> = emptyList()): List<RideRequest> {
    val incoming = messages.filter { !it.isOutgoing }
    return incoming
        .filter { RideRequestSms.isRideRequest(it.message) }
        .sortedByDescending { it.timestamp }
        .map { message ->
            val details = RideRequestSms.parse(message.message)
            val sentLocation = incoming
                .filter { other ->
                    samePhoneNumber(other.sender, message.sender) &&
                        LocationSmsCodec.isDescription(other.message) &&
                        kotlin.math.abs(other.timestamp - message.timestamp) <= LOCATION_WINDOW_MS
                }
                .minByOrNull { kotlin.math.abs(it.timestamp - message.timestamp) }
                ?.let { LocationSmsCodec.descriptionPoint(it.message) }
            val pickupPoint = details?.pickupPoint ?: sentLocation
            RideRequest(
                id = message.id,
                phone = message.sender,
                name = riders.firstOrNull { samePhoneNumber(it.phoneNumber, message.sender) }?.displayName()
                    ?: message.sender,
                pickup = details?.pickup.orEmpty(),
                destination = details?.destination.orEmpty(),
                timestamp = message.timestamp,
                hasLocation = pickupPoint != null,
                pickupPoint = pickupPoint,
                destinationPoint = details?.destinationPoint,
            )
        }
}

/** One-line preview of a message for lists. */
fun MessageEntity.preview(): String {
    val status = RideStatusSms.parse(message)
    val body = when {
        status != null -> status.label
        PlaceSms.isPlace(message) -> "Place · " + (PlaceSms.parse(message)?.name ?: "")
        RideRequestSms.isRideRequest(message) -> "Ride request · " + RideRequestSms.summary(message)
        LocationSmsCodec.isDescription(message) -> "Location: " + LocationSmsCodec.descriptionDetails(message)
        else -> message
    }
    val oneLine = body.lines().joinToString(" ").trim()
    return if (isOutgoing) "You: $oneLine" else oneLine
}

fun RiderEntity.displayName(): String = name?.takeIf { it.isNotBlank() } ?: phoneNumber

private fun conversationOf(
    phone: String,
    name: String,
    isSavedRider: Boolean,
    isAvailable: Boolean,
    thread: List<MessageEntity>,
    readSince: Long,
): Conversation {
    val latest = thread.maxByOrNull { it.timestamp }
    return Conversation(
        phone = phone,
        name = name,
        isSavedRider = isSavedRider,
        isAvailable = isAvailable,
        preview = latest?.preview().orEmpty(),
        lastTimestamp = latest?.timestamp ?: 0L,
        unread = thread.count { !it.isOutgoing && it.timestamp > readSince },
    )
}

private const val LOCATION_WINDOW_MS = 10 * 60 * 1000L
