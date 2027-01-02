package com.example.geoquiz.util

import com.example.geoquiz.domain.model.LatLng

/**
 * Decodes Google's "encoded polyline" format (precision 5), which routing services such as
 * OSRM use to send a route's shape compactly.
 * Format reference: https://developers.google.com/maps/documentation/utilities/polylinealgorithm
 */
object Polyline {

    fun decode(encoded: String, precision: Int = 5): List<LatLng> {
        val factor = Math.pow(10.0, precision.toDouble())
        val points = ArrayList<LatLng>()
        var index = 0
        var lat = 0
        var lon = 0
        while (index < encoded.length) {
            val (dLat, nextIndex) = readValue(encoded, index) ?: break
            val (dLon, afterLon) = readValue(encoded, nextIndex) ?: break
            index = afterLon
            lat += dLat
            lon += dLon
            points += LatLng(lat / factor, lon / factor)
        }
        return points
    }

    /** Reads one signed value; returns it and the index after it, or null if the text ends early. */
    private fun readValue(encoded: String, start: Int): Pair<Int, Int>? {
        var index = start
        var result = 0
        var shift = 0
        while (true) {
            if (index >= encoded.length) return null
            val b = encoded[index++].code - 63
            result = result or ((b and 0x1f) shl shift)
            shift += 5
            if (b < 0x20) break
        }
        val value = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
        return value to index
    }
}
