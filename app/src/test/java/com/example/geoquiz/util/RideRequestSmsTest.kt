package com.example.geoquiz.util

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
}
