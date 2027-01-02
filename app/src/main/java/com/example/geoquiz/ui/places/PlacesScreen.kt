package com.example.geoquiz.ui.places

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.geoquiz.R
import com.example.geoquiz.data.local.database.PlaceEntity
import com.example.geoquiz.domain.model.GeoMath
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.ui.common.CollectEvents
import com.example.geoquiz.ui.common.Conversation
import com.example.geoquiz.ui.common.UiEvent
import com.example.geoquiz.ui.common.rememberPermissionGate
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.components.Avatar
import com.example.geoquiz.ui.components.EmptyState
import com.example.geoquiz.ui.map.MapPin
import com.example.geoquiz.ui.map.OsmMapView
import com.example.geoquiz.ui.map.PinKind
import com.example.geoquiz.util.AppPermissions
import com.example.geoquiz.util.PlaceKind
import com.example.geoquiz.util.PlusCode

/** This phone's own local map data: named stages, landmarks and estates with Plus Codes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacesScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (id: Int) -> Unit,
    viewModel: PlacesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val permissions = rememberPermissionGate()
    var sharing by remember { mutableStateOf<PlaceRow?>(null) }
    var deleting by remember { mutableStateOf<PlaceEntity?>(null) }
    CollectEvents(viewModel.events)

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { AppIcon(R.drawable.icn_back, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.places_title)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { AppIcon(R.drawable.icn_plus, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) },
                text = { Text(stringResource(R.string.add_place)) },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    placeholder = { Text(stringResource(R.string.search_places)) },
                    leadingIcon = { AppIcon(R.drawable.icn_search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 18.dp) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val rows = state.rows
            if (rows != null && rows.isEmpty()) {
                item {
                    EmptyState(
                        icon = R.drawable.icn_place,
                        title = stringResource(if (state.query.isBlank()) R.string.no_places_title else R.string.no_places_match),
                        body = stringResource(R.string.no_places_body),
                    )
                }
            }
            items(rows.orEmpty(), key = { it.place.id }) { row ->
                PlaceRowCard(
                    row = row,
                    onClick = { onEdit(row.place.id) },
                    onShare = { sharing = row },
                    onDelete = { deleting = row.place },
                )
            }
        }
    }

    sharing?.let { row ->
        ShareDialog(
            placeName = row.place.name,
            contacts = state.contacts,
            onPick = { contact ->
                sharing = null
                permissions.run(AppPermissions.SEND_SMS, R.string.permission_sms_needed) { viewModel.share(row, contact) }
            },
            onDismiss = { sharing = null },
        )
    }
    deleting?.let { place ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_place_question, place.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(place)
                    deleting = null
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.keep)) } },
        )
    }
}

@Composable
private fun PlaceRowCard(row: PlaceRow, onClick: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(R.drawable.icn_place, null, tint = MaterialTheme.colorScheme.primary)
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(row.place.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val distance = row.distanceMeters?.let { " · " + GeoMath.formatDistance(it) }.orEmpty()
                Text(
                    row.kind.label + distance,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(row.plusCode, style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onShare) { AppIcon(R.drawable.icn_share, stringResource(R.string.share_place), size = 20.dp) }
            IconButton(onClick = onDelete) { AppIcon(R.drawable.icn_trash, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error, size = 20.dp) }
        }
    }
}

/** Picks who to send a place to, from recent conversations. */
@Composable
private fun ShareDialog(placeName: String, contacts: List<Conversation>, onPick: (Conversation) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_place_with, placeName)) },
        text = {
            if (contacts.isEmpty()) {
                Text(stringResource(R.string.share_needs_chat))
            } else {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    contacts.take(12).forEach { contact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPick(contact) }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Avatar(contact.name, size = 36.dp)
                            Text(contact.name, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Adds or edits a place: name, kind, exact spot (with its Plus Code) and a note. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceEditScreen(
    onClose: () -> Unit,
    onChoosePoint: (LatLng?) -> Unit,
    viewModel: PlaceEditViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CollectEvents(viewModel.events) { event -> if (event == UiEvent.Done) onClose() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onClose) { AppIcon(R.drawable.icn_close, stringResource(R.string.close)) } },
                title = { Text(stringResource(if (state.isNew) R.string.new_place else R.string.edit_place)) },
                actions = { TextButton(onClick = viewModel::save) { Text(stringResource(R.string.save)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        if (!state.isLoaded) return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = state.name,
                onValueChange = viewModel::setName,
                label = { Text(stringResource(R.string.place_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PlaceKind.entries) { kind ->
                    FilterChip(selected = state.kind == kind, onClick = { viewModel.setKind(kind) }, label = { Text(kind.label) })
                }
            }

            val point = state.point
            Surface(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column {
                    if (point != null) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(190.dp),
                        ) {
                            OsmMapView(
                                pins = listOf(MapPin(point, PinKind.PLACE)),
                                centerOn = point,
                                initialCenter = point,
                                initialZoom = 18.0,
                                showCodeGrid = true,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (point != null) {
                            Text(stringResource(R.string.plus_code_label), style = MaterialTheme.typography.labelMedium)
                            Text(PlusCode.encode(point), style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
                            Text(
                                stringResource(R.string.plus_code_explainer),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(onClick = { onChoosePoint(point) }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.change_spot))
                            }
                        } else {
                            Text(stringResource(R.string.place_point_required), style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = { onChoosePoint(null) }, modifier = Modifier.fillMaxWidth()) {
                                AppIcon(R.drawable.icn_pin, null, tint = MaterialTheme.colorScheme.onPrimary, size = 18.dp)
                                Text(stringResource(R.string.pick_on_map), modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = state.note,
                onValueChange = viewModel::setNote,
                label = { Text(stringResource(R.string.place_note)) },
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            if (!state.isNew) {
                TextButton(onClick = viewModel::delete) {
                    Text(stringResource(R.string.delete_place), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
