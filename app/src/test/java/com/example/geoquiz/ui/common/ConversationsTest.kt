package com.example.geoquiz.ui.common

import com.example.geoquiz.data.local.database.MessageEntity
import com.example.geoquiz.data.local.database.RiderEntity
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.util.LocationSmsCodec
import com.example.geoquiz.util.RideRequestSms
import com.example.geoquiz.util.RideStatus
import com.example.geoquiz.util.RideStatusSms
import com.example.geoquiz.util.SharedLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationsTest {

    private val brian = RiderEntity("0712345678", "Brian M.", isAvailable = true)
    private val akinyi = RiderEntity("0722000111", "Akinyi W.", isAvailable = false)

    private var nextId = 1
    private fun incoming(from: String, text: String, at: Long) =
        MessageEntity.incoming(from, text, at).copy(id = nextId++)
    private fun outgoing(to: String, text: String, at: Long) =
        MessageEntity.outgoing(to, text, at).copy(id = nextId++)

    @Test
    fun riderRows_includeRidersWithoutMessages_newestActivityFirst() {
        val messages = listOf(incoming("+254712345678", "On my way", at = 100))

        val rows = buildRiderRows(listOf(akinyi, brian), messages, lastRead = emptyMap(), unreadBaseline = 0)

        assertEquals(listOf("Brian M.", "Akinyi W."), rows.map { it.name })
        assertEquals("On my way", rows[0].preview)
        assertEquals("", rows[1].preview)
        assertFalse(rows[1].isAvailable)
    }

    @Test
    fun chatRows_includeUnsavedRideContacts_andMatchInternationalForm() {
        val messages = listOf(
            outgoing("0712345678", "Hello", at = 10),
            incoming("+254712345678", "Hi", at = 20),
            incoming("+254733000210", RideRequestSms.encode("Main gate", ""), at = 30),
        )

        val rows = buildChatRows(listOf(brian), messages, lastRead = emptyMap(), unreadBaseline = 0)

        assertEquals(2, rows.size)
        assertEquals("+254733000210", rows[0].name)
        assertFalse(rows[0].isSavedRider)
        assertEquals("Brian M.", rows[1].name)
        assertEquals("0712345678", rows[1].phone)
    }

    @Test
    fun chatRows_leaveOutUnrelatedTexts() {
        val messages = listOf(
            incoming("MPESA", "Confirmed. You have received Ksh500", at = 10),
            incoming("+254700111222", "Are we still meeting for lunch?", at = 20),
            incoming("+254712345678", "On my way", at = 30),
        )

        val rows = buildChatRows(listOf(brian), messages, lastRead = emptyMap(), unreadBaseline = 0)

        assertEquals(listOf("Brian M."), rows.map { it.name })
        assertEquals(1, totalUnread(listOf(brian), messages, lastRead = emptyMap(), unreadBaseline = 0))
    }

    @Test
    fun unread_countsOnlyIncomingAfterLastReadAndBaseline() {
        val messages = listOf(
            incoming("0712345678", "old, before update", at = 5),
            incoming("0712345678", "read", at = 15),
            outgoing("0712345678", "mine", at = 25),
            incoming("0712345678", "new 1", at = 30),
            incoming("+254712345678", "new 2", at = 40),
        )
        val lastRead = mapOf("712345678" to 20L)

        val rows = buildChatRows(listOf(brian), messages, lastRead, unreadBaseline = 10)

        assertEquals(2, rows.single().unread)
        assertEquals(2, totalUnread(listOf(brian), messages, lastRead, unreadBaseline = 10))
    }

    @Test
    fun rideRequests_parseFields_andNoticeAttachedLocation() {
        val location = LocationSmsCodec.describe(SharedLocation(-0.16714, 35.96582, 25f, -85, 3))
        val messages = listOf(
            incoming("+254733000210", RideRequestSms.encode("Main gate", "Nakuru town"), at = 1_000),
            incoming("+254733000210", location, at = 2_000),
            incoming("0799000000", RideRequestSms.encode("Stage A", ""), at = 3_000),
            outgoing("0799000000", RideRequestSms.encode("ignored", "outgoing"), at = 4_000),
        )

        val requests = buildRideRequests(messages)

        assertEquals(2, requests.size)
        assertEquals("Stage A", requests[0].pickup)
        assertFalse(requests[0].hasLocation)
        assertEquals("Main gate", requests[1].pickup)
        assertEquals("Nakuru town", requests[1].destination)
        assertTrue(requests[1].hasLocation)
    }

    @Test
    fun preview_labelsSpecialMessages() {
        val request = outgoing("0712345678", RideRequestSms.encode("Main gate", ""), at = 1)
        assertEquals("You: Ride request · Pickup: Main gate", request.preview())

        val location = incoming("0712345678", LocationSmsCodec.describe(SharedLocation(1.0, 2.0, 3f, -80, 1)), at = 2)
        assertTrue(location.preview().startsWith("Location: 1.00000, 2.00000"))
    }

    @Test
    fun rideRequests_carryPinnedPoints_orFallBackToSentLocation() {
        val pinned = LatLng(-0.2831, 36.0667)
        val sent = LocationSmsCodec.describe(SharedLocation(-0.16714, 35.96582, 25f, -85, 3))
        val messages = listOf(
            incoming("0712345678", RideRequestSms.encode("Pinned on map", "Town", pinned, null), at = 1_000),
            incoming("0722000111", RideRequestSms.encode("Main gate", ""), at = 2_000),
            incoming("0722000111", sent, at = 3_000),
        )

        val requests = buildRideRequests(messages)

        assertEquals(LatLng(-0.16714, 35.96582), requests[0].pickupPoint)
        assertTrue(requests[0].hasLocation)
        assertEquals(pinned.latitude, requests[1].pickupPoint!!.latitude, 0.0001)
        assertEquals(pinned.longitude, requests[1].pickupPoint!!.longitude, 0.0001)
        assertTrue(requests[1].hasLocation)
        assertEquals(null, requests[1].destinationPoint)
    }

    @Test
    fun preview_showsRideStatusLabels() {
        val accepted = incoming("0712345678", RideStatusSms.encode(RideStatus.ACCEPTED), at = 5)
        assertEquals("Ride accepted", accepted.preview())
    }
}
