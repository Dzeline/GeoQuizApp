package com.example.geoquiz.util

/**
 * Ride progress messages a rider sends to the passenger. The first line is what the app reads;
 * the second line is for people reading the SMS in a normal messaging app.
 */
enum class RideStatus(val header: String, val body: String, val label: String) {
    ACCEPTED("RIDE ACCEPTED", "I'm on my way to your pickup point.", "Ride accepted"),
    ARRIVED("RIDER ARRIVED", "I'm at the pickup point.", "Rider has arrived"),
    COMPLETED("RIDE COMPLETED", "Thank you for riding!", "Ride completed"),
    CANCELLED("RIDE CANCELLED", "Sorry, I can't make this ride.", "Ride cancelled"),
}

object RideStatusSms {

    /** The status SMS; [senderKeyLine] (a `K:` line) is added while the passenger may lack our key. */
    fun encode(status: RideStatus, senderKeyLine: String? = null): String =
        "${status.header}\n${status.body}" + (senderKeyLine?.let { "\n$it" } ?: "")

    /** The status this SMS reports, or null if it isn't a ride status message. */
    fun parse(body: String): RideStatus? {
        // The whole first line must be the header, so "Ride accepted? Let me know" stays a chat text.
        val firstLine = body.trimStart().lineSequence().firstOrNull()?.trim() ?: return null
        return RideStatus.entries.firstOrNull { firstLine.equals(it.header, ignoreCase = true) }
    }
}
