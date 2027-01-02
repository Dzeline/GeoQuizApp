package com.example.geoquiz.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeoMathTest {

    private val nairobiCbd = LatLng(-1.286389, 36.817223)
    private val nakuru = LatLng(-0.303099, 36.080025)

    @Test
    fun distance_nairobiToNakuru_isAbout136Km() {
        val km = GeoMath.distanceMeters(nairobiCbd, nakuru) / 1_000
        assertEquals(136.0, km, 3.0)
    }

    @Test
    fun distance_toSamePoint_isZero() {
        assertEquals(0.0, GeoMath.distanceMeters(nakuru, nakuru), 0.001)
    }

    @Test
    fun bearing_pointsTheRightWay() {
        val origin = LatLng(-1.0, 36.0)
        assertEquals(0.0, GeoMath.bearingDegrees(origin, LatLng(-0.9, 36.0)), 0.5)
        assertEquals(90.0, GeoMath.bearingDegrees(origin, LatLng(-1.0, 36.1)), 0.5)
        assertEquals(180.0, GeoMath.bearingDegrees(origin, LatLng(-1.1, 36.0)), 0.5)
        assertEquals(270.0, GeoMath.bearingDegrees(origin, LatLng(-1.0, 35.9)), 0.5)
        // Nakuru is north-west of Nairobi.
        assertEquals("NW", GeoMath.compassDirection(GeoMath.bearingDegrees(nairobiCbd, nakuru)))
    }

    @Test
    fun compassDirection_wrapsAroundNorth() {
        assertEquals("N", GeoMath.compassDirection(0.0))
        assertEquals("N", GeoMath.compassDirection(350.0))
        assertEquals("NE", GeoMath.compassDirection(44.0))
        assertEquals("S", GeoMath.compassDirection(180.0))
    }

    @Test
    fun formatting() {
        assertEquals("850 m", GeoMath.formatDistance(847.0))
        assertEquals("2.4 km", GeoMath.formatDistance(2_400.0))
        assertEquals("1 min", GeoMath.formatDuration(10.0))
        assertEquals("12 min", GeoMath.formatDuration(720.0))
        assertEquals("1 h 05 min", GeoMath.formatDuration(3_900.0))
    }

    @Test
    fun latLng_parse_acceptsSpacesAndRejectsBadPoints() {
        assertEquals(LatLng(-1.5, 36.25), LatLng.parse(" -1.5 , 36.25 "))
        assertNull(LatLng.parse("91,0"))
        assertNull(LatLng.parse("0,0"))
        assertNull(LatLng.parse("1.2"))
        assertNull(LatLng.parse("abc,def"))
        assertNull(LatLng.parse(null))
    }

    @Test
    fun latLng_shortString_alwaysUsesDotDecimals() {
        assertEquals("-1.286389,36.817223", nairobiCbd.toShortString())
    }
}
