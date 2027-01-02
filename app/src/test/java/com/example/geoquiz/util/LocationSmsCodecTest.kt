package com.example.geoquiz.util

import com.example.geoquiz.domain.model.LatLng
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class LocationSmsCodecTest {

    private val originalLocale: Locale = Locale.getDefault()

    @After
    fun restoreLocale() {
        Locale.setDefault(originalLocale)
    }

    private val nairobi = SharedLocation(
        latitude = -1.286389,
        longitude = 36.817223,
        accuracy = 25.5f,
        signalDbm = -85,
        timingAdvance = 3,
    )

    @Test
    fun encode_usesExpectedFormat() {
        assertEquals(
            "LOC|-1.286389,36.817223|acc:25.5|dbm:-85|ta:3",
            LocationSmsCodec.encode(nairobi),
        )
    }

    @Test
    fun encode_usesDotDecimals_evenWhenPhoneLanguageUsesCommas() {
        Locale.setDefault(Locale.GERMANY)
        val encoded = LocationSmsCodec.encode(nairobi)
        assertTrue(encoded, encoded.startsWith("LOC|-1.286389,36.817223|acc:25.5"))
    }

    @Test
    fun decode_readsWhatEncodeWrites() {
        val decoded = LocationSmsCodec.decode(LocationSmsCodec.encode(nairobi))
        assertNotNull(decoded)
        assertEquals(nairobi.latitude, decoded!!.latitude, 1e-6)
        assertEquals(nairobi.longitude, decoded.longitude, 1e-6)
        assertEquals(nairobi.accuracy, decoded.accuracy, 0.05f)
        assertEquals(nairobi.signalDbm, decoded.signalDbm)
        assertEquals(nairobi.timingAdvance, decoded.timingAdvance)
    }

    @Test
    fun decode_acceptsMessagesFromTheOldJavaVersion() {
        // The old app wrote "%f" (six decimals) with spaces trimmed the same way.
        val decoded = LocationSmsCodec.decode("LOC|0.514277,35.269780|acc:12.0|dbm:-999|ta:-1")
        assertNotNull(decoded)
        assertEquals(0.514277, decoded!!.latitude, 1e-6)
        assertEquals(-999, decoded.signalDbm)
        assertEquals(-1, decoded.timingAdvance)
    }

    @Test
    fun decode_rejectsMalformedMessages() {
        assertNull(LocationSmsCodec.decode("Hello rider"))
        assertNull(LocationSmsCodec.decode("LOC|abc,def|acc:1|dbm:1|ta:1"))
        assertNull(LocationSmsCodec.decode("LOC|1.0,2.0|acc:1"))
        assertNull(LocationSmsCodec.decode("LOC|1.0|acc:1|dbm:1|ta:1"))
    }

    @Test
    fun decode_rejectsImpossibleCoordinates() {
        assertNull(LocationSmsCodec.decode("LOC|95.0,10.0|acc:1.0|dbm:-80|ta:1"))
        assertNull(LocationSmsCodec.decode("LOC|10.0,190.0|acc:1.0|dbm:-80|ta:1"))
    }

    @Test
    fun isLocationMessage_onlyMatchesThePrefix() {
        assertTrue(LocationSmsCodec.isLocationMessage("LOC|1,2|acc:1|dbm:1|ta:1"))
        assertFalse(LocationSmsCodec.isLocationMessage("I'll send my LOC soon"))
    }

    @Test
    fun descriptionPoint_readsTheChatText() {
        val text = LocationSmsCodec.describe(SharedLocation(-0.16714, 35.96582, 25f, -85, 3))
        assertEquals(LatLng(-0.16714, 35.96582), LocationSmsCodec.descriptionPoint(text))
        assertEquals(null, LocationSmsCodec.descriptionPoint("Hello"))
    }
}
