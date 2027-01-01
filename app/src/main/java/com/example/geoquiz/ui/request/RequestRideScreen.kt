package com.example.geoquiz.ui.request

import android.Manifest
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import com.example.geoquiz.R
import com.example.geoquiz.ui.common.CollectEvents
import com.example.geoquiz.ui.common.UiEvent
import com.example.geoquiz.ui.common.rememberPermissionGate
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.components.AvailabilityPill
import com.example.geoquiz.ui.components.Avatar
import com.example.geoquiz.util.AppPermissions
import com.example.geoquiz.util.hasLocationPermission
import com.example.geoquiz.util.hasPermission

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestRideScreen(
    onClose: () -> Unit,
    viewModel: RequestRideViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissions = rememberPermissionGate()
    CollectEvents(viewModel.events) { event -> if (event == UiEvent.Done) onClose() }

    val send: () -> Unit = {
        if (state.includeLocation) {
            permissions.run(
                permissions = AppPermissions.SEND_SMS + AppPermissions.LOCATION,
                deniedMessage = R.string.permission_location_needed,
                isSatisfied = { context.hasPermission(Manifest.permission.SEND_SMS) && context.hasLocationPermission() },
            ) { viewModel.send() }
        } else {
            permissions.run(AppPermissions.SEND_SMS, R.string.permission_sms_needed) { viewModel.send() }
        }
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
                    FilterChip(
                        selected = state.includeLocation,
                        onClick = { viewModel.setIncludeLocation(!state.includeLocation) },
                        label = { Text(stringResource(R.string.also_send_location)) },
                        leadingIcon = { AppIcon(R.drawable.icn_target, null, tint = MaterialTheme.colorScheme.primary, size = 16.dp) },
                    )
                    OutlinedTextField(
                        value = state.destination,
                        onValueChange = viewModel::setDestination,
                        label = { Text(stringResource(R.string.destination_optional)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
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
                if (state.includeLocation) {
                    Text(
                        stringResource(R.string.location_follows_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
