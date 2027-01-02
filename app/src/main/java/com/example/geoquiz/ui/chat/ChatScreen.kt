package com.example.geoquiz.ui.chat

import android.Manifest
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.geoquiz.R
import com.example.geoquiz.data.local.database.MessageEntity
import com.example.geoquiz.data.local.database.isOutgoing
import com.example.geoquiz.domain.model.Role
import com.example.geoquiz.security.SecureSms
import com.example.geoquiz.security.SecureState
import com.example.geoquiz.security.SecureStatus
import com.example.geoquiz.ui.common.CollectEvents
import com.example.geoquiz.ui.common.RideRequest
import com.example.geoquiz.ui.common.UiEvent
import com.example.geoquiz.ui.common.formatAgo
import com.example.geoquiz.ui.common.formatClock
import com.example.geoquiz.ui.common.formatDayHeader
import com.example.geoquiz.ui.common.rememberPermissionGate
import com.example.geoquiz.ui.common.startOfDay
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.components.Avatar
import com.example.geoquiz.ui.theme.LocalMapColors
import com.example.geoquiz.util.AppPermissions
import com.example.geoquiz.util.LocationSmsCodec
import com.example.geoquiz.util.PlaceSms
import com.example.geoquiz.util.PlusCode
import com.example.geoquiz.util.RideRequestSms
import com.example.geoquiz.util.RideStatus
import com.example.geoquiz.util.RideStatusSms
import com.example.geoquiz.util.SharedPlace
import com.example.geoquiz.util.hasLocationPermission
import com.example.geoquiz.util.hasPermission

private sealed interface ChatItem {
    val key: String

    data class Day(val label: String, override val key: String) : ChatItem
    data class Message(val message: MessageEntity) : ChatItem {
        override val key: String get() = "m${message.id}"
    }
}

private fun chatItemsOf(messages: List<MessageEntity>): List<ChatItem> {
    val items = mutableListOf<ChatItem>()
    var currentDay = Long.MIN_VALUE
    for (message in messages) {
        val day = startOfDay(message.timestamp)
        if (day != currentDay) {
            currentDay = day
            items += ChatItem.Day(formatDayHeader(message.timestamp), "d$day")
        }
        items += ChatItem.Message(message)
    }
    return items
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    onBack: () -> Unit,
    onRequestRide: (phone: String) -> Unit,
    onOpenMap: () -> Unit,
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissions = rememberPermissionGate()
    var draft by rememberSaveable { mutableStateOf("") }
    var showSecurity by rememberSaveable { mutableStateOf(false) }

    CollectEvents(viewModel.events) { event -> if (event == UiEvent.ClearInput) draft = "" }

    LaunchedEffect(state.messages) { viewModel.markRead(state.messages) }

    val chatItems = remember(state.messages) { chatItemsOf(state.messages) }
    val listState = rememberLazyListState()
    LaunchedEffect(chatItems.size) {
        if (chatItems.isNotEmpty()) listState.animateScrollToItem(chatItems.lastIndex)
    }

    val send: () -> Unit = {
        permissions.run(AppPermissions.SEND_SMS, R.string.permission_sms_needed) { viewModel.sendMessage(draft) }
    }
    val shareLocation: () -> Unit = {
        permissions.run(
            permissions = AppPermissions.LOCATION + AppPermissions.SEND_SMS,
            deniedMessage = R.string.permission_location_needed,
            isSatisfied = { context.hasLocationPermission() && context.hasPermission(Manifest.permission.SEND_SMS) },
        ) { viewModel.shareLocation() }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            AppIcon(R.drawable.icn_back, stringResource(R.string.back))
                        }
                    },
                    title = { ChatTitle(state) },
                    actions = {
                        IconButton(onClick = { showSecurity = true }) {
                            val secure = state.security
                            AppIcon(
                                if (secure.isEncrypted) R.drawable.icn_lock else R.drawable.icn_lock_open,
                                stringResource(R.string.security_title),
                                tint = when (secure.state) {
                                    SecureState.KEY_CHANGED -> MaterialTheme.colorScheme.error
                                    SecureState.NO_KEY -> MaterialTheme.colorScheme.onSurfaceVariant
                                    else -> MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
        bottomBar = {
            Composer(
                role = state.role,
                name = state.name,
                draft = draft,
                onDraftChange = { draft = it },
                isBusy = state.isBusy,
                onSend = send,
                onRequestRide = { onRequestRide(state.phone) },
                onShareLocation = shareLocation,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            state.pinnedRequest?.let { request ->
                PinnedRequest(request, onOpenMap, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(chatItems, key = { it.key }) { item ->
                    when (item) {
                        is ChatItem.Day -> DayChip(item.label)
                        is ChatItem.Message -> MessageBubble(item.message, onSavePlace = viewModel::savePlace)
                    }
                }
            }
        }
    }

    if (showSecurity) {
        SecurityDialog(
            name = state.name,
            status = state.security,
            isBusy = state.isBusy,
            onSendKey = {
                permissions.run(AppPermissions.SEND_SMS, R.string.permission_sms_needed) { viewModel.sendKey() }
            },
            onVerified = {
                viewModel.markVerified()
                showSecurity = false
            },
            onDismiss = { showSecurity = false },
        )
    }
}

/** Explains whether locations to this contact are encrypted, with the safety code to compare. */
@Composable
private fun SecurityDialog(
    name: String,
    status: SecureStatus,
    isBusy: Boolean,
    onSendKey: () -> Unit,
    onVerified: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { AppIcon(if (status.isEncrypted) R.drawable.icn_lock else R.drawable.icn_lock_open, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.security_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(
                        when (status.state) {
                            SecureState.NO_KEY -> R.string.security_no_key
                            SecureState.READY -> R.string.security_ready
                            SecureState.VERIFIED -> R.string.security_verified
                            SecureState.KEY_CHANGED -> R.string.security_changed
                        },
                        name,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                status.safetyCode?.let { code ->
                    Text(stringResource(R.string.safety_code_label), style = MaterialTheme.typography.labelMedium)
                    Text(
                        code,
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(12.dp),
                    )
                    Text(
                        stringResource(R.string.safety_code_hint, name),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    stringResource(R.string.security_scope_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            if (status.safetyCode != null && status.state != SecureState.VERIFIED) {
                TextButton(onClick = onVerified) { Text(stringResource(R.string.codes_match)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onSendKey, enabled = !isBusy) {
                Text(stringResource(if (status.isEncrypted) R.string.resend_my_key else R.string.send_my_key))
            }
        },
    )
}

@Composable
private fun ChatTitle(state: ChatUiState) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Avatar(state.name, size = 40.dp)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(state.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val subtitle = when {
                state.role == Role.RIDER && state.name != state.phone -> stringResource(R.string.chat_subtitle_passenger, state.phone)
                state.role == Role.RIDER -> stringResource(R.string.chat_subtitle_passenger_unsaved)
                state.isSavedRider && state.isAvailable -> stringResource(R.string.chat_subtitle_available, state.phone)
                state.isSavedRider -> stringResource(R.string.chat_subtitle_busy, state.phone)
                else -> state.phone
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (state.role == Role.USER && state.isSavedRider) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (state.isAvailable) Color(0xFF1E8E57) else MaterialTheme.colorScheme.error),
                    )
                }
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DayChip(label: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun MessageBubble(message: MessageEntity, onSavePlace: (SharedPlace) -> Unit) {
    if (SecureSms.isNote(message.message)) {
        NoteChip(message.message)
        return
    }
    val outgoing = message.isOutgoing
    val details = RideRequestSms.parse(message.message)
    val status = RideStatusSms.parse(message.message)
    val place = PlaceSms.parse(message.message)
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val shape = if (outgoing) {
            RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 4.dp, bottomStart = 18.dp)
        } else {
            RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp)
        }
        when {
            details != null -> RideRequestCard(
                pickup = details.pickup,
                destination = details.destination,
                hasExactPoint = details.pickupPoint != null,
                shape = shape,
            )
            status != null -> RideStatusCard(status, shape)
            place != null -> PlaceCard(place, outgoing, shape, onSave = { onSavePlace(place) })
            LocationSmsCodec.isDescription(message.message) ->
                LocationCard(LocationSmsCodec.descriptionDetails(message.message), outgoing, shape)
            outgoing -> Text(
                message.message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .widthIn(max = 290.dp)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
            else -> Text(
                message.message,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .widthIn(max = 290.dp)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
        val time = if (outgoing) stringResource(R.string.time_sent, formatClock(message.timestamp)) else formatClock(message.timestamp)
        Text(
            if (message.isEncrypted) "\uD83D\uDD12 " + stringResource(R.string.encrypted_mark, time) else time,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Key exchange and other security notes, shown small and centred. */
@Composable
private fun NoteChip(text: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** A place someone shared: name, kind and Plus Code, with a button to save it. */
@Composable
private fun PlaceCard(place: SharedPlace, outgoing: Boolean, shape: RoundedCornerShape, onSave: () -> Unit) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.width(270.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppIcon(R.drawable.icn_place, null, tint = MaterialTheme.colorScheme.primary, size = 18.dp)
                Text(place.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Text(
                place.kind.label + " · " + PlusCode.encode(place.point),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (place.note.isNotBlank()) Text(place.note, style = MaterialTheme.typography.bodySmall)
            if (!outgoing) {
                TextButton(onClick = onSave, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.save_place)) }
            }
        }
    }
}

@Composable
private fun RideRequestCard(pickup: String, destination: String, hasExactPoint: Boolean, shape: RoundedCornerShape) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.width(270.dp),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppIcon(R.drawable.icn_bike, null, tint = MaterialTheme.colorScheme.onPrimary, size = 16.dp)
                Text(
                    stringResource(R.string.ride_request_label).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RouteLine(isPickup = true, label = stringResource(R.string.pickup_label), value = pickup)
                if (destination.isNotBlank()) {
                    RouteLine(isPickup = false, label = stringResource(R.string.destination_label), value = destination)
                }
                if (hasExactPoint) {
                    Text(
                        stringResource(R.string.exact_point_included),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/** "Ride accepted", "Rider has arrived"… shown as a small card instead of plain text. */
@Composable
private fun RideStatusCard(status: RideStatus, shape: RoundedCornerShape) {
    val cancelled = status == RideStatus.CANCELLED
    val container = if (cancelled) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (cancelled) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Row(
        modifier = Modifier
            .widthIn(max = 290.dp)
            .clip(shape)
            .background(container)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AppIcon(
            when (status) {
                RideStatus.ACCEPTED -> R.drawable.icn_bike
                RideStatus.ARRIVED -> R.drawable.icn_pin
                RideStatus.COMPLETED -> R.drawable.icn_check
                RideStatus.CANCELLED -> R.drawable.icn_close
            },
            null,
            tint = content,
            size = 18.dp,
        )
        Column {
            Text(status.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = content)
            Text(status.body, style = MaterialTheme.typography.bodySmall, color = content)
        }
    }
}

/** A pickup (ring) or destination (square) line, as on the request screens. */
@Composable
fun RouteLine(isPickup: Boolean, label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val markerModifier = Modifier
            .padding(top = 5.dp)
            .size(10.dp)
        if (isPickup) {
            Box(markerModifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape))
        } else {
            Box(markerModifier.background(MaterialTheme.colorScheme.secondary))
        }
        Text(
            text = "$label $value",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun LocationCard(details: String, outgoing: Boolean, shape: RoundedCornerShape) {
    val mapColors = LocalMapColors.current
    val pinColor = MaterialTheme.colorScheme.primary
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.width(250.dp),
    ) {
        Column {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(mapColors.land),
            ) {
                drawLine(mapColors.road, Offset(0f, size.height * 0.55f), Offset(size.width, size.height * 0.35f), strokeWidth = 10.dp.toPx())
                drawLine(mapColors.road, Offset(size.width * 0.45f, 0f), Offset(size.width * 0.55f, size.height), strokeWidth = 10.dp.toPx())
                val pin = Offset(size.width * 0.5f, size.height * 0.45f)
                drawCircle(Color.White, radius = 12.dp.toPx(), center = pin)
                drawCircle(pinColor, radius = 9.dp.toPx(), center = pin)
                drawCircle(Color.White, radius = 3.dp.toPx(), center = pin)
            }
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(if (outgoing) R.string.my_location else R.string.their_location),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PinnedRequest(request: RideRequest, onOpenMap: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppIcon(R.drawable.icn_bike, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val route = if (request.destination.isBlank()) request.pickup else "${request.pickup} → ${request.destination}"
            Text(
                route,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val ago = formatAgo(request.timestamp)
            Text(
                if (request.hasLocation) stringResource(R.string.pinned_requested_with_location, ago)
                else stringResource(R.string.pinned_requested, ago),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        TextButton(onClick = onOpenMap) {
            Text(stringResource(R.string.map), color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Composer(
    role: Role,
    name: String,
    draft: String,
    onDraftChange: (String) -> Unit,
    isBusy: Boolean,
    onSend: () -> Unit,
    onRequestRide: () -> Unit,
    onShareLocation: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(bottom = 2.dp))
            if (role == Role.USER) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRequestRide,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                    ) {
                        AppIcon(R.drawable.icn_bike, null, tint = MaterialTheme.colorScheme.onPrimary, size = 18.dp)
                        Text(stringResource(R.string.request_ride), modifier = Modifier.padding(start = 8.dp))
                    }
                    Button(
                        onClick = onShareLocation,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                    ) {
                        AppIcon(R.drawable.icn_pin, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, size = 18.dp)
                        Text(stringResource(R.string.share_location), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            } else {
                val quickReplies = listOf(
                    stringResource(R.string.quick_on_my_way),
                    stringResource(R.string.quick_arrived),
                    stringResource(R.string.quick_cant_make_it),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickReplies) { reply ->
                        SuggestionChip(onClick = { onDraftChange(reply) }, label = { Text(reply) })
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (role == Role.RIDER) {
                    FilledIconButton(
                        onClick = onShareLocation,
                        enabled = !isBusy,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                        modifier = Modifier.size(48.dp),
                    ) {
                        AppIcon(R.drawable.icn_pin, stringResource(R.string.share_my_location), tint = MaterialTheme.colorScheme.onSecondaryContainer, size = 20.dp)
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    placeholder = {
                        Text(
                            if (role == Role.USER) stringResource(R.string.message_hint, name) else stringResource(R.string.reply_hint),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.weight(1f),
                )
                FilledIconButton(
                    onClick = onSend,
                    enabled = !isBusy && draft.isNotBlank(),
                    modifier = Modifier.size(48.dp),
                ) {
                    AppIcon(R.drawable.icn_send, stringResource(R.string.send_sms), tint = MaterialTheme.colorScheme.onPrimary, size = 20.dp)
                }
            }
        }
    }
}
