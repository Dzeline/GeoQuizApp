package com.example.geoquiz.ui.chat

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.geoquiz.R
import com.example.geoquiz.data.local.database.MessageEntity
import com.example.geoquiz.data.local.database.PlaceDao
import com.example.geoquiz.data.local.database.PlaceEntity
import com.example.geoquiz.data.local.database.isOutgoing
import com.example.geoquiz.data.prefs.AppPreferences
import com.example.geoquiz.data.sms.ShareLocationResult
import com.example.geoquiz.data.sms.SmsMessenger
import com.example.geoquiz.domain.model.Role
import com.example.geoquiz.domain.repository.MessageRepository
import com.example.geoquiz.domain.repository.RiderRepository
import com.example.geoquiz.security.SecureChannel
import com.example.geoquiz.security.SecureStatus
import com.example.geoquiz.ui.common.RideRequest
import com.example.geoquiz.ui.common.UiEvent
import com.example.geoquiz.ui.common.buildRideRequests
import com.example.geoquiz.ui.common.displayName
import com.example.geoquiz.util.SharedPlace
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

data class ChatUiState(
    val role: Role = Role.USER,
    val phone: String = "",
    val name: String = "",
    val isSavedRider: Boolean = false,
    val isAvailable: Boolean = true,
    val messages: List<MessageEntity> = emptyList(),
    /** For riders: the passenger's latest ride request, pinned above the chat. */
    val pinnedRequest: RideRequest? = null,
    val isBusy: Boolean = false,
    /** Whether locations to this contact are encrypted. */
    val security: SecureStatus = SecureStatus(),
)

/** One SMS conversation. The phone number comes from the navigation route. */
@HiltViewModel
class ChatViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    riderRepository: RiderRepository,
    messageRepository: MessageRepository,
    private val prefs: AppPreferences,
    private val smsMessenger: SmsMessenger,
    private val secureChannel: SecureChannel,
    private val placeDao: PlaceDao,
) : ViewModel() {

    val phone: String = savedStateHandle.get<String>(ARG_PHONE).orEmpty()

    private val isBusy = MutableStateFlow(false)
    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<ChatUiState> = combine(
        riderRepository.getAllRiders(),
        messageRepository.getMessagesForContact(phone),
        prefs.role,
        isBusy,
        secureChannel.status(phone),
    ) { riders, messages, role, busy, security ->
        val rider = riders.firstOrNull { samePhoneNumber(it.phoneNumber, phone) }
        val currentRole = role ?: Role.USER
        ChatUiState(
            role = currentRole,
            phone = phone,
            name = rider?.displayName() ?: phone,
            isSavedRider = rider != null,
            isAvailable = rider?.isAvailable ?: true,
            messages = messages,
            pinnedRequest = if (currentRole == Role.RIDER) buildRideRequests(messages).firstOrNull() else null,
            isBusy = busy,
            security = security,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChatUiState(phone = phone, name = phone))

    /** Called while the chat is on screen, so incoming messages stop counting as unread. */
    fun markRead(messages: List<MessageEntity>) {
        val latestIncoming = messages.filter { !it.isOutgoing }.maxOfOrNull { it.timestamp } ?: return
        prefs.markRead(phone, latestIncoming)
    }

    fun sendMessage(text: String) {
        if (text.isBlank()) {
            _events.trySend(UiEvent.ShowMessage(R.string.enter_message))
            return
        }
        runBusy {
            if (smsMessenger.sendChatMessage(phone, text)) {
                _events.send(UiEvent.ClearInput)
            } else {
                _events.send(UiEvent.ShowMessage(R.string.sms_send_failed))
            }
        }
    }

    fun shareLocation() {
        _events.trySend(UiEvent.ShowMessage(R.string.getting_location))
        runBusy {
            val message = when (smsMessenger.shareLocation(phone)) {
                is ShareLocationResult.Sent -> UiEvent.ShowMessage(R.string.location_shared, listOf(uiState.value.name))
                ShareLocationResult.LocationUnavailable -> UiEvent.ShowMessage(R.string.location_unavailable)
                ShareLocationResult.SendFailed -> UiEvent.ShowMessage(R.string.sms_send_failed)
            }
            _events.send(message)
        }
    }

    /** Sends our public key and asks for theirs, so locations can be encrypted both ways. */
    fun sendKey() {
        runBusy {
            val message = if (smsMessenger.sendKey(phone, wantReply = true)) R.string.key_sent else R.string.sms_send_failed
            _events.send(UiEvent.ShowMessage(message))
        }
    }

    /** After both people compared safety codes in person and they matched. */
    fun markVerified() {
        viewModelScope.launch { secureChannel.markVerified(phone) }
    }

    /** Saves a place someone shared into this phone's places. */
    fun savePlace(place: SharedPlace) {
        viewModelScope.launch {
            placeDao.upsert(
                PlaceEntity(
                    name = place.name,
                    kind = place.kind.code,
                    latitude = place.point.latitude,
                    longitude = place.point.longitude,
                    note = place.note,
                    sharedBy = phone,
                ),
            )
            _events.send(UiEvent.ShowMessage(R.string.place_saved, listOf(place.name)))
        }
    }

    private fun runBusy(block: suspend () -> Unit) {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            try {
                block()
            } finally {
                isBusy.value = false
            }
        }
    }

    companion object {
        const val ARG_PHONE = "phone"
    }
}
