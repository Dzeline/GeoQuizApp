package com.example.geoquiz.domain.model

/** Where the rider is heading in an accepted ride. */
enum class RideStage { TO_PICKUP, TO_DROPOFF }

/** The ride a rider has accepted and is carrying out. Only one at a time. */
data class ActiveRide(
    val requestId: Int,
    val passengerPhone: String,
    val passengerName: String,
    val pickupLabel: String,
    val pickupPoint: LatLng?,
    val destinationLabel: String,
    val destinationPoint: LatLng?,
    val stage: RideStage,
    val startedAt: Long,
) {
    val targetLabel: String
        get() = if (stage == RideStage.TO_PICKUP) pickupLabel else destinationLabel

    val targetPoint: LatLng?
        get() = if (stage == RideStage.TO_PICKUP) pickupPoint else destinationPoint
}
