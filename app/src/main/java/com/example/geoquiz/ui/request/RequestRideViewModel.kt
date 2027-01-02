package com.example.geoquiz.ui.request

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.geoquiz.R
import com.example.geoquiz.data.sms.SmsMessenger
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.domain.repository.RiderRepository
import com.example.geoquiz.location.OfflineLocationHelper
import com.example.geoquiz.ui.common.UiEvent
import com.example.geoquiz.ui.common.displayName
import com.example.geoquiz.ui.picker.PickTarget
import com.example.geoquiz.util.RideRequestSms
import com.example.geoquiz.util.samePhoneNumber
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RequestRideUiState(
    val phone: String = "",
    val name: String = "",
    val isSavedRider: Boolean = false,
    val isAvailable: Boolean = true,
    val pickup: String = "",
    val destination: String = "",
    /** Exact pickup spot, from "Use my location" or the map picker. Sent as coordinates. */
    val pickupPoint: LatLng? = null,
    val destinationPoint: LatLng? = null,
    val isLocating: Boolean = false,
    val isSending: Boolean = false,
) {
    /** Text label for the pickup: what was typed, or a stand-in when only a point was chosen. */
    val pickupLabel: String get() = pickup.trim().ifEmpty { if (pickupPoint != null) PINNED_LABEL else "" }

    /** The exact SMS text the rider will receive. */
    val smsPreview: String
        get() = RideRequestSms.encode(pickupLabel.ifBlank { "…" }, destination, pickupPoint, destinationPoint)

    /** Rough SMS count, so people know what it will cost. */
    val smsCount: Int
        get() {
            val length = smsPreview.length
            return if (length <= 160) 1 else (length + 152) / 153
        }

    companion object {
        /** Used as the pickup text when the passenger only dropped a pin. */
        const val PINNED_LABEL = "Pinned on map"
    }
}

@HiltViewModel
class RequestRideViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    riderRepository: RiderRepository,
    private val smsMessenger: SmsMessenger,
    private val locationHelper: OfflineLocationHelper,
) : ViewModel() {

    private val phone: String = savedStateHandle.get<String>(ARG_PHONE).orEmpty()

    private val form = MutableStateFlow(RequestRideUiState(phone = phone, name = phone))

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<RequestRideUiState> = combine(form, riderRepository.getAllRiders()) { state, riders ->
        val rider = riders.firstOrNull { samePhoneNumber(it.phoneNumber, phone) }
        state.copy(
            name = rider?.displayName() ?: phone,
            isSavedRider = rider != null,
            isAvailable = rider?.isAvailable ?: true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), form.value)

    fun setPickup(value: String) = form.update { it.copy(pickup = value) }
    fun setDestination(value: String) = form.update { it.copy(destination = value) }

    /** Sets the pickup point to where this phone is now (needs location permission). */
    fun useMyLocation() {
        if (form.value.isLocating) return
        viewModelScope.launch {
            form.update { it.copy(isLocating = true) }
            try {
                val location = locationHelper.fetchOfflineLocation()
                if (location.success) {
                    form.update { it.copy(pickupPoint = LatLng(location.latitude, location.longitude)) }
                } else {
                    _events.send(UiEvent.ShowMessage(R.string.location_unavailable))
                }
            } finally {
                form.update { it.copy(isLocating = false) }
            }
        }
    }

    /** A point chosen on the map picker. */
    fun setPoint(target: PickTarget, point: LatLng) = form.update {
        when (target) {
            PickTarget.PICKUP -> it.copy(pickupPoint = point)
            PickTarget.DROPOFF -> it.copy(destinationPoint = point)
        }
    }

    fun clearPoint(target: PickTarget) = form.update {
        when (target) {
            PickTarget.PICKUP -> it.copy(pickupPoint = null)
            PickTarget.DROPOFF -> it.copy(destinationPoint = null)
        }
    }

    fun send() {
        val state = uiState.value
        if (state.pickupLabel.isBlank()) {
            _events.trySend(UiEvent.ShowMessage(R.string.pickup_required))
            return
        }
        if (state.isSending) return

        viewModelScope.launch {
            form.update { it.copy(isSending = true) }
            try {
                val sent = smsMessenger.sendRideRequest(
                    phone = phone,
                    pickup = state.pickupLabel,
                    destination = state.destination,
                    pickupPoint = state.pickupPoint,
                    destinationPoint = state.destinationPoint,
                )
                if (!sent) {
                    _events.send(UiEvent.ShowMessage(R.string.sms_send_failed))
                    return@launch
                }
                _events.send(UiEvent.ShowMessage(R.string.ride_request_sent, listOf(state.name)))
                _events.send(UiEvent.Done)
            } finally {
                form.update { it.copy(isSending = false) }
            }
        }
    }

    private inline fun MutableStateFlow<RequestRideUiState>.update(change: (RequestRideUiState) -> RequestRideUiState) {
        value = change(value)
    }

    companion object {
        const val ARG_PHONE = "phone"
    }
}
