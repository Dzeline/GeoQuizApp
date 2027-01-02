package com.example.geoquiz.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.geoquiz.R
import com.example.geoquiz.data.local.database.LocationLogEntity
import com.example.geoquiz.data.local.database.PlaceEntity
import com.example.geoquiz.data.local.database.isOwn
import com.example.geoquiz.domain.model.GeoMath
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.location.LocationData
import com.example.geoquiz.ui.common.CollectEvents
import com.example.geoquiz.ui.common.formatListTime
import com.example.geoquiz.ui.common.rememberPermissionGate
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.components.SectionLabel
import com.example.geoquiz.ui.components.StatusPill
import com.example.geoquiz.util.AppPermissions
import com.example.geoquiz.util.PlusCode
import com.example.geoquiz.util.hasLocationPermission
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale

private const val LOCATION_REFRESH_MS = 30_000L

@Composable
fun MapScreen(
    onOpenPlaces: () -> Unit,
    onOpenLab: () -> Unit,
    onSaveSpot: (LatLng) -> Unit,
    viewModel: MapViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val permissions = rememberPermissionGate()
    var showGrid by rememberSaveable { mutableStateOf(false) }
    var showCodeGrid by rememberSaveable { mutableStateOf(false) }
    var hasPermission by remember { mutableStateOf(context.hasLocationPermission()) }
    var recenter by remember { mutableIntStateOf(0) }
    CollectEvents(viewModel.events)

    val askForLocation: () -> Unit = {
        permissions.run(
            permissions = AppPermissions.LOCATION,
            deniedMessage = R.string.permission_location_needed,
            isSatisfied = { context.hasLocationPermission() },
        ) { hasPermission = true }
    }

    LaunchedEffect(Unit) { if (!hasPermission) askForLocation() }

    // Record this phone's location every 30 s while the map is on screen.
    LaunchedEffect(hasPermission) {
        if (!hasPermission) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                viewModel.recordCurrentLocation()
                delay(LOCATION_REFRESH_MS)
            }
        }
    }

    val focus = state.myLatest ?: state.logs.firstOrNull()

    Box(Modifier.fillMaxSize()) {
        if (showGrid) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
                    .padding(top = 72.dp, start = 16.dp, end = 16.dp),
            ) {
                LocationGrid(
                    logs = state.logs,
                    centerLat = focus?.latitude ?: DEFAULT_MAP_CENTER.latitude,
                    centerLon = focus?.longitude ?: DEFAULT_MAP_CENTER.longitude,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            val newestOwnId = state.myLatest?.id
            OsmMapView(
                pins = state.places.map { place ->
                    MapPin(LatLng(place.latitude, place.longitude), PinKind.PLACE, place.name)
                } + state.logs.map { log ->
                    MapPin(
                        point = LatLng(log.latitude, log.longitude),
                        kind = when {
                            log.id == newestOwnId -> PinKind.MY_LATEST
                            log.isOwn -> PinKind.MY_HISTORY
                            else -> PinKind.RECEIVED
                        },
                        title = String.format(
                            Locale.getDefault(),
                            "%s\n± %.0f m",
                            formatListTime(log.timestamp),
                            log.accuracy,
                        ),
                    )
                }
                    // Older fixes at the same spot must not hide the newest one: draw it last (on top).
                    .sortedBy { it.kind == PinKind.MY_LATEST },
                centerOn = focus?.let { LatLng(it.latitude, it.longitude) },
                centerKey = focus?.id to recenter,
                initialCenter = focus?.let { LatLng(it.latitude, it.longitude) } ?: DEFAULT_MAP_CENTER,
                showCodeGrid = showCodeGrid,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MapGridToggle(showGrid = showGrid, onChange = { showGrid = it })
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MapButton(R.drawable.icn_target, stringResource(R.string.center_on_me)) { recenter++ }
                if (!showGrid) {
                    MapButton(R.drawable.icn_grid, stringResource(R.string.plus_code_grid), selected = showCodeGrid) { showCodeGrid = !showCodeGrid }
                }
                MapButton(R.drawable.icn_place, stringResource(R.string.places_title), onClick = onOpenPlaces)
                MapButton(R.drawable.icn_signal, stringResource(R.string.lab_title), onClick = onOpenLab)
            }
        }

        LocationCard(
            state = state,
            hasPermission = hasPermission,
            onAllowLocation = askForLocation,
            onShare = viewModel::shareWithTarget,
            onSaveSpot = onSaveSpot,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp),
        )
    }
}

@Composable
private fun MapButton(icon: Int, description: String, selected: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp,
        modifier = Modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            AppIcon(icon, description, tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary, size = 20.dp)
        }
    }
}

@Composable
private fun MapGridToggle(showGrid: Boolean, onChange: (Boolean) -> Unit) {
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
        Row(Modifier.padding(4.dp)) {
            ToggleOption(stringResource(R.string.map_view), selected = !showGrid) { onChange(false) }
            ToggleOption(stringResource(R.string.grid_view), selected = showGrid) { onChange(true) }
        }
    }
}

@Composable
private fun ToggleOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { this.selected = selected },
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp))
    }
}

@Composable
private fun LocationCard(
    state: MapUiState,
    hasPermission: Boolean,
    onAllowLocation: () -> Unit,
    onShare: () -> Unit,
    onSaveSpot: (LatLng) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val mine = state.myLatest
            if (mine == null) {
                Text(stringResource(R.string.waiting_for_fix), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(if (hasPermission) R.string.waiting_for_fix_body else R.string.location_off_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!hasPermission) {
                    Button(onClick = onAllowLocation, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.allow_location))
                    }
                }
            } else {
                MyLocationDetails(mine, state, onShare, onSaveSpot)
            }
        }
    }
}

@Composable
private fun MyLocationDetails(mine: LocationLogEntity, state: MapUiState, onShare: () -> Unit, onSaveSpot: (LatLng) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionLabel(stringResource(R.string.you_are_here))
                Text(
                    String.format(Locale.US, "%.5f, %.5f", mine.latitude, mine.longitude),
                    style = MaterialTheme.typography.titleLarge,
                )
                val here = LatLng(mine.latitude, mine.longitude)
                val nearest = state.places.minByOrNull { GeoMath.distanceMeters(here, LatLng(it.latitude, it.longitude)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        plusCodeLine(here, nearest),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    TextButton(onClick = { onSaveSpot(here) }) { Text(stringResource(R.string.save_spot)) }
                }
            }
            StatusPill(
                String.format(Locale.US, "± %.0f m", mine.accuracy),
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCell(stringResource(R.string.stat_source), mine.provider?.uppercase(Locale.US) ?: "—", Modifier.weight(1f))
            StatCell(
                stringResource(R.string.stat_signal),
                if (mine.signalDbm == LocationData.NO_SIGNAL) "—" else "${mine.signalDbm} dBm",
                Modifier.weight(1f),
            )
            StatCell(stringResource(R.string.stat_updated), formatListTime(mine.timestamp), Modifier.weight(1f))
        }
        val target = state.shareTarget
        if (target != null) {
            Button(
                onClick = onShare,
                enabled = !state.isSending,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                AppIcon(R.drawable.icn_send, null, tint = MaterialTheme.colorScheme.onPrimary, size = 18.dp)
                Text(stringResource(R.string.send_location_to, target.name), modifier = Modifier.padding(start = 8.dp))
            }
        } else {
            Text(
                stringResource(R.string.share_needs_chat),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "6GFRP448+98", or "P448+98 · Free Area Stage" when a saved place is near enough to shorten it. */
private fun plusCodeLine(here: LatLng, nearest: PlaceEntity?): String {
    val full = PlusCode.encode(here)
    nearest ?: return full
    val short = PlusCode.shorten(full, LatLng(nearest.latitude, nearest.longitude))
    return if (short == full) full else "$short · ${nearest.name}"
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

private const val GRID_SPAN_DEGREES = 0.1
private const val GRID_SIZE = 10

/**
 * A 10 × 10 grid covering about 11 km around the centre, for phones with no map tiles.
 * North is up; the cell holding the newest location gets a pin.
 */
@Composable
private fun LocationGrid(logs: List<LocationLogEntity>, centerLat: Double, centerLon: Double, modifier: Modifier = Modifier) {
    val cellSize = GRID_SPAN_DEGREES / GRID_SIZE
    val originLat = centerLat - GRID_SPAN_DEGREES / 2
    val originLon = centerLon - GRID_SPAN_DEGREES / 2
    val newestId = logs.firstOrNull()?.id
    val colors = MaterialTheme.colorScheme

    Column(modifier.aspectRatio(1f)) {
        for (row in GRID_SIZE - 1 downTo 0) {
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                for (col in 0 until GRID_SIZE) {
                    val minLat = originLat + row * cellSize
                    val minLon = originLon + col * cellSize
                    val inCell = logs.filter {
                        it.latitude >= minLat && it.latitude < minLat + cellSize &&
                            it.longitude >= minLon && it.longitude < minLon + cellSize
                    }
                    val hasNewest = inCell.any { it.id == newestId }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(1.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                when {
                                    hasNewest -> colors.primary
                                    inCell.isNotEmpty() -> colors.tertiaryContainer
                                    else -> colors.surfaceVariant
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (hasNewest) AppIcon(R.drawable.icn_pin, null, tint = colors.onPrimary, size = 14.dp)
                    }
                }
            }
        }
    }
}
