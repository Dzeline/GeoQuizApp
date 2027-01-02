package com.example.geoquiz.lab

import com.example.geoquiz.domain.model.GeoMath
import com.example.geoquiz.domain.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FingerprintLocatorTest {

    private val base = LatLng(-0.2941, 36.1157)
    private fun offset(northM: Double, eastM: Double) =
        LatLng(base.latitude + northM / 111_320.0, base.longitude + eastM / 111_320.0)

    private val fingerprints = listOf(
        Fingerprint("gate", offset(0.0, 0.0), mapOf("LTE:1" to -80, "LTE:2" to -95), mapOf("aa" to -50, "bb" to -70)),
        Fingerprint("shop", offset(0.0, 60.0), mapOf("LTE:1" to -85, "LTE:2" to -90), mapOf("bb" to -55, "cc" to -60)),
        Fingerprint("church", offset(300.0, 0.0), mapOf("LTE:3" to -75), mapOf("dd" to -45)),
    )

    @Test
    fun wifiMatch_landsNearTheRightSpot() {
        val estimate = FingerprintLocator.estimate(mapOf("LTE:1" to -81), mapOf("aa" to -52, "bb" to -68), fingerprints)!!
        assertEquals(EstimateMethod.WIFI, estimate.method)
        assertEquals("gate", estimate.matches.first().fingerprint.label)
        assertTrue(GeoMath.distanceMeters(estimate.point, fingerprints[0].point) < 20)
    }

    @Test
    fun cellOnlyMatch_hasAWideRadius() {
        val estimate = FingerprintLocator.estimate(mapOf("LTE:3" to -77), emptyMap(), fingerprints)!!
        assertEquals(EstimateMethod.CELL, estimate.method)
        assertTrue(estimate.radiusMeters >= 150)
    }

    @Test
    fun nothingInCommon_noEstimate() {
        assertNull(FingerprintLocator.estimate(mapOf("X" to -70), emptyMap(), fingerprints))
    }

    @Test
    fun codec_roundTrip() {
        val cells = listOf(CellReading("LTE", "LTE:639-02:1:2", -80))
        val wifi = listOf(WifiReading("AA:BB:CC:DD:EE:FF", "Home", -50, 2412))
        assertEquals(mapOf("LTE:639-02:1:2" to -80), SignalCodec.decode(SignalCodec.encodeCells(cells)))
        assertEquals(mapOf("aa:bb:cc:dd:ee:ff" to -50), SignalCodec.decode(SignalCodec.encodeWifi(wifi)))
    }
}
