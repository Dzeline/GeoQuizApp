package com.example.geoquiz.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RideStatusSmsTest {

    @Test
    fun everyStatus_roundTrips() {
        RideStatus.entries.forEach { status ->
            assertEquals(status, RideStatusSms.parse(RideStatusSms.encode(status)))
        }
    }

    @Test
    fun parse_ignoresCaseAndLeadingSpace_andOtherTexts() {
        assertEquals(RideStatus.ARRIVED, RideStatusSms.parse("  rider arrived\nI'm at the pickup point."))
        assertNull(RideStatusSms.parse("Ride accepted? Let me know"))
        assertNull(RideStatusSms.parse(RideRequestSms.encode("Main gate", "")))
    }
}
