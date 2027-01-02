package com.example.geoquiz.security

import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.util.SharedLocation
import com.google.crypto.tink.subtle.X25519
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class CryptoTest {

    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun base64Url_matchesJava() {
        val random = Random(1)
        repeat(100) { length ->
            val bytes = ByteArray(length).also(random::nextBytes)
            val expected = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
            assertEquals(expected, Base64Url.encode(bytes))
            assertArrayEquals(bytes, Base64Url.decode(expected))
        }
        assertNull(Base64Url.decode("ab*d"))
    }

    @Test
    fun hkdf_rfc5869TestCase1() {
        val okm = CryptoBox.hkdfSha256(hex("0b".repeat(22)), hex("000102030405060708090a0b0c"), hex("f0f1f2f3f4f5f6f7f8f9"), 42)
        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
            okm.joinToString("") { "%02x".format(it) },
        )
    }

    @Test
    fun twoPhones_deriveTheSameKey_andOpenEachOthersMessages() {
        val alicePrivate = X25519.generatePrivateKey()
        val bobPrivate = X25519.generatePrivateKey()
        val alicePublic = X25519.publicFromPrivate(alicePrivate)
        val bobPublic = X25519.publicFromPrivate(bobPrivate)

        val aliceKey = CryptoBox.deriveKey(X25519.computeSharedSecret(alicePrivate, bobPublic), alicePublic, bobPublic)
        val bobKey = CryptoBox.deriveKey(X25519.computeSharedSecret(bobPrivate, alicePublic), bobPublic, alicePublic)
        assertArrayEquals(aliceKey, bobKey)
        assertEquals(CryptoBox.safetyCode(alicePublic, bobPublic), CryptoBox.safetyCode(bobPublic, alicePublic))

        val location = SharedLocation(-0.294101, 36.115749, 16f, -100, 3)
        val wire = Base64Url.encode(CryptoBox.seal(aliceKey, PointPacking.packLocation(location), "LOC"))
        assertTrue("one SMS", ("LOC#" + wire).length <= 160)

        val opened = PointPacking.unpackLocation(CryptoBox.open(bobKey, Base64Url.decode(wire)!!, "LOC")!!)!!
        assertEquals(location.latitude, opened.latitude, 1e-6)
        assertEquals(location.longitude, opened.longitude, 1e-6)
        assertEquals(16f, opened.accuracy)
        assertEquals(-100, opened.signalDbm)
        assertEquals(3, opened.timingAdvance)
    }

    @Test
    fun open_rejectsWrongContextTamperingAndOtherKeys() {
        val key = ByteArray(32) { it.toByte() }
        val sealedData = CryptoBox.seal(key, byteArrayOf(1, 2, 3), "LOC")
        assertNotNull(CryptoBox.open(key, sealedData, "LOC"))
        assertNull(CryptoBox.open(key, sealedData, "RIDE REQUEST"))
        assertNull(CryptoBox.open(key, sealedData.copyOf().also { it[14] = (it[14] + 1).toByte() }, "LOC"))
        assertNull(CryptoBox.open(ByteArray(32), sealedData, "LOC"))
    }

    @Test
    fun ridePoints_packAndUnpack() {
        val pickup = LatLng(-0.2941, 36.1157)
        val (p, d) = PointPacking.unpackRidePoints(PointPacking.packRidePoints(pickup, null))!!
        assertEquals(pickup.latitude, p!!.latitude, 1e-6)
        assertNull(d)
        assertNull(PointPacking.unpackRidePoints(byteArrayOf(4)))
    }

    @Test
    fun keyLines_andKeyMessages() {
        val key = "A".repeat(43)
        val body = "RIDE ACCEPTED\nI'm on my way.\n" + SecureSms.keyLine(key)
        assertEquals(key, SecureSms.extractKey(body))
        assertEquals("RIDE ACCEPTED\nI'm on my way.", SecureSms.stripKey(body))
        assertNull(SecureSms.extractKey("K: tooShort"))
        assertEquals(key to true, SecureSms.parseKeyMessage(SecureSms.encodeKeyMessage(key, wantReply = true)))
        assertEquals(key to false, SecureSms.parseKeyMessage(SecureSms.encodeKeyMessage(key, wantReply = false)))
    }
}
