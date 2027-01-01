package com.example.geoquiz.ui.riders

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.geoquiz.R
import com.example.geoquiz.ui.common.CollectEvents
import com.example.geoquiz.ui.common.Conversation
import com.example.geoquiz.ui.common.formatListTime
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.components.AvailabilityPill
import com.example.geoquiz.ui.components.Avatar
import com.example.geoquiz.ui.components.EmptyState
import com.example.geoquiz.ui.components.OverflowMenu
import com.example.geoquiz.ui.components.TabHeader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RidersScreen(
    onOpenChat: (phone: String) -> Unit,
    onSwitchRole: () -> Unit,
    viewModel: RidersViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    CollectEvents(viewModel.events)

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                TabHeader(
                    title = stringResource(R.string.tab_riders),
                    subtitle = stringResource(R.string.riders_subtitle),
                ) {
                    OverflowMenu(onSwitchRole = onSwitchRole)
                }
            }
            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    placeholder = { Text(stringResource(R.string.search_riders)) },
                    leadingIcon = { AppIcon(R.drawable.icn_search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 18.dp) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                )
            }
            item {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = !state.onlyAvailable,
                        onClick = { viewModel.setOnlyAvailable(false) },
                        label = { Text(stringResource(R.string.filter_all, state.totalCount)) },
                    )
                    FilterChip(
                        selected = state.onlyAvailable,
                        onClick = { viewModel.setOnlyAvailable(true) },
                        label = { Text(stringResource(R.string.filter_available, state.availableCount)) },
                    )
                }
            }

            if (!state.isLoading && state.riders.isEmpty()) {
                item {
                    if (state.totalCount == 0) {
                        EmptyState(
                            icon = R.drawable.icn_riders,
                            title = stringResource(R.string.no_riders_title),
                            body = stringResource(R.string.no_riders_body),
                        )
                    } else {
                        EmptyState(
                            icon = R.drawable.icn_search,
                            title = stringResource(R.string.no_matches_title),
                            body = stringResource(R.string.no_matches_body),
                        )
                    }
                }
            }

            items(state.riders, key = { it.phone }) { rider ->
                RiderCard(
                    rider = rider,
                    onClick = { onOpenChat(rider.phone) },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }

        ExtendedFloatingActionButton(
            onClick = { showAddDialog = true },
            icon = { AppIcon(R.drawable.icn_plus, null, tint = MaterialTheme.colorScheme.onSecondary, size = 20.dp) },
            text = { Text(stringResource(R.string.add_rider), fontWeight = FontWeight.Bold) },
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
        )
    }

    if (showAddDialog) {
        AddRiderDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { name, phone -> if (viewModel.addRider(name, phone)) showAddDialog = false },
        )
    }
}

@Composable
private fun RiderCard(rider: Conversation, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Avatar(rider.name)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        rider.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        formatListTime(rider.lastTimestamp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        rider.preview.ifEmpty { stringResource(R.string.no_messages_yet) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (rider.unread > 0) {
                        Badge(containerColor = MaterialTheme.colorScheme.primary) { Text(rider.unread.toString()) }
                    }
                }
                AvailabilityPill(rider.isAvailable, Modifier.padding(top = 3.dp))
            }
        }
    }
}

@Composable
private fun AddRiderDialog(onDismiss: () -> Unit, onAdd: (name: String, phone: String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_rider)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.add_rider_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.rider_name_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(stringResource(R.string.rider_phone_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(name, phone) }) { Text(stringResource(R.string.add)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}
