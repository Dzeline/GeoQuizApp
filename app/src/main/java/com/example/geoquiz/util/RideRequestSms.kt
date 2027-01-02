package com.example.geoquiz.util

import com.example.geoquiz.domain.model.LatLng

/** What a ride request SMS says: place names and, when the passenger pinned them, exact points. */
data class RideRequestDetails(
    val pickup: String,
    val destination: String,
    val pickupPoint: LatLng? = null,
    val destinationPoint: LatLng? = null,
)

/**
 * The ride request SMS format:
 *
 * ```
 * RIDE REQUEST
 * Pickup: Main gate
 * Destination: Nakuru town
 * P: -0.167140,35.965820
 * D: -0.283330,36.066670
 * ```
 *
 * The `P:` (pickup) and `D:` (drop-off) lines are optional; older versions of the app leave them
 * out and still understand the rest.
 */
object RideRequestSms {

    const val PREFIX = "RIDE REQUEST"

    private const val PICKUP = "Pickup:"
    private const val DESTINATION = "Destination:"
    private const val PICKUP_POINT = "P:"
    private const val DESTINATION_POINT = "D:"

    fun encode(
        pickup: String,
        destination: String,
        pickupPoint: LatLng? = null,
        destinationPoint: LatLng? = null,
    ): String = buildString {
        append(PREFIX)
        append("\n").append(PICKUP).append(' ').append(pickup.trim())
        if (destination.isNotBlank()) {
            append("\n").append(DESTINATION).append(' ').append(destination.trim())
        }
        if (pickupPoint != null) {
            append("\n").append(PICKUP_POINT).append(' ').append(pickupPoint.toShortString())
        }
        if (destinationPoint != null) {
            append("\n").append(DESTINATION_POINT).append(' ').append(destinationPoint.toShortString())
        }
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
            pickupPoint = LatLng.parse(valueOf(PICKUP_POINT).ifEmpty { null }),
            destinationPoint = LatLng.parse(valueOf(DESTINATION_POINT).ifEmpty { null }),
        )
    }

    /** One-line summary for lists, e.g. "Pickup: Stage A · Destination: Campus gate". */
    fun summary(body: String): String = body.trim()
        .removePrefix(PREFIX)
        .lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith(PICKUP_POINT) && !it.startsWith(DESTINATION_POINT) }
        .joinToString(" · ")
}
