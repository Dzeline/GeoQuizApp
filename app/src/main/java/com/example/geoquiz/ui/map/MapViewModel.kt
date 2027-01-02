package com.example.geoquiz.ui.map

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.geoquiz.R
import com.example.geoquiz.data.local.database.LocationLogEntity
import com.example.geoquiz.data.local.database.PlaceDao
import com.example.geoquiz.data.local.database.PlaceEntity
import com.example.geoquiz.data.local.database.hasCoordinates
import com.example.geoquiz.data.local.database.isOwn
import com.example.geoquiz.data.prefs.AppPreferences
import com.example.geoquiz.data.sms.ShareLocationResult
import com.example.geoquiz.data.sms.SmsMessenger
import com.example.geoquiz.domain.repository.LocationLogRepository
import com.example.geoquiz.domain.repository.MessageRepository
import com.example.geoquiz.domain.repository.RiderRepository
import com.example.geoquiz.location.OfflineLocationHelper
import com.example.geoquiz.ui.common.Conversation
import com.example.geoquiz.ui.common.UiEvent
import com.example.geoquiz.ui.common.buildChatRows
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

data class MapUiState(
    /** Every log with real coordinates, newest first. */
    val logs: List<LocationLogEntity> = emptyList(),
    /** This phone's newest fix, shown in the "You are here" card. */
    val myLatest: LocationLogEntity? = null,
    /** Who "Send" shares the location with: the most recent conversation. */
    val shareTarget: Conversation? = null,
    val isSending: Boolean = false,
    /** Saved places, shown as pins. */
    val places: List<PlaceEntity> = emptyList(),
)

@HiltViewModel
class MapViewModel @Inject constructor(
    private val logRepository: LocationLogRepository,
    riderRepository: RiderRepository,
    messageRepository: MessageRepository,
    prefs: AppPreferences,
    private val locationHelper: OfflineLocationHelper,
    private val smsMessenger: SmsMessenger,
    placeDao: PlaceDao,
) : ViewModel() {

    private val isSending = MutableStateFlow(false)
    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    private val shareTarget: Flow<Conversation?> = combine(
        riderRepository.getAllRiders(),
        messageRepository.getAllMessages(),
    ) { riders, messages ->
        buildChatRows(riders, messages, emptyMap(), prefs.unreadBaseline).firstOrNull()
    }

    val uiState: StateFlow<MapUiState> = combine(
        logRepository.getAllLogs(),
        shareTarget,
        isSending,
        placeDao.observeAll(),
    ) { logs, target, sending, places ->
        val valid = logs.filter { it.hasCoordinates }
        MapUiState(
            logs = valid,
            myLatest = valid.firstOrNull { it.isOwn },
            shareTarget = target,
            isSending = sending,
            places = places,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MapUiState())

    /**
     * Saves the phone's current offline location, unless it hasn't changed since the last own log
     * (the last-known fix often stays the same between refreshes).
     */
    suspend fun recordCurrentLocation() {
        val data = locationHelper.fetchOfflineLocation()
        if (!data.success) {
            Log.d(TAG, "No location fix to record.")
            return
        }
        val latest = uiState.value.myLatest
        val unchanged = latest != null &&
            latest.latitude == data.latitude &&
            latest.longitude == data.longitude &&
            latest.accuracy == data.accuracy
        if (unchanged) return

        logRepository.insertLog(
            LocationLogEntity(
                timestamp = System.currentTimeMillis(),
                latitude = data.latitude,
                longitude = data.longitude,
                accuracy = data.accuracy,
                signalDbm = data.signalDbm,
                timingAdvance = data.timingAdvance,
                provider = data.provider,
            )
        )
    }

    fun shareWithTarget() {
        val target = uiState.value.shareTarget ?: return
        if (isSending.value) return
        viewModelScope.launch {
            isSending.value = true
            try {
                val message = when (smsMessenger.shareLocation(target.phone)) {
                    is ShareLocationResult.Sent -> UiEvent.ShowMessage(R.string.location_shared, listOf(target.name))
                    ShareLocationResult.LocationUnavailable -> UiEvent.ShowMessage(R.string.location_unavailable)
                    ShareLocationResult.SendFailed -> UiEvent.ShowMessage(R.string.sms_send_failed)
                }
                _events.send(message)
            } finally {
                isSending.value = false
            }
        }
    }

    private companion object {
        const val TAG = "MapViewModel"
    }
}
