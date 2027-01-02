package com.example.geoquiz.domain.model

import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A point on the Earth in decimal degrees (WGS84, as used by GPS and OpenStreetMap). */
data class LatLng(val latitude: Double, val longitude: Double) {

    val isValid: Boolean
        get() = latitude in -90.0..90.0 && longitude in -180.0..180.0 && !(latitude == 0.0 && longitude == 0.0)

    /** "-1.286389,36.817223", the form used inside SMS and map links. */
    fun toShortString(): String = String.format(Locale.US, "%.6f,%.6f", latitude, longitude)

    companion object {
        /** Parses "lat,lon" (spaces allowed); null if it isn't a valid point. */
        fun parse(text: String?): LatLng? {
            if (text == null) return null
            val parts = text.split(",")
            if (parts.size != 2) return null
            val lat = parts[0].trim().toDoubleOrNull() ?: return null
            val lon = parts[1].trim().toDoubleOrNull() ?: return null
            return LatLng(lat, lon).takeIf { it.isValid }
        }
    }
}

/** Distance and direction helpers. Good to a few metres over city distances. */
object GeoMath {

    private const val EARTH_RADIUS_M = 6_371_000.0

    /** Great-circle ("as the crow flies") distance in metres. */
    fun distanceMeters(a: LatLng, b: LatLng): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2) * sin(dLat / 2) + cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_M * atan2(sqrt(h), sqrt(1 - h))
    }

    /** Compass bearing from [from] to [to], 0–360° clockwise from north. */
    fun bearingDegrees(from: LatLng, to: LatLng): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /** "N", "NE", "E" … for a bearing. */
    fun compassDirection(bearing: Double): String {
        val names = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        return names[((bearing + 22.5) / 45).toInt() % 8]
    }

    /** "850 m" or "2.4 km". */
    fun formatDistance(meters: Double): String = when {
        meters < 1_000 -> "${(meters / 10).roundToInt() * 10} m"
        else -> String.format(Locale.US, "%.1f km", meters / 1_000)
    }

    /** "4 min" or "1 h 05 min". */
    fun formatDuration(seconds: Double): String {
        val minutes = (seconds / 60).roundToInt().coerceAtLeast(1)
        return if (minutes < 60) "$minutes min" else String.format(Locale.US, "%d h %02d min", minutes / 60, minutes % 60)
    }

    /**
     * Rough travel time when no road route is available: roads are about 1.3× the straight
     * line, and a boda averages about 25 km/h in town.
     */
    fun estimateSeconds(straightLineMeters: Double): Double = straightLineMeters * 1.3 / (25_000.0 / 3_600.0)
}
