package com.example.geoquiz.ui.riders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.geoquiz.R
import com.example.geoquiz.data.local.database.RiderEntity
import com.example.geoquiz.data.prefs.AppPreferences
import com.example.geoquiz.domain.repository.MessageRepository
import com.example.geoquiz.domain.repository.RiderRepository
import com.example.geoquiz.ui.common.Conversation
import com.example.geoquiz.ui.common.UiEvent
import com.example.geoquiz.ui.common.buildRiderRows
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

data class RidersUiState(
    val query: String = "",
    val onlyAvailable: Boolean = false,
    val riders: List<Conversation> = emptyList(),
    val totalCount: Int = 0,
    val availableCount: Int = 0,
    val isLoading: Boolean = true,
)

/** Passenger's Riders tab: saved riders, search, the Available filter and Add rider. */
@HiltViewModel
class RidersViewModel @Inject constructor(
    private val riderRepository: RiderRepository,
    messageRepository: MessageRepository,
    prefs: AppPreferences,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val onlyAvailable = MutableStateFlow(false)

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    private val allRiders: Flow<List<Conversation>> = combine(
        riderRepository.getAllRiders(),
        messageRepository.getAllMessages(),
        prefs.lastRead,
    ) { riders, messages, lastRead ->
        buildRiderRows(riders, messages, lastRead, prefs.unreadBaseline)
    }

    val uiState: StateFlow<RidersUiState> = combine(allRiders, query, onlyAvailable) { riders, q, available ->
        val needle = q.trim()
        val digits = needle.filter { it.isDigit() }
        val visible = riders.filter { rider ->
            (!available || rider.isAvailable) &&
                (needle.isEmpty() ||
                    rider.name.contains(needle, ignoreCase = true) ||
                    (digits.isNotEmpty() && rider.phone.filter { it.isDigit() }.contains(digits)))
        }
        RidersUiState(
            query = q,
            onlyAvailable = available,
            riders = visible,
            totalCount = riders.size,
            availableCount = riders.count { it.isAvailable },
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RidersUiState())

    fun setQuery(value: String) {
        query.value = value
    }

    fun setOnlyAvailable(value: Boolean) {
        onlyAvailable.value = value
    }

    /** Returns true if the rider was saved (so the dialog can close). */
    fun addRider(name: String, phone: String): Boolean {
        val cleanPhone = phone.trim()
        if (cleanPhone.count { it.isDigit() } < 3) {
            _events.trySend(UiEvent.ShowMessage(R.string.rider_phone_required))
            return false
        }
        val cleanName = name.trim().ifEmpty { null }
        viewModelScope.launch {
            riderRepository.insertRider(RiderEntity(cleanPhone, cleanName, isAvailable = true))
            _events.send(UiEvent.ShowMessage(R.string.rider_added, listOf(cleanName ?: cleanPhone)))
        }
        return true
    }
}
