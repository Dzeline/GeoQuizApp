package com.example.geoquiz.ui.request

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.geoquiz.R
import com.example.geoquiz.data.sms.ShareLocationResult
import com.example.geoquiz.data.sms.SmsMessenger
import com.example.geoquiz.domain.repository.RiderRepository
import com.example.geoquiz.ui.common.UiEvent
import com.example.geoquiz.ui.common.displayName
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
    val includeLocation: Boolean = true,
    val isSending: Boolean = false,
) {
    /** The exact SMS text the rider will receive. */
    val smsPreview: String get() = RideRequestSms.encode(pickup.ifBlank { "…" }, destination)

    /** Rough SMS count, so people know what it will cost. */
    val smsCount: Int
        get() {
            val length = smsPreview.length
            val requestParts = if (length <= 160) 1 else (length + 152) / 153
            return requestParts + if (includeLocation) 1 else 0
        }
}

@HiltViewModel
class RequestRideViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    riderRepository: RiderRepository,
    private val smsMessenger: SmsMessenger,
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
    fun setIncludeLocation(value: Boolean) = form.update { it.copy(includeLocation = value) }

    fun send() {
        val state = uiState.value
        if (state.pickup.isBlank()) {
            _events.trySend(UiEvent.ShowMessage(R.string.pickup_required))
            return
        }
        if (state.isSending) return

        viewModelScope.launch {
            form.update { it.copy(isSending = true) }
            try {
                if (!smsMessenger.sendRideRequest(phone, state.pickup, state.destination)) {
                    _events.send(UiEvent.ShowMessage(R.string.sms_send_failed))
                    return@launch
                }
                if (state.includeLocation &&
                    smsMessenger.shareLocation(phone) == ShareLocationResult.LocationUnavailable
                ) {
                    _events.send(UiEvent.ShowMessage(R.string.ride_request_sent_no_location, listOf(state.name)))
                } else {
                    _events.send(UiEvent.ShowMessage(R.string.ride_request_sent, listOf(state.name)))
                }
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
