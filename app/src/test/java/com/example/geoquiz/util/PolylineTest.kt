package com.example.geoquiz.util

import com.example.geoquiz.domain.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PolylineTest {

    @Test
    fun decode_referenceExample() {
        // The worked example from Google's polyline algorithm page.
        val points = Polyline.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, points.size)
        assertClose(LatLng(38.5, -120.2), points[0])
        assertClose(LatLng(40.7, -120.95), points[1])
        assertClose(LatLng(43.252, -126.453), points[2])
    }

    @Test
    fun decode_emptyOrCutOff_doesNotCrash() {
        assertTrue(Polyline.decode("").isEmpty())
        assertEquals(1, Polyline.decode("_p~iF~ps|U_ulL").size)
    }

    private fun assertClose(expected: LatLng, actual: LatLng) {
        assertEquals(expected.latitude, actual.latitude, 1e-5)
        assertEquals(expected.longitude, actual.longitude, 1e-5)
    }
}
