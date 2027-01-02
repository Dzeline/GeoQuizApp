package com.example.geoquiz.util

import com.example.geoquiz.domain.model.LatLng

/** What a ride request SMS says: place names and, when the passenger pinned them, exact points. */
data class RideRequestDetails(
    val pickup: String,
    val destination: String,
    val pickupPoint: LatLng? = null,
    val destinationPoint: LatLng? = null,
    /** Encrypted points (`E:` line), still to be opened with the sender's key. */
    val sealedPoints: String? = null,
)

/**
 * The ride request SMS format:
 *
 * ```
 * RIDE REQUEST
 * Pickup: Main gate
 * Destination: Nakuru town
 * P: 6GCRPVJ8+9W
 * D: 6GCRQ3F2+2V
 * ```
 *
 * `P:` (pickup) and `D:` (drop-off) are Plus Codes, readable in any SMS app and usable in any
 * maps app; older versions of the app wrote `lat,lon`, which is still understood. When both
 * phones have exchanged keys, the points travel encrypted instead, in one `E:` line, and a
 * `K:` line may carry the sender's public key (see [com.example.geoquiz.security.SecureSms]).
 * All these lines are optional.
 */
object RideRequestSms {

    const val PREFIX = "RIDE REQUEST"

    /** Extra authenticated data for encrypted points, so they can't be replayed as a location. */
    const val CRYPTO_CONTEXT = PREFIX

    private const val PICKUP = "Pickup:"
    private const val DESTINATION = "Destination:"
    private const val PICKUP_POINT = "P:"
    private const val DESTINATION_POINT = "D:"
    private const val SEALED_POINTS = "E:"
    private val POINT_LINES = listOf(PICKUP_POINT, DESTINATION_POINT, SEALED_POINTS, "K:")

    fun encode(
        pickup: String,
        destination: String,
        pickupPoint: LatLng? = null,
        destinationPoint: LatLng? = null,
        sealedPoints: String? = null,
        senderKeyLine: String? = null,
    ): String = buildString {
        append(PREFIX)
        append("\n").append(PICKUP).append(' ').append(pickup.trim())
        if (destination.isNotBlank()) {
            append("\n").append(DESTINATION).append(' ').append(destination.trim())
        }
        if (sealedPoints != null) {
            append("\n").append(SEALED_POINTS).append(' ').append(sealedPoints)
        } else {
            if (pickupPoint != null) {
                append("\n").append(PICKUP_POINT).append(' ').append(PlusCode.encode(pickupPoint))
            }
            if (destinationPoint != null) {
                append("\n").append(DESTINATION_POINT).append(' ').append(PlusCode.encode(destinationPoint))
            }
        }
        if (senderKeyLine != null) append("\n").append(senderKeyLine)
    }

    fun isRideRequest(body: String): Boolean = body.trimStart().startsWith(PREFIX, ignoreCase = true)

    /** Reads the request, or null if [body] isn't a ride request. */
    fun parse(body: String): RideRequestDetails? {
        if (!isRideRequest(body)) return null
        val lines = body.lines().map { it.trim() }
        fun valueOf(label: String) = lines
            .firstOrNull { it.startsWith(label, ignoreCase = true) }
            ?.substring(label.length)
            ?.trim()
            .orEmpty()
        return RideRequestDetails(
            pickup = valueOf(PICKUP),
            destination = valueOf(DESTINATION),
            pickupPoint = pointOf(valueOf(PICKUP_POINT)),
            destinationPoint = pointOf(valueOf(DESTINATION_POINT)),
            sealedPoints = valueOf(SEALED_POINTS).ifEmpty { null },
        )
    }

    /** One-line summary for lists, e.g. "Pickup: Stage A · Destination: Campus gate". */
    fun summary(body: String): String = body.trim()
        .removePrefix(PREFIX)
        .lines()
        .map { it.trim() }
        .filter { line -> line.isNotEmpty() && POINT_LINES.none { line.startsWith(it) } }
        .joinToString(" · ")

    /** A Plus Code or, from older app versions, "lat,lon". */
    private fun pointOf(value: String): LatLng? {
        if (value.isEmpty()) return null
        return LatLng.parse(value) ?: PlusCode.toLatLng(value)
    }
}
