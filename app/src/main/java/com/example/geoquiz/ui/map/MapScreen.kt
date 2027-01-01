package com.example.geoquiz.ui.map

import android.content.Context
import android.util.Log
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.geoquiz.R
import com.example.geoquiz.data.local.database.LocationLogEntity
import com.example.geoquiz.data.local.database.isOwn
import com.example.geoquiz.location.LocationData
import com.example.geoquiz.ui.common.CollectEvents
import com.example.geoquiz.ui.common.formatListTime
import com.example.geoquiz.ui.common.rememberPermissionGate
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.components.SectionLabel
import com.example.geoquiz.ui.components.StatusPill
import com.example.geoquiz.util.AppPermissions
import com.example.geoquiz.util.hasLocationPermission
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.osmdroid.config.Configuration
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File
import java.util.Locale

// Nairobi CBD, shown until the first location is logged. Change to your service area.
private const val SERVICE_AREA_LAT = -1.286389
private const val SERVICE_AREA_LON = 36.817223
private const val INITIAL_ZOOM = 15.0
private const val LOCATION_REFRESH_MS = 30_000L

@Composable
fun MapScreen(viewModel: MapViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val permissions = rememberPermissionGate()
    var showGrid by rememberSaveable { mutableStateOf(false) }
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
                    centerLat = focus?.latitude ?: SERVICE_AREA_LAT,
                    centerLon = focus?.longitude ?: SERVICE_AREA_LON,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            OsmMap(logs = state.logs, focus = focus, recenter = recenter, modifier = Modifier.fillMaxSize())
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MapGridToggle(showGrid = showGrid, onChange = { showGrid = it })
            Surface(
                onClick = { recenter++ },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AppIcon(R.drawable.icn_target, stringResource(R.string.center_on_me), tint = MaterialTheme.colorScheme.primary, size = 20.dp)
                }
            }
        }

        LocationCard(
            state = state,
            hasPermission = hasPermission,
            onAllowLocation = askForLocation,
            onShare = viewModel::shareWithTarget,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp),
        )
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
                MyLocationDetails(mine, state, onShare)
            }
        }
    }
}

@Composable
private fun MyLocationDetails(mine: LocationLogEntity, state: MapUiState, onShare: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionLabel(stringResource(R.string.you_are_here))
                Text(
                    String.format(Locale.US, "%.5f, %.5f", mine.latitude, mine.longitude),
                    style = MaterialTheme.typography.titleLarge,
                )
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

/** osmdroid map in offline mode, with a marker per saved location. */
@Composable
private fun OsmMap(logs: List<LocationLogEntity>, focus: LocationLogEntity?, recenter: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val mapView = remember {
        configureOsmdroid(context)
        MapView(context).apply {
            setTileSource(OfflineTileSource())
            setMultiTouchControls(true)
            controller.setZoom(INITIAL_ZOOM)
            controller.setCenter(GeoPoint(SERVICE_AREA_LAT, SERVICE_AREA_LON))
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    LaunchedEffect(logs) {
        mapView.overlays.clear()
        val newestOwnId = logs.firstOrNull { it.isOwn }?.id
        logs.forEach { log ->
            val marker = Marker(mapView)
            marker.setPosition(GeoPoint(log.latitude, log.longitude))
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            marker.setIcon(
                ContextCompat.getDrawable(
                    context,
                    if (log.id == newestOwnId) R.drawable.ic_current_location else R.drawable.ic_history_location,
                )
            )
            marker.setTitle(
                String.format(
                    Locale.getDefault(),
                    "%s\n± %.0f m",
                    formatListTime(log.timestamp),
                    log.accuracy,
                )
            )
            mapView.overlays.add(marker)
        }
        mapView.invalidate()
    }

    LaunchedEffect(focus?.id, recenter) {
        focus?.let { mapView.controller.animateTo(GeoPoint(it.latitude, it.longitude)) }
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}

private fun configureOsmdroid(context: Context) {
    val config = Configuration.getInstance()
    // App-specific storage: needs no storage permission.
    val basePath = File(context.getExternalFilesDir(null), "osmdroid")
    val tileCache = File(basePath, "tiles")
    if (!tileCache.exists() && !tileCache.mkdirs()) {
        Log.e("MapScreen", "Could not create osmdroid tile directory: ${tileCache.absolutePath}")
    }
    config.setOsmdroidBasePath(basePath)
    config.setOsmdroidTileCache(tileCache)
    config.setUserAgentValue(context.packageName)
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
