package com.example.geoquiz.ui.ride

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.geoquiz.R
import com.example.geoquiz.domain.model.GeoMath
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.domain.model.RideStage
import com.example.geoquiz.ui.common.CollectEvents
import com.example.geoquiz.ui.common.UiEvent
import com.example.geoquiz.ui.common.rememberPermissionGate
import com.example.geoquiz.ui.common.toast
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.map.DEFAULT_MAP_CENTER
import com.example.geoquiz.ui.map.MapPin
import com.example.geoquiz.ui.map.OsmMapView
import com.example.geoquiz.ui.map.PinKind
import com.example.geoquiz.util.AppPermissions
import com.example.geoquiz.util.hasLocationPermission
import java.util.Locale

/**
 * Full-screen map for an accepted ride: the route to the pickup, then to the drop-off, with
 * buttons for each step and a hand-off to a turn-by-turn navigation app.
 */
@Composable
fun RideSessionScreen(
    onBack: () -> Unit,
    onMessage: (phone: String) -> Unit,
    viewModel: RideSessionViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissions = rememberPermissionGate()
    var confirmCancel by remember { mutableStateOf(false) }
    var recenter by remember { mutableIntStateOf(0) }

    CollectEvents(viewModel.events) { event -> if (event == UiEvent.Done) onBack() }

    LaunchedEffect(Unit) {
        permissions.run(
            permissions = AppPermissions.LOCATION,
            deniedMessage = R.string.permission_location_needed,
            isSatisfied = { context.hasLocationPermission() },
        ) { viewModel.startLocationUpdates() }
    }

    // Keep the screen on while riding.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val ride = state.ride
    if (ride == null) {
        // Ride finished or cancelled elsewhere.
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val sms: (() -> Unit) -> Unit = { action ->
        permissions.run(AppPermissions.SEND_SMS, R.string.permission_sms_needed, action = action)
    }

    Box(Modifier.fillMaxSize()) {
        val pins = buildList {
            state.pickupPoint?.let { add(MapPin(it, PinKind.PICKUP, ride.pickupLabel)) }
            ride.destinationPoint?.let { add(MapPin(it, PinKind.DROPOFF, ride.destinationLabel)) }
            state.myLocation?.let { add(MapPin(it, PinKind.ME)) }
        }
        // Fit the whole route when the stage changes, the first route arrives, or the rider asks.
        val fitPoints = listOfNotNull(state.myLocation, state.targetPoint) + state.route?.points.orEmpty()
        OsmMapView(
            pins = pins,
            route = state.route,
            fitKey = listOf(ride.stage, state.myLocation != null, state.route != null, recenter),
            fitPoints = fitPoints,
            initialCenter = state.targetPoint ?: state.myLocation ?: DEFAULT_MAP_CENTER,
            modifier = Modifier.fillMaxSize(),
        )

        // Top: back + stage chip.
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RoundMapButton(icon = R.drawable.icn_back, description = stringResource(R.string.back), onClick = onBack)
            Box(Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 4.dp,
                ) {
                    Text(
                        stringResource(
                            if (ride.stage == RideStage.TO_PICKUP) R.string.stage_to_pickup else R.string.stage_to_dropoff,
                            ride.passengerName,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
            RoundMapButton(icon = R.drawable.icn_target, description = stringResource(R.string.show_whole_route), onClick = { recenter++ })
        }

        // Bottom: what's next and the actions.
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 12.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val isPickup = ride.stage == RideStage.TO_PICKUP
                Text(
                    stringResource(if (isPickup) R.string.pickup_label else R.string.destination_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    ride.targetLabel.ifBlank { stringResource(R.string.no_place_name) },
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                DistanceLine(state)

                val target = state.targetPoint
                if (target != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { openNavigation(context, target, ride.targetLabel.ifBlank { context.getString(if (isPickup) R.string.pickup_label else R.string.destination_label) }) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            AppIcon(R.drawable.icn_navigate, null, tint = MaterialTheme.colorScheme.onPrimary, size = 18.dp)
                            Text(stringResource(R.string.navigate), modifier = Modifier.padding(start = 8.dp))
                        }
                        OutlinedButton(
                            onClick = { onMessage(ride.passengerPhone) },
                            modifier = Modifier.height(48.dp),
                        ) {
                            AppIcon(R.drawable.icn_chat, stringResource(R.string.message), tint = MaterialTheme.colorScheme.primary, size = 18.dp)
                        }
                    }
                } else {
                    Text(
                        stringResource(if (isPickup) R.string.no_pickup_point else R.string.no_dropoff_point),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isPickup) {
                            Button(
                                onClick = { sms(viewModel::askForLocation) },
                                enabled = !state.isSending,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Text(stringResource(R.string.ask_for_location))
                            }
                        }
                        OutlinedButton(
                            onClick = { onMessage(ride.passengerPhone) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Text(stringResource(R.string.message))
                        }
                    }
                }

                Button(
                    onClick = { sms(if (isPickup) viewModel::arrivedAtPickup else viewModel::completeRide) },
                    enabled = !state.isSending,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    AppIcon(
                        if (isPickup) R.drawable.icn_check else R.drawable.icn_flag,
                        null,
                        tint = MaterialTheme.colorScheme.onSecondary,
                        size = 18.dp,
                    )
                    Text(
                        stringResource(if (isPickup) R.string.arrived_at_pickup else R.string.complete_ride),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(
                            if (state.route?.isStraightLine == false) R.string.route_attribution else R.string.map_attribution,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { confirmCancel = true }, enabled = !state.isSending) {
                        Text(stringResource(R.string.cancel_ride), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text(stringResource(R.string.cancel_ride_question)) },
            text = { Text(stringResource(R.string.cancel_ride_body, ride.passengerName)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancel = false
                    sms(viewModel::cancelRide)
                }) { Text(stringResource(R.string.cancel_ride), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancel = false }) { Text(stringResource(R.string.keep_ride)) }
            },
        )
    }
}

/** "2.4 km by road · about 6 min", or the straight-line distance and a compass arrow when offline. */
@Composable
private fun DistanceLine(state: RideSessionUiState) {
    val route = state.route
    val straight = state.straightDistanceMeters
    val bearing = state.bearingToTarget
    when {
        state.targetPoint == null -> Unit
        state.myLocation == null -> InfoText(stringResource(R.string.finding_your_location))
        route != null && !route.isStraightLine -> InfoText(
            stringResource(
                R.string.route_summary,
                GeoMath.formatDistance(route.distanceMeters),
                GeoMath.formatDuration(route.durationSeconds),
            ),
        )
        straight != null && bearing != null -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // The navigate icon points north-east, so turn it 45° less than the bearing.
            AppIcon(
                R.drawable.icn_navigate,
                null,
                tint = MaterialTheme.colorScheme.primary,
                size = 20.dp,
                modifier = Modifier.rotate((bearing - 45.0).toFloat()),
            )
            InfoText(
                stringResource(
                    R.string.straight_line_summary,
                    GeoMath.formatDistance(straight),
                    GeoMath.compassDirection(bearing),
                    GeoMath.formatDuration(GeoMath.estimateSeconds(straight)),
                ),
            )
        }
    }
    if (state.isRouting && route == null && state.myLocation != null) {
        InfoText(stringResource(R.string.finding_route))
    }
}

@Composable
private fun InfoText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun RoundMapButton(icon: Int, description: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp,
        modifier = Modifier.size(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            AppIcon(icon, description, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/**
 * Hands the point to a navigation app (OsmAnd, Organic Maps, Google Maps…) for spoken
 * turn-by-turn directions. A geo: link works with any of them.
 */
private fun openNavigation(context: Context, point: LatLng, label: String) {
    val coordinates = String.format(Locale.US, "%.6f,%.6f", point.latitude, point.longitude)
    val name = label.replace("(", "").replace(")", "")
    val uri = Uri.parse("geo:$coordinates?q=$coordinates(${Uri.encode(name)})")
    val intent = Intent(Intent.ACTION_VIEW, uri)
    try {
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.navigate_with)))
    } catch (_: ActivityNotFoundException) {
        context.toast(R.string.no_navigation_app)
    }
}
