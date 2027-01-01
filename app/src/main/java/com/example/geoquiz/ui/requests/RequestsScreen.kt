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
import com.example.geoquiz.domain.repository.MessageRepository
import com.example.geoquiz.domain.repository.RiderRepository
import com.example.geoquiz.ui.chat.RouteLine
import com.example.geoquiz.ui.common.RideRequest
import com.example.geoquiz.ui.common.buildRideRequests
import com.example.geoquiz.ui.common.formatAgo
import com.example.geoquiz.ui.components.Avatar
import com.example.geoquiz.ui.components.EmptyState
import com.example.geoquiz.ui.components.OverflowMenu
import com.example.geoquiz.ui.components.SectionLabel
import com.example.geoquiz.ui.components.StatusPill
import com.example.geoquiz.ui.theme.BodaGreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class RequestsViewModel @Inject constructor(
    messageRepository: MessageRepository,
    riderRepository: RiderRepository,
    private val prefs: AppPreferences,
) : ViewModel() {

    /** Null until the first load finishes. */
    val requests: StateFlow<List<RideRequest>?> =
        combine(messageRepository.getAllMessages(), riderRepository.getAllRiders()) { messages, riders ->
            buildRideRequests(messages, riders)
        }.stateIn<List<RideRequest>?>(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val isAvailable: StateFlow<Boolean> = prefs.riderAvailable

    fun setAvailable(available: Boolean) = prefs.setRiderAvailable(available)
}

/** Rider's home: availability switch and incoming ride requests. */
@Composable
fun RequestsScreen(
    onReply: (phone: String) -> Unit,
    onOpenMap: () -> Unit,
    onSwitchRole: () -> Unit,
    viewModel: RequestsViewModel = hiltViewModel(),
) {
    val requests by viewModel.requests.collectAsStateWithLifecycle()
    val available by viewModel.isAvailable.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Header(available = available, onAvailableChange = viewModel::setAvailable, onSwitchRole = onSwitchRole)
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
                    onReply = { onReply(request.phone) },
                    onOpenMap = onOpenMap,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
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
private fun RequestCard(request: RideRequest, onReply: () -> Unit, onOpenMap: () -> Unit, modifier: Modifier = Modifier) {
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
                if (request.hasLocation) {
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onReply, modifier = Modifier
                    .weight(1f)
                    .height(44.dp)) {
                    Text(stringResource(R.string.reply))
                }
                OutlinedButton(onClick = onOpenMap, modifier = Modifier
                    .weight(1f)
                    .height(44.dp)) {
                    Text(stringResource(R.string.view_on_map))
                }
            }
        }
    }
}
