package com.example.geoquiz.util

import com.example.geoquiz.domain.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RideRequestSmsTest {

    @Test
    fun encode_includesPickupAndDestination() {
        assertEquals(
            "RIDE REQUEST\nPickup: Stage A\nDestination: Campus gate",
            RideRequestSms.encode(" Stage A ", "Campus gate"),
        )
    }

    @Test
    fun encode_skipsEmptyDestination() {
        assertEquals("RIDE REQUEST\nPickup: Stage A", RideRequestSms.encode("Stage A", "  "))
    }

    @Test
    fun recognisesRequests() {
        assertTrue(RideRequestSms.isRideRequest(RideRequestSms.encode("A", "B")))
        assertFalse(RideRequestSms.isRideRequest("Where are you?"))
    }

    @Test
    fun parse_readsBothFields() {
        val details = RideRequestSms.parse(RideRequestSms.encode("Main gate", "Nakuru town"))
        assertEquals(RideRequestDetails("Main gate", "Nakuru town"), details)
    }

    @Test
    fun parse_handlesMissingDestinationAndOtherMessages() {
        assertEquals(RideRequestDetails("Stage A", ""), RideRequestSms.parse("RIDE REQUEST\nPickup: Stage A"))
        assertNull(RideRequestSms.parse("Hello"))
    }

    @Test
    fun summary_isOneLine() {
        assertEquals(
            "Pickup: Stage A · Destination: Campus gate",
            RideRequestSms.summary(RideRequestSms.encode("Stage A", "Campus gate")),
        )
    }

    @Test
    fun points_travelAsPlusCodes_andStayOutOfSummary() {
        val pickup = LatLng(-0.294101, 36.115749)
        val dropoff = LatLng(-0.303099, 36.080025)
        val sms = RideRequestSms.encode("Main gate", "Nakuru town", pickup, dropoff)

        assertEquals(
            "RIDE REQUEST\nPickup: Main gate\nDestination: Nakuru town\nP: 6GFRP448+97\nD: 6GFRM3WJ+Q2",
            sms,
        )
        val details = RideRequestSms.parse(sms)!!
        // A 10-digit Plus Code is a ~14 m square; its centre is within ~10 m of the point.
        assertEquals(pickup.latitude, details.pickupPoint!!.latitude, 0.0001)
        assertEquals(dropoff.longitude, details.destinationPoint!!.longitude, 0.0001)
        assertEquals("Pickup: Main gate · Destination: Nakuru town", RideRequestSms.summary(sms))
    }

    @Test
    fun parse_stillReadsLatLonFromOlderVersions() {
        val details = RideRequestSms.parse("RIDE REQUEST\nPickup: A\nP: -0.167140,35.965820")!!
        assertEquals(LatLng(-0.16714, 35.96582), details.pickupPoint)
    }

    @Test
    fun sealedPoints_andKeyLine() {
        val key = "A".repeat(43)
        val sms = RideRequestSms.encode("Gate", "", sealedPoints = "SEALED", senderKeyLine = "K: $key")
        assertEquals("RIDE REQUEST\nPickup: Gate\nE: SEALED\nK: $key", sms)
        assertEquals("SEALED", RideRequestSms.parse(sms)!!.sealedPoints)
        assertEquals("Pickup: Gate", RideRequestSms.summary(sms))
    }

    @Test
    fun parse_ignoresBrokenCoordinates() {
        val details = RideRequestSms.parse("RIDE REQUEST\nPickup: Stage A\nP: nowhere")
        assertEquals(RideRequestDetails("Stage A", ""), details)
    }
}
