package com.example.geoquiz.util

import com.example.geoquiz.domain.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Expected values come from Google's reference implementation (Python `openlocationcode`). */
class PlusCodeTest {

    private val nakuru = LatLng(-0.2941, 36.11575)

    @Test
    fun encode_matchesReference() {
        assertEquals("6GFR0000+", PlusCode.encode(nakuru, 4))
        assertEquals("6GFRP448+", PlusCode.encode(nakuru, 8))
        assertEquals("6GFRP448+98", PlusCode.encode(nakuru, 10))
        assertEquals("6GFRP448+97", PlusCode.encode(-0.294101, 36.115749))
        assertEquals("6GFRP448+975", PlusCode.encode(-0.294101, 36.115749, 11))
    }

    @Test
    fun decode_givesTheSquare() {
        val area = PlusCode.decode("6GFRP448+98")!!
        assertEquals(-0.294125, area.southLatitude, 1e-9)
        assertEquals(36.11575, area.westLongitude, 1e-9)
        assertEquals(-0.294, area.northLatitude, 1e-9)
        assertEquals(36.115875, area.eastLongitude, 1e-9)
    }

    @Test
    fun shortenAndRecover_nearAReference() {
        val full = PlusCode.encode(nakuru)
        val short = PlusCode.shorten(full, LatLng(-0.30, 36.08))
        assertEquals("P448+98", short)
        assertEquals(full, PlusCode.recoverNearest(short, LatLng(-0.30, 36.08)))
        // Too far away to shorten.
        assertEquals(full, PlusCode.shorten(full, LatLng(-1.2864, 36.8172)))
    }

    @Test
    fun validity() {
        assertTrue(PlusCode.isFull("8FWC2345+G6"))
        assertTrue(PlusCode.isFull("8fwc2345+g6g"))
        assertTrue(PlusCode.isShort("WC2345+G6G"))
        assertTrue(PlusCode.isValid("6GCR0000+"))
        assertFalse(PlusCode.isValid("+"))
        assertFalse(PlusCode.isValid("8FWC2345+G"))
        assertFalse(PlusCode.isValid("0F000000+"))
        assertFalse(PlusCode.isFull("WC2345+G6G"))
    }

    @Test
    fun findIn_text() {
        assertEquals("PVJ8+9W", PlusCode.findIn("Pick me at pvj8+9w near the stage"))
        assertNull(PlusCode.findIn("Call 0712345678 or +254 712 345678"))
    }

    @Test
    fun toLatLng_fullOrShortWithReference() {
        val point = PlusCode.toLatLng("6GFRP448+98")!!
        assertEquals(-0.2940625, point.latitude, 1e-9)
        assertNull(PlusCode.toLatLng("P448+98"))
        assertEquals(point, PlusCode.toLatLng("P448+98", LatLng(-0.3, 36.08)))
    }
}
