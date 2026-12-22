package com.example.geoquiz.util

/** Pickup and destination read from a ride request SMS. */
data class RideRequestDetails(val pickup: String, val destination: String)

/**
 * The ride request SMS format:
 *
 * ```
 * RIDE REQUEST
 * Pickup: Stage A
 * Destination: Campus gate
 * ```
 */
object RideRequestSms {

    const val PREFIX = "RIDE REQUEST"

    private const val PICKUP = "Pickup:"
    private const val DESTINATION = "Destination:"

    fun encode(pickup: String, destination: String): String = buildString {
        append(PREFIX)
        append("\n").append(PICKUP).append(' ').append(pickup.trim())
        if (destination.isNotBlank()) {
            append("\n").append(DESTINATION).append(' ').append(destination.trim())
        }
    }

    fun isRideRequest(body: String): Boolean = body.trimStart().startsWith(PREFIX, ignoreCase = true)

    /** Reads pickup and destination, or null if [body] isn't a ride request. */
    fun parse(body: String): RideRequestDetails? {
        if (!isRideRequest(body)) return null
        val lines = body.lines().map { it.trim() }
        fun valueOf(label: String) = lines
            .firstOrNull { it.startsWith(label, ignoreCase = true) }
            ?.substring(label.length)
            ?.trim()
            .orEmpty()
        return RideRequestDetails(pickup = valueOf(PICKUP), destination = valueOf(DESTINATION))
    }

    /** One-line summary for lists, e.g. "Pickup: Stage A · Destination: Campus gate". */
    fun summary(body: String): String = body.trim()
        .removePrefix(PREFIX)
        .lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(" · ")
}
