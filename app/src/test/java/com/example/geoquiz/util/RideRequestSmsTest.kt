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
    fun coordinates_roundTrip_andStayOutOfSummary() {
        val pickup = LatLng(-0.16714, 35.96582)
        val dropoff = LatLng(-0.28333, 36.06667)
        val sms = RideRequestSms.encode("Main gate", "Nakuru town", pickup, dropoff)

        assertEquals(
            "RIDE REQUEST\nPickup: Main gate\nDestination: Nakuru town\nP: -0.167140,35.965820\nD: -0.283330,36.066670",
            sms,
        )
        assertEquals(RideRequestDetails("Main gate", "Nakuru town", pickup, dropoff), RideRequestSms.parse(sms))
        assertEquals("Pickup: Main gate · Destination: Nakuru town", RideRequestSms.summary(sms))
    }

    @Test
    fun parse_ignoresBrokenCoordinates() {
        val details = RideRequestSms.parse("RIDE REQUEST\nPickup: Stage A\nP: nowhere")
        assertEquals(RideRequestDetails("Stage A", ""), details)
    }
}
