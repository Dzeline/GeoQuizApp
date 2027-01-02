package com.example.geoquiz.ui.ride

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.geoquiz.R
import com.example.geoquiz.data.local.database.hasCoordinates
import com.example.geoquiz.data.prefs.AppPreferences
import com.example.geoquiz.data.routing.Route
import com.example.geoquiz.data.routing.RouteService
import com.example.geoquiz.data.sms.SmsMessenger
import com.example.geoquiz.domain.model.ActiveRide
import com.example.geoquiz.domain.model.GeoMath
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.domain.model.RideStage
import com.example.geoquiz.domain.repository.LocationLogRepository
import com.example.geoquiz.location.LiveLocation
import com.example.geoquiz.ui.common.UiEvent
import com.example.geoquiz.util.RideStatus
import com.example.geoquiz.util.samePhoneNumber
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Everything the ride session screen shows. */
data class RideSessionUiState(
    val ride: ActiveRide? = null,
    /** Pickup point to use: the passenger's newest shared location, else the one in the request. */
    val pickupPoint: LatLng? = null,
    val myLocation: LatLng? = null,
    val route: Route? = null,
    val isRouting: Boolean = false,
    val isSending: Boolean = false,
) {
    val targetPoint: LatLng?
        get() = when (ride?.stage) {
            RideStage.TO_PICKUP -> pickupPoint
            RideStage.TO_DROPOFF -> ride.destinationPoint
            null -> null
        }

    /** Straight-line distance from here to the target, updated with every GPS fix. */
    val straightDistanceMeters: Double?
        get() {
            val me = myLocation ?: return null
            val target = targetPoint ?: return null
            return GeoMath.distanceMeters(me, target)
        }

    val bearingToTarget: Double?
        get() {
            val me = myLocation ?: return null
            val target = targetPoint ?: return null
            return GeoMath.bearingDegrees(me, target)
        }
}

/**
 * Drives an accepted ride: live GPS position, a route to the pickup and then the drop-off,
 * and the status SMS the passenger gets at each step.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RideSessionViewModel @Inject constructor(
    private val prefs: AppPreferences,
    private val smsMessenger: SmsMessenger,
    private val routeService: RouteService,
    liveLocation: LiveLocation,
    locationLogRepository: LocationLogRepository,
) : ViewModel() {

    private val locationOn = MutableStateFlow(false)
    private val myLocation: StateFlow<LatLng?> = locationOn
        .flatMapLatest { on -> if (on) liveLocation.updates() else emptyFlow() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Newest location the passenger sent since the ride was accepted. */
    private val passengerLocation: Flow<LatLng?> =
        combine(prefs.activeRide, locationLogRepository.getAllLogs()) { ride, logs ->
            if (ride == null) return@combine null
            logs.asSequence()
                .filter { it.hasCoordinates && it.timestamp >= ride.startedAt }
                .filter { log -> log.source?.let { samePhoneNumber(it, ride.passengerPhone) } == true }
                .maxByOrNull { it.timestamp }
                ?.let { LatLng(it.latitude, it.longitude) }
        }.distinctUntilChanged()

    private val routing = MutableStateFlow(RoutingState())
    private val sending = MutableStateFlow(false)

    val uiState: StateFlow<RideSessionUiState> = combine(
        prefs.activeRide,
        passengerLocation,
        myLocation,
        routing,
        sending,
    ) { ride, passenger, me, route, isSending ->
        RideSessionUiState(
            ride = ride,
            pickupPoint = passenger ?: ride?.pickupPoint,
            myLocation = me,
            route = route.route,
            isRouting = route.isRouting,
            isSending = isSending,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RideSessionUiState(ride = prefs.activeRide.value))

    private val _events = Channel<UiEvent>(Channel.BUFFERED)

    /** [UiEvent.Done] means the ride is over: leave the screen. */
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    init {
        // Re-route when the target changes or the rider has moved well away from the last start point.
        // Plain collect (not collectLatest): a request in flight is never cancelled by a new GPS fix.
        viewModelScope.launch {
            var lastFrom: LatLng? = null
            var lastTo: LatLng? = null
            uiState
                .map { it.myLocation to it.targetPoint }
                .distinctUntilChanged()
                .collect { (from, to) ->
                    if (from == null || to == null) {
                        if (to == null) {
                            lastTo = null
                            routing.value = RoutingState()
                        }
                        return@collect
                    }
                    val previousFrom = lastFrom
                    val needsRoute = to != lastTo ||
                        previousFrom == null ||
                        GeoMath.distanceMeters(previousFrom, from) > REROUTE_AFTER_METERS
                    if (!needsRoute) return@collect
                    lastFrom = from
                    lastTo = to
                    routing.update { it.copy(isRouting = true) }
                    val route = routeService.route(from, to)
                    routing.value = RoutingState(route = route, isRouting = false)
                }
        }
    }

    /** Call once location permission is granted. */
    fun startLocationUpdates() {
        locationOn.value = true
    }

    /** Rider reached the pickup: tell the passenger and start guiding to the drop-off. */
    fun arrivedAtPickup() = withRide { ride ->
        if (send(ride, RideStatus.ARRIVED)) {
            routing.value = RoutingState()
            prefs.setActiveRide(ride.copy(stage = RideStage.TO_DROPOFF))
        }
    }

    fun completeRide() = withRide { ride ->
        if (send(ride, RideStatus.COMPLETED)) finish(R.string.ride_completed_toast)
    }

    fun cancelRide() = withRide { ride ->
        if (send(ride, RideStatus.CANCELLED)) finish(R.string.ride_cancelled_toast)
    }

    /** For a request without an exact point: asks the passenger to share their location. */
    fun askForLocation() = withRide { ride ->
        if (smsMessenger.sendChatMessage(ride.passengerPhone, ASK_LOCATION_TEXT)) {
            _events.send(UiEvent.ShowMessage(R.string.location_asked, listOf(ride.passengerName)))
        } else {
            _events.send(UiEvent.ShowMessage(R.string.sms_send_failed))
        }
    }

    private suspend fun send(ride: ActiveRide, status: RideStatus): Boolean {
        val sent = smsMessenger.sendRideStatus(ride.passengerPhone, status)
        if (!sent) _events.send(UiEvent.ShowMessage(R.string.sms_send_failed))
        return sent
    }

    private suspend fun finish(message: Int) {
        prefs.setActiveRide(null)
        _events.send(UiEvent.ShowMessage(message))
        _events.send(UiEvent.Done)
    }

    private fun withRide(block: suspend (ActiveRide) -> Unit) {
        val ride = prefs.activeRide.value ?: return
        if (sending.value) return
        viewModelScope.launch {
            sending.value = true
            try {
                block(ride)
            } finally {
                sending.value = false
            }
        }
    }

    private data class RoutingState(val route: Route? = null, val isRouting: Boolean = false)

    private companion object {
        const val REROUTE_AFTER_METERS = 150.0
        const val ASK_LOCATION_TEXT =
            "I've accepted your ride. Please send me your pickup location (Share location in the GeoQuiz app)."
    }
}
