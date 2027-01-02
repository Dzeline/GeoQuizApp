package com.example.geoquiz.util

import com.example.geoquiz.domain.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceSmsTest {

    @Test
    fun roundTrip() {
        val place = SharedPlace("Free Area Stage", PlaceKind.STAGE, LatLng(-0.294101, 36.115749), "Opposite the church")
        val sms = PlaceSms.encode(place)
        assertEquals("PLACE\nName: Free Area Stage\nKind: stage\nAt: 6GFRP448+975\nNote: Opposite the church", sms)
        val back = PlaceSms.parse(sms)!!
        assertEquals(place.name, back.name)
        assertEquals(PlaceKind.STAGE, back.kind)
        assertEquals(place.point.latitude, back.point.latitude, 0.00005)
        assertEquals(place.note, back.note)
    }

    @Test
    fun ordinaryTextIsNotAPlace() {
        assertNull(PlaceSms.parse("PLACE of worship is closed today"))
        assertEquals(PlaceKind.OTHER, PlaceKind.fromCode("unknown"))
    }
}
