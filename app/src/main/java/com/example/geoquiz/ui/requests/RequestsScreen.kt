package com.example.geoquiz.ui.requests

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.selection.toggleable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.geoquiz.R
import com.example.geoquiz.data.prefs.AppPreferences
import com.example.geoquiz.data.sms.SmsMessenger
import com.example.geoquiz.domain.model.ActiveRide
import com.example.geoquiz.domain.model.RideStage
import com.example.geoquiz.domain.repository.MessageRepository
import com.example.geoquiz.domain.repository.RiderRepository
import com.example.geoquiz.ui.chat.RouteLine
import com.example.geoquiz.ui.common.CollectEvents
import com.example.geoquiz.ui.common.RideRequest
import com.example.geoquiz.ui.common.UiEvent
import com.example.geoquiz.ui.common.buildRideRequests
import com.example.geoquiz.ui.common.formatAgo
import com.example.geoquiz.ui.common.rememberPermissionGate
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.components.Avatar
import com.example.geoquiz.ui.components.EmptyState
import com.example.geoquiz.ui.components.OverflowMenu
import com.example.geoquiz.ui.components.SectionLabel
import com.example.geoquiz.ui.components.StatusPill
import com.example.geoquiz.ui.theme.BodaGreen
import com.example.geoquiz.util.AppPermissions
import com.example.geoquiz.util.RideStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RequestsViewModel @Inject constructor(
    messageRepository: MessageRepository,
    riderRepository: RiderRepository,
    private val prefs: AppPreferences,
    private val smsMessenger: SmsMessenger,
) : ViewModel() {

    /** Null until the first load finishes. */
    val requests: StateFlow<List<RideRequest>?> =
        combine(messageRepository.getAllMessages(), riderRepository.getAllRiders()) { messages, riders ->
            buildRideRequests(messages, riders)
        }.stateIn<List<RideRequest>?>(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val isAvailable: StateFlow<Boolean> = prefs.riderAvailable

    /** The ride this rider has accepted and not yet finished, if any. */
    val activeRide: StateFlow<ActiveRide?> = prefs.activeRide

    private val _events = Channel<UiEvent>(Channel.BUFFERED)

    /** [UiEvent.Done] means "a ride was accepted: open the ride session". */
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    private var accepting = false

    fun setAvailable(available: Boolean) = prefs.setRiderAvailable(available)

    /** Tells the passenger the ride is accepted, then starts the ride session. */
    fun accept(request: RideRequest) {
        val current = prefs.activeRide.value
        if (current != null) {
            if (current.requestId == request.id) _events.trySend(UiEvent.Done)
            else _events.trySend(UiEvent.ShowMessage(R.string.finish_current_ride_first))
            return
        }
        if (accepting) return
        accepting = true
        viewModelScope.launch {
            try {
                if (!smsMessenger.sendRideStatus(request.phone, RideStatus.ACCEPTED)) {
                    _events.send(UiEvent.ShowMessage(R.string.sms_send_failed))
                    return@launch
                }
                prefs.setActiveRide(
                    ActiveRide(
                        requestId = request.id,
                        passengerPhone = request.phone,
                        passengerName = request.name,
                        pickupLabel = request.pickup,
                        pickupPoint = request.pickupPoint,
                        destinationLabel = request.destination,
                        destinationPoint = request.destinationPoint,
                        stage = RideStage.TO_PICKUP,
                        startedAt = System.currentTimeMillis(),
                    ),
                )
                _events.send(UiEvent.Done)
            } finally {
                accepting = false
            }
        }
    }
}

/** Rider's home: availability switch and incoming ride requests. */
@Composable
fun RequestsScreen(
    onReply: (phone: String) -> Unit,
    onOpenMap: () -> Unit,
    onOpenRide: () -> Unit,
    onSwitchRole: () -> Unit,
    viewModel: RequestsViewModel = hiltViewModel(),
) {
    val requests by viewModel.requests.collectAsStateWithLifecycle()
    val available by viewModel.isAvailable.collectAsStateWithLifecycle()
    val activeRide by viewModel.activeRide.collectAsStateWithLifecycle()
    val permissions = rememberPermissionGate()
    CollectEvents(viewModel.events) { event -> if (event == UiEvent.Done) onOpenRide() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Header(available = available, onAvailableChange = viewModel::setAvailable, onSwitchRole = onSwitchRole)
        }

        activeRide?.let { ride ->
            item {
                ActiveRideBanner(ride = ride, onResume = onOpenRide, modifier = Modifier.padding(horizontal = 20.dp))
            }
        }

        val list = requests
        if (list != null && list.isEmpty()) {
            item {
                EmptyState(
                    icon = R.drawable.icn_requests,
                    title = stringResource(R.string.no_requests_title),
                    body = stringResource(R.string.no_requests_body),
                )
            }
        }
        if (!list.isNullOrEmpty()) {
            item {
                SectionLabel(
                    stringResource(R.string.requests_count, list.size),
                    Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp),
                )
            }
            items(list, key = { it.id }) { request ->
                RequestCard(
                    request = request,
                    isActive = activeRide?.requestId == request.id,
                    onAccept = {
                        permissions.run(AppPermissions.SEND_SMS, R.string.permission_sms_needed) { viewModel.accept(request) }
                    },
                    onReply = { onReply(request.phone) },
                    onOpenMap = onOpenMap,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
    }
}

@Composable
private fun ActiveRideBanner(ride: ActiveRide, onResume: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onResume,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(R.drawable.icn_bike, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.ride_in_progress),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    stringResource(
                        if (ride.stage == RideStage.TO_PICKUP) R.string.heading_to_pickup_of else R.string.heading_to_dropoff_of,
                        ride.passengerName,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Text(
                stringResource(R.string.resume),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun Header(available: Boolean, onAvailableChange: (Boolean) -> Unit, onSwitchRole: () -> Unit) {
    Surface(
        color = BodaGreen,
        shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.tab_requests_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                OverflowMenu(onSwitchRole = onSwitchRole, tint = Color.White)
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .padding(end = 12.dp)
                    .fillMaxWidth()
                    .toggleable(value = available, role = Role.Switch, onValueChange = onAvailableChange),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Switch(checked = available, onCheckedChange = null)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            stringResource(if (available) R.string.available_for_rides else R.string.status_busy),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            stringResource(if (available) R.string.available_hint else R.string.busy_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestCard(
    request: RideRequest,
    isActive: Boolean,
    onAccept: () -> Unit,
    onReply: () -> Unit,
    onOpenMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(request.name, size = 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(request.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        formatAgo(request.timestamp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isActive) {
                    StatusPill(
                        stringResource(R.string.in_progress),
                        MaterialTheme.colorScheme.secondaryContainer,
                        MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                } else if (request.hasLocation) {
                    StatusPill(
                        stringResource(R.string.location_sent),
                        MaterialTheme.colorScheme.tertiaryContainer,
                        MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
            Column(Modifier.padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RouteLine(isPickup = true, label = stringResource(R.string.pickup_label), value = request.pickup.ifBlank { "—" })
                if (request.destination.isNotBlank()) {
                    RouteLine(isPickup = false, label = stringResource(R.string.destination_label), value = request.destination)
                }
            }
            Button(
                onClick = onAccept,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                AppIcon(R.drawable.icn_navigate, null, tint = MaterialTheme.colorScheme.onPrimary, size = 18.dp)
                Text(
                    stringResource(if (isActive) R.string.resume_ride else R.string.accept_request),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onReply,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                ) {
                    Text(stringResource(R.string.reply))
                }
                OutlinedButton(
                    onClick = onOpenMap,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                ) {
                    Text(stringResource(R.string.view_on_map))
                }
            }
        }
    }
}
