package com.example.geoquiz.util

import com.example.geoquiz.domain.model.LatLng
import java.util.Locale

/** A location shared between phones by SMS. */
data class SharedLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val signalDbm: Int,
    val timingAdvance: Int,
)

/**
 * Encodes and decodes the location SMS format:
 *
 * `LOC|-1.286389,36.817223|acc:25.0|dbm:-85|ta:3`
 *
 * Numbers are always written with a dot as the decimal separator, so phones set to a language
 * that uses commas (e.g. French) can still read each other's messages.
 */
object LocationSmsCodec {

    const val PREFIX = "LOC|"

    /**
     * Encrypted form: `LOC#` + the sealed location (see [com.example.geoquiz.security.PointPacking]
     * and [com.example.geoquiz.security.CryptoBox]); 60 characters, one SMS.
     */
    const val SEALED_PREFIX = "LOC#"

    /** Extra authenticated data for encrypted locations. */
    const val CRYPTO_CONTEXT = "LOC"

    /** Start of the human-readable text stored in the chat for a shared location. */
    const val DESCRIPTION_PREFIX = "\uD83D\uDCCD Location: "

    fun encode(location: SharedLocation): String = String.format(
        Locale.US,
        "LOC|%.6f,%.6f|acc:%.1f|dbm:%d|ta:%d",
        location.latitude,
        location.longitude,
        location.accuracy,
        location.signalDbm,
        location.timingAdvance,
    )

    /** True when [body] claims to be a location message, even if it turns out to be malformed. */
    fun isLocationMessage(body: String): Boolean = body.trimStart().startsWith(PREFIX)

    /** True for an encrypted location message. */
    fun isSealedLocation(body: String): Boolean = body.trimStart().startsWith(SEALED_PREFIX)

    /** The encrypted part of a [isSealedLocation] message. */
    fun sealedPart(body: String): String = body.trim().removePrefix(SEALED_PREFIX).trim()

    /** Parses a location message, or returns null when [body] isn't a valid one. */
    fun decode(body: String): SharedLocation? {
        val text = body.trim()
        if (!text.startsWith(PREFIX)) return null

        val parts = text.split("|")
        if (parts.size < 5) return null

        val coordinates = parts[1].split(",")
        if (coordinates.size < 2) return null

        val latitude = coordinates[0].trim().toDoubleOrNull() ?: return null
        val longitude = coordinates[1].trim().toDoubleOrNull() ?: return null
        val accuracy = parts[2].valueAfterColon().toFloatOrNull() ?: return null
        val signalDbm = parts[3].valueAfterColon().toIntOrNull() ?: return null
        val timingAdvance = parts[4].valueAfterColon().toIntOrNull() ?: return null

        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null

        return SharedLocation(latitude, longitude, accuracy, signalDbm, timingAdvance)
    }

    /** Short human-readable text for showing a location in the chat history. */
    fun describe(location: SharedLocation): String = String.format(
        Locale.US,
        "$DESCRIPTION_PREFIX%.5f, %.5f (±%.0f m)",
        location.latitude,
        location.longitude,
        location.accuracy,
    )

    /** True for chat text written by [describe]. */
    fun isDescription(text: String): Boolean = text.startsWith(DESCRIPTION_PREFIX)

    /** The "-1.28639, 36.81722 (±25 m)" part of a [describe] text. */
    fun descriptionDetails(text: String): String = text.removePrefix(DESCRIPTION_PREFIX)

    /** The point in a [describe] text, or null if it isn't one. */
    fun descriptionPoint(text: String): LatLng? {
        if (!isDescription(text)) return null
        return LatLng.parse(descriptionDetails(text).substringBefore(" ("))
    }

    private fun String.valueAfterColon(): String = substringAfter(':').trim()
}
