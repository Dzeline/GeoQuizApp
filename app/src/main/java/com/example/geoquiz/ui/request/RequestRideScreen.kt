package com.example.geoquiz.ui.request

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AssistChip
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import com.example.geoquiz.R
import com.example.geoquiz.data.local.database.PlaceEntity
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.ui.picker.PickTarget
import com.example.geoquiz.ui.common.CollectEvents
import com.example.geoquiz.ui.common.UiEvent
import com.example.geoquiz.ui.common.rememberPermissionGate
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.components.AvailabilityPill
import com.example.geoquiz.ui.components.Avatar
import com.example.geoquiz.util.AppPermissions
import com.example.geoquiz.util.hasLocationPermission

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestRideScreen(
    onClose: () -> Unit,
    onPickOnMap: (PickTarget, LatLng?) -> Unit,
    viewModel: RequestRideViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissions = rememberPermissionGate()
    CollectEvents(viewModel.events) { event -> if (event == UiEvent.Done) onClose() }

    val send: () -> Unit = {
        permissions.run(AppPermissions.SEND_SMS, R.string.permission_sms_needed) { viewModel.send() }
    }
    val useMyLocation: () -> Unit = {
        permissions.run(
            permissions = AppPermissions.LOCATION,
            deniedMessage = R.string.permission_location_needed,
            isSatisfied = { context.hasLocationPermission() },
        ) { viewModel.useMyLocation() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onClose) { AppIcon(R.drawable.icn_close, stringResource(R.string.close)) }
                },
                title = { Text(stringResource(R.string.request_a_ride), style = MaterialTheme.typography.headlineSmall) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = send,
                    enabled = !state.isSending,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                ) {
                    AppIcon(R.drawable.icn_send, null, tint = MaterialTheme.colorScheme.onPrimary, size = 20.dp)
                    Text(
                        stringResource(if (state.isSending) R.string.sending else R.string.send_ride_request),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
                Text(
                    stringResource(R.string.sms_cost_note, state.smsCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Avatar(state.name, size = 40.dp)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.sending_to), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            if (state.name == state.phone) state.phone else "${state.name} · ${state.phone}",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    if (state.isSavedRider) AvailabilityPill(state.isAvailable)
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = state.pickup,
                        onValueChange = viewModel::setPickup,
                        label = { Text(stringResource(R.string.pickup_point_required)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    PointRow(
                        point = state.pickupPoint,
                        isLocating = state.isLocating,
                        onUseMyLocation = useMyLocation,
                        onPickOnMap = { onPickOnMap(PickTarget.PICKUP, state.pickupPoint) },
                        onClear = { viewModel.clearPoint(PickTarget.PICKUP) },
                    )
                    if (state.pickupPoint == null) {
                        PlaceChips(state.places) { viewModel.usePlace(PickTarget.PICKUP, it) }
                    }
                    OutlinedTextField(
                        value = state.destination,
                        onValueChange = viewModel::setDestination,
                        label = { Text(stringResource(R.string.destination_optional)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    PointRow(
                        point = state.destinationPoint,
                        isLocating = false,
                        onUseMyLocation = null,
                        onPickOnMap = { onPickOnMap(PickTarget.DROPOFF, state.destinationPoint ?: state.pickupPoint) },
                        onClear = { viewModel.clearPoint(PickTarget.DROPOFF) },
                    )
                    if (state.destinationPoint == null) {
                        PlaceChips(state.places) { viewModel.usePlace(PickTarget.DROPOFF, it) }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.sms_preview_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    state.smsPreview,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(14.dp),
                )
                Text(
                    stringResource(R.string.exact_point_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppIcon(
                        if (state.security.isEncrypted) R.drawable.icn_lock else R.drawable.icn_lock_open,
                        null,
                        tint = if (state.security.isEncrypted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        size = 16.dp,
                    )
                    Text(
                        stringResource(if (state.security.isEncrypted) R.string.points_encrypted else R.string.points_not_encrypted_yet),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Saved places as one-tap shortcuts. */
@Composable
private fun PlaceChips(places: List<PlaceEntity>, onPick: (PlaceEntity) -> Unit) {
    if (places.isEmpty()) return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(places, key = { it.id }) { place ->
            SuggestionChip(
                onClick = { onPick(place) },
                label = { Text(place.name, maxLines = 1) },
                icon = { AppIcon(R.drawable.icn_place, null, tint = MaterialTheme.colorScheme.primary, size = 16.dp) },
            )
        }
    }
}

/** "Use my location" / "Pick on map" buttons, or the chosen point with a clear button. */
@Composable
private fun PointRow(
    point: LatLng?,
    isLocating: Boolean,
    onUseMyLocation: (() -> Unit)?,
    onPickOnMap: () -> Unit,
    onClear: () -> Unit,
) {
    if (point != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(R.drawable.icn_pin, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, size = 18.dp)
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
            ) {
                Text(
                    stringResource(R.string.exact_point_set),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    String.format(Locale.US, "%.5f, %.5f", point.latitude, point.longitude),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            TextButton(onClick = onPickOnMap) { Text(stringResource(R.string.change)) }
            IconButton(onClick = onClear) {
                AppIcon(R.drawable.icn_close, stringResource(R.string.clear_point), tint = MaterialTheme.colorScheme.onPrimaryContainer, size = 18.dp)
            }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onUseMyLocation != null) {
                AssistChip(
                    onClick = onUseMyLocation,
                    enabled = !isLocating,
                    label = { Text(stringResource(if (isLocating) R.string.locating else R.string.use_my_location)) },
                    leadingIcon = { AppIcon(R.drawable.icn_target, null, tint = MaterialTheme.colorScheme.primary, size = 16.dp) },
                )
            }
            AssistChip(
                onClick = onPickOnMap,
                label = { Text(stringResource(R.string.pick_on_map)) },
                leadingIcon = { AppIcon(R.drawable.icn_pin, null, tint = MaterialTheme.colorScheme.primary, size = 16.dp) },
            )
        }
    }
}
