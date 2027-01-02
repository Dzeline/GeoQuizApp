package com.example.geoquiz.ui.places

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.geoquiz.R
import com.example.geoquiz.data.local.database.PlaceDao
import com.example.geoquiz.data.local.database.PlaceEntity
import com.example.geoquiz.data.local.database.hasCoordinates
import com.example.geoquiz.data.local.database.isOwn
import com.example.geoquiz.data.prefs.AppPreferences
import com.example.geoquiz.data.sms.SmsMessenger
import com.example.geoquiz.domain.model.GeoMath
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.domain.repository.LocationLogRepository
import com.example.geoquiz.domain.repository.MessageRepository
import com.example.geoquiz.domain.repository.RiderRepository
import com.example.geoquiz.ui.common.Conversation
import com.example.geoquiz.ui.common.UiEvent
import com.example.geoquiz.ui.common.buildChatRows
import com.example.geoquiz.util.PlaceKind
import com.example.geoquiz.util.PlusCode
import com.example.geoquiz.util.SharedPlace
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

/** A saved place with its Plus Code and, when this phone's position is known, its distance. */
data class PlaceRow(
    val place: PlaceEntity,
    val kind: PlaceKind,
    val plusCode: String,
    val distanceMeters: Double?,
) {
    val point: LatLng get() = LatLng(place.latitude, place.longitude)
}

data class PlacesUiState(
    /** Null until loaded. Nearest first when this phone's position is known. */
    val rows: List<PlaceRow>? = null,
    val query: String = "",
    /** Who a place can be shared with: recent conversations. */
    val contacts: List<Conversation> = emptyList(),
    val isSending: Boolean = false,
)

@HiltViewModel
class PlacesViewModel @Inject constructor(
    private val placeDao: PlaceDao,
    locationLogRepository: LocationLogRepository,
    riderRepository: RiderRepository,
    messageRepository: MessageRepository,
    prefs: AppPreferences,
    private val smsMessenger: SmsMessenger,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val isSending = MutableStateFlow(false)
    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    private val contacts: Flow<List<Conversation>> =
        combine(riderRepository.getAllRiders(), messageRepository.getAllMessages()) { riders, messages ->
            buildChatRows(riders, messages, emptyMap(), prefs.unreadBaseline)
        }

    val uiState: StateFlow<PlacesUiState> = combine(
        placeDao.observeAll(),
        locationLogRepository.getAllLogs(),
        query,
        contacts,
        isSending,
    ) { places, logs, text, people, sending ->
        val here = logs.firstOrNull { it.isOwn && it.hasCoordinates }?.let { LatLng(it.latitude, it.longitude) }
        val rows = places
            .filter { text.isBlank() || it.name.contains(text.trim(), ignoreCase = true) || it.note.contains(text.trim(), ignoreCase = true) }
            .map { place ->
                val point = LatLng(place.latitude, place.longitude)
                PlaceRow(
                    place = place,
                    kind = PlaceKind.fromCode(place.kind),
                    plusCode = PlusCode.encode(point),
                    distanceMeters = here?.let { GeoMath.distanceMeters(it, point) },
                )
            }
            .sortedWith(compareBy(nullsLast()) { it.distanceMeters })
        PlacesUiState(rows = rows, query = text, contacts = people, isSending = sending)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlacesUiState())

    fun setQuery(value: String) {
        query.value = value
    }

    fun delete(place: PlaceEntity) {
        viewModelScope.launch {
            placeDao.delete(place.id)
            _events.send(UiEvent.ShowMessage(R.string.place_deleted, listOf(place.name)))
        }
    }

    /** Sends the place by SMS to [contact]. */
    fun share(row: PlaceRow, contact: Conversation) {
        if (isSending.value) return
        viewModelScope.launch {
            isSending.value = true
            try {
                val sent = smsMessenger.sendPlace(contact.phone, SharedPlace(row.place.name, row.kind, row.point, row.place.note))
                _events.send(
                    if (sent) UiEvent.ShowMessage(R.string.place_shared, listOf(row.place.name, contact.name))
                    else UiEvent.ShowMessage(R.string.sms_send_failed),
                )
            } finally {
                isSending.value = false
            }
        }
    }
}

data class PlaceEditUiState(
    val isNew: Boolean = true,
    val name: String = "",
    val kind: PlaceKind = PlaceKind.STAGE,
    val note: String = "",
    val point: LatLng? = null,
    val isLoaded: Boolean = false,
)

/** Adds or edits one place. Route arguments: [ARG_ID] (-1 for a new place) and an optional [ARG_AT]. */
@HiltViewModel
class PlaceEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val placeDao: PlaceDao,
) : ViewModel() {

    private val id: Int = savedStateHandle.get<Int>(ARG_ID) ?: -1
    private var original: PlaceEntity? = null

    private val _state = MutableStateFlow(
        PlaceEditUiState(isNew = id < 0, point = LatLng.parse(savedStateHandle.get<String>(ARG_AT)), isLoaded = id < 0),
    )
    val state: StateFlow<PlaceEditUiState> = _state

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    init {
        if (id >= 0) {
            viewModelScope.launch {
                val place = placeDao.get(id)
                original = place
                _state.value = if (place == null) {
                    PlaceEditUiState(isLoaded = true)
                } else {
                    PlaceEditUiState(
                        isNew = false,
                        name = place.name,
                        kind = PlaceKind.fromCode(place.kind),
                        note = place.note,
                        point = LatLng(place.latitude, place.longitude),
                        isLoaded = true,
                    )
                }
            }
        }
    }

    fun setName(value: String) = update { it.copy(name = value) }
    fun setKind(value: PlaceKind) = update { it.copy(kind = value) }
    fun setNote(value: String) = update { it.copy(note = value) }
    fun setPoint(value: LatLng) = update { it.copy(point = value) }

    fun save() {
        val current = _state.value
        val point = current.point
        when {
            current.name.isBlank() -> _events.trySend(UiEvent.ShowMessage(R.string.place_name_required))
            point == null -> _events.trySend(UiEvent.ShowMessage(R.string.place_point_required))
            else -> viewModelScope.launch {
                val base = original ?: PlaceEntity(name = "", kind = "", latitude = 0.0, longitude = 0.0)
                placeDao.upsert(
                    base.copy(
                        name = current.name.trim(),
                        kind = current.kind.code,
                        note = current.note.trim(),
                        latitude = point.latitude,
                        longitude = point.longitude,
                    ),
                )
                _events.send(UiEvent.ShowMessage(R.string.place_saved, listOf(current.name.trim())))
                _events.send(UiEvent.Done)
            }
        }
    }

    fun delete() {
        val place = original ?: return
        viewModelScope.launch {
            placeDao.delete(place.id)
            _events.send(UiEvent.ShowMessage(R.string.place_deleted, listOf(place.name)))
            _events.send(UiEvent.Done)
        }
    }

    private inline fun update(change: (PlaceEditUiState) -> PlaceEditUiState) {
        _state.value = change(_state.value)
    }

    companion object {
        const val ARG_ID = "id"
        const val ARG_AT = "at"
    }
}
