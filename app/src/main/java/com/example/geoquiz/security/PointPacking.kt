package com.example.geoquiz.security

import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.util.SharedLocation
import java.nio.ByteBuffer
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Compact binary forms of points and locations, so that encrypted SMS stay short.
 * Coordinates are stored as whole millionths of a degree (about 11 cm), big-endian.
 */
object PointPacking {

    private const val MICRO = 1_000_000.0
    private const val HAS_PICKUP = 1
    private const val HAS_DROPOFF = 2

    /** Pickup and/or drop-off point of a ride request: 1 flag byte + 8 bytes per point. */
    fun packRidePoints(pickup: LatLng?, dropoff: LatLng?): ByteArray {
        val flags = (if (pickup != null) HAS_PICKUP else 0) or (if (dropoff != null) HAS_DROPOFF else 0)
        val buffer = ByteBuffer.allocate(1 + 8 * Integer.bitCount(flags))
        buffer.put(flags.toByte())
        pickup?.let { buffer.putPoint(it) }
        dropoff?.let { buffer.putPoint(it) }
        return buffer.array()
    }

    fun unpackRidePoints(bytes: ByteArray): Pair<LatLng?, LatLng?>? {
        if (bytes.isEmpty()) return null
        val flags = bytes[0].toInt()
        if (flags and 3.inv() != 0 || bytes.size != 1 + 8 * Integer.bitCount(flags)) return null
        val buffer = ByteBuffer.wrap(bytes, 1, bytes.size - 1)
        val pickup = if (flags and HAS_PICKUP != 0) buffer.getPoint() ?: return null else null
        val dropoff = if (flags and HAS_DROPOFF != 0) buffer.getPoint() ?: return null else null
        return pickup to dropoff
    }

    /** A shared location: point, accuracy (m), signal (dBm) and timing advance: 14 bytes. */
    fun packLocation(location: SharedLocation): ByteArray = ByteBuffer.allocate(14).apply {
        putInt((location.latitude * MICRO).roundToLong().toInt())
        putInt((location.longitude * MICRO).roundToLong().toInt())
        putShort(location.accuracy.roundToInt().coerceIn(0, 65_535).toShort())
        putShort(location.signalDbm.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
        putShort(location.timingAdvance.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
    }.array()

    fun unpackLocation(bytes: ByteArray): SharedLocation? {
        if (bytes.size != 14) return null
        val buffer = ByteBuffer.wrap(bytes)
        val latitude = buffer.int / MICRO
        val longitude = buffer.int / MICRO
        val accuracy = (buffer.short.toInt() and 0xFFFF).toFloat()
        val dbm = buffer.short.toInt()
        val ta = buffer.short.toInt()
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
        return SharedLocation(latitude, longitude, accuracy, dbm, ta)
    }

    private fun ByteBuffer.putPoint(point: LatLng) {
        putInt((point.latitude * MICRO).roundToLong().toInt())
        putInt((point.longitude * MICRO).roundToLong().toInt())
    }

    private fun ByteBuffer.getPoint(): LatLng? = LatLng(int / MICRO, int / MICRO).takeIf { it.isValid }
}
