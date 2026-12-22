package com.example.geoquiz.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumbersTest {

    @Test
    fun localAndInternationalFormsMatch() {
        assertTrue(samePhoneNumber("+254712345678", "0712345678"))
        assertTrue(samePhoneNumber("254 712 345 678", "0712-345-678"))
    }

    @Test
    fun differentNumbersDoNotMatch() {
        assertFalse(samePhoneNumber("0712345678", "0712345679"))
    }

    @Test
    fun shortCodesAndNamesAreComparedAsTyped() {
        assertTrue(samePhoneNumber("Safaricom", "safaricom"))
        assertFalse(samePhoneNumber("100", "2100"))
        assertEquals("100", phoneKey(" 100 "))
    }

    @Test
    fun nullNeverMatches() {
        assertFalse(samePhoneNumber(null, "0712345678"))
        assertEquals("", phoneKey(null))
    }
}
