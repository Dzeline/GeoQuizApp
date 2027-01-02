package com.example.geoquiz.data.sms

import com.example.geoquiz.data.local.database.MessageEntity
import com.example.geoquiz.data.local.database.RiderEntity
import com.example.geoquiz.util.LocationSmsCodec
import com.example.geoquiz.util.RideRequestSms
import com.example.geoquiz.util.RideStatus
import com.example.geoquiz.util.RideStatusSms
import com.example.geoquiz.util.SharedLocation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsRelevanceTest {

    private val brian = RiderEntity("0712345678", "Brian M.", isAvailable = true)

    @Test
    fun savedRiders_areKnown_inEitherNumberFormat() {
        val known = SmsRelevance.knownContactKeys(listOf(brian), emptyList())
        assertTrue(SmsRelevance.shouldSave("+254712345678", "Where are you?", known))
    }

    @Test
    fun unrelatedSenders_areIgnored() {
        val known = SmsRelevance.knownContactKeys(listOf(brian), emptyList())
        assertFalse(SmsRelevance.shouldSave("MPESA", "Confirmed. Ksh500 received", known))
        assertFalse(SmsRelevance.shouldSave("+254700111222", "Lunch tomorrow?", known))
    }

    @Test
    fun appMessages_areAlwaysKept() {
        val known = emptySet<String>()
        assertTrue(SmsRelevance.shouldSave("+254733000210", RideRequestSms.encode("Main gate", ""), known))
        val location = LocationSmsCodec.encode(SharedLocation(-1.28, 36.81, 20f, -80, 2))
        assertTrue(SmsRelevance.shouldSave("+254733000210", location, known))
        assertTrue(SmsRelevance.shouldSave("+254733000210", RideStatusSms.encode(RideStatus.ACCEPTED), known))
        assertTrue(SmsRelevance.shouldSave("+254733000210", "LOC#abcdef", known))
        assertTrue(SmsRelevance.shouldSave("+254733000210", "GEOQUIZ KEY\nK: " + "A".repeat(43), known))
        assertTrue(SmsRelevance.shouldSave("+254733000210", "PLACE\nName: Stage\nAt: 6GFRP448+98", known))
    }

    @Test
    fun peopleYouMessaged_orWhoSentARideRequest_becomeKnown() {
        val messages = listOf(
            MessageEntity.outgoing(to = "0799000000", text = "Hi, are you free?", timestamp = 1),
            MessageEntity.incoming(from = "+254733000210", text = RideRequestSms.encode("Stage A", ""), timestamp = 2),
        )
        val known = SmsRelevance.knownContactKeys(emptyList(), messages)

        assertTrue(SmsRelevance.shouldSave("+254799000000", "Yes, coming", known))
        assertTrue(SmsRelevance.shouldSave("0733000210", "I'm at the gate", known))
        assertFalse(SmsRelevance.shouldSave("0711999888", "Random text", known))
    }
}
