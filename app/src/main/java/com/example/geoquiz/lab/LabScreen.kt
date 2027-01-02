package com.example.geoquiz.lab

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.geoquiz.R
import com.example.geoquiz.data.local.database.PlaceEntity
import com.example.geoquiz.domain.model.GeoMath
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.ui.common.CollectEvents
import com.example.geoquiz.ui.common.rememberPermissionGate
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.components.SectionLabel
import com.example.geoquiz.ui.map.MapPin
import com.example.geoquiz.ui.map.OsmMapView
import com.example.geoquiz.ui.map.PinKind
import com.example.geoquiz.util.AppPermissions
import com.example.geoquiz.util.hasLocationPermission
import java.util.Locale

/**
 * The positioning lab: how the phone works out where it is. Shows the satellites, mobile cells
 * and Wi-Fi networks it hears, lets you record those signals at known points, and then guesses
 * position from signals alone, next to the GPS answer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabScreen(onBack: () -> Unit, viewModel: LabViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissions = rememberPermissionGate()
    var showSave by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    CollectEvents(viewModel.events)

    LaunchedEffect(Unit) {
        permissions.run(
            permissions = AppPermissions.LOCATION,
            deniedMessage = R.string.permission_location_needed,
            isSatisfied = { context.hasLocationPermission() },
        ) { viewModel.start() }
    }
    LaunchedEffect(viewModel) {
        viewModel.exports.collect { csv ->
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, "GeoQuiz fingerprints")
                putExtra(Intent.EXTRA_TEXT, csv)
            }
            context.startActivity(Intent.createChooser(send, context.getString(R.string.lab_export)))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { AppIcon(R.drawable.icn_back, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.lab_title)) },
                actions = {
                    IconButton(onClick = viewModel::exportCsv, enabled = state.fingerprints.isNotEmpty()) {
                        AppIcon(R.drawable.icn_share, stringResource(R.string.lab_export))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.lab_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item { LabMap(state) }
            item { GnssCard(state) }
            item {
                EstimateCard(
                    state = state,
                    onEstimate = viewModel::estimateNow,
                )
            }
            item {
                LabCard(stringResource(R.string.lab_fingerprints_title, state.fingerprints.size)) {
                    Text(stringResource(R.string.lab_fingerprints_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { showSave = true }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.lab_save_here)) }
                        if (state.fingerprints.isNotEmpty()) {
                            OutlinedButton(onClick = { confirmClear = true }) { Text(stringResource(R.string.lab_clear)) }
                        }
                    }
                    state.fingerprints.take(8).forEach { fp ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                fp.label,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                stringResource(R.string.lab_fp_counts, fp.cells.countEntries(), fp.wifi.countEntries()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            IconButton(onClick = { viewModel.deleteFingerprint(fp.id) }) {
                                AppIcon(R.drawable.icn_trash, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error, size = 18.dp)
                            }
                        }
                    }
                }
            }
            item {
                LabCard(stringResource(R.string.lab_cells_title, state.cells.size)) {
                    Text(stringResource(R.string.lab_cells_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (state.cells.isEmpty()) Text(stringResource(R.string.lab_none_heard), style = MaterialTheme.typography.bodyMedium)
                    state.cells.forEach { cell ->
                        SignalRow(
                            title = cell.radio + if (cell.registered) " · " + stringResource(R.string.lab_serving) else "",
                            detail = cell.detail + (cell.timingAdvance?.let { " · TA $it" } ?: ""),
                            dbm = cell.dbm,
                            weak = -120,
                            strong = -70,
                        )
                    }
                }
            }
            item {
                LabCard(stringResource(R.string.lab_wifi_title, state.wifi.size)) {
                    Text(stringResource(R.string.lab_wifi_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = viewModel::scanWifi, enabled = !state.isScanningWifi) {
                        Text(stringResource(if (state.isScanningWifi) R.string.lab_scanning else R.string.lab_scan_wifi))
                    }
                    if (!state.wifiFresh) {
                        Text(stringResource(R.string.lab_wifi_throttled), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    if (state.wifi.isEmpty()) Text(stringResource(R.string.lab_none_heard), style = MaterialTheme.typography.bodyMedium)
                    state.wifi.take(20).forEach { ap ->
                        SignalRow(
                            title = ap.ssid.ifBlank { stringResource(R.string.lab_hidden_network) },
                            detail = ap.bssid + " · " + (if (ap.frequencyMhz >= 4900) "5 GHz" else "2.4 GHz"),
                            dbm = ap.rssi,
                            weak = -95,
                            strong = -45,
                        )
                    }
                }
            }
        }
    }

    if (showSave) {
        SaveFingerprintDialog(
            fix = state.fix,
            places = state.places,
            onSave = { label, place ->
                viewModel.saveFingerprint(label, place)
                showSave = false
            },
            onDismiss = { showSave = false },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.lab_clear_question)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAllFingerprints()
                    confirmClear = false
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.keep)) } },
        )
    }
}

@Composable
private fun LabMap(state: LabUiState) {
    val fix = state.fix
    val result = state.estimate
    val pins = buildList {
        state.fingerprints.forEach { add(MapPin(LatLng(it.latitude, it.longitude), PinKind.MY_HISTORY, it.label)) }
        result?.let { add(MapPin(it.estimate.point, PinKind.ESTIMATE)) }
        fix?.let { add(MapPin(it.point, PinKind.ME)) }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(230.dp)
            .clip(RoundedCornerShape(20.dp)),
    ) {
        OsmMapView(
            pins = pins,
            fitKey = listOf(result?.estimate?.point, fix != null, state.fingerprints.size),
            fitPoints = pins.map { it.point },
            initialCenter = fix?.point ?: com.example.geoquiz.ui.map.DEFAULT_MAP_CENTER,
            initialZoom = 17.0,
            showCodeGrid = true,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun GnssCard(state: LabUiState) {
    LabCard(stringResource(R.string.lab_gnss_title)) {
        val fix = state.fix
        if (fix == null) {
            Text(stringResource(R.string.finding_your_location), style = MaterialTheme.typography.bodyMedium)
        } else {
            Text(
                String.format(Locale.US, "%.6f, %.6f", fix.point.latitude, fix.point.longitude),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                stringResource(R.string.lab_fix_detail, fix.accuracy.toInt(), fix.provider.uppercase(Locale.US)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            stringResource(R.string.lab_satellites, state.gnss.used, state.gnss.visible),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
        state.gnss.byConstellation.entries.sortedByDescending { it.value.first }.forEach { (name, counts) ->
            Text("$name: ${counts.second} / ${counts.first}", style = MaterialTheme.typography.bodySmall)
        }
        Text(stringResource(R.string.lab_gnss_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EstimateCard(state: LabUiState, onEstimate: () -> Unit) {
    LabCard(stringResource(R.string.lab_estimate_title)) {
        Text(stringResource(R.string.lab_estimate_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onEstimate, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.lab_estimate_now)) }
        state.estimate?.let { result ->
            val estimate = result.estimate
            Text(
                String.format(Locale.US, "%.6f, %.6f", estimate.point.latitude, estimate.point.longitude),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                stringResource(
                    if (estimate.method == EstimateMethod.WIFI) R.string.lab_method_wifi else R.string.lab_method_cell,
                    GeoMath.formatDistance(estimate.radiusMeters),
                ),
                style = MaterialTheme.typography.bodySmall,
            )
            result.errorMeters?.let {
                Text(
                    stringResource(R.string.lab_error_vs_gps, GeoMath.formatDistance(it)),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            estimate.matches.forEach { match ->
                Text(
                    stringResource(R.string.lab_match, match.fingerprint.label, String.format(Locale.US, "%.1f", match.signalDistance)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SaveFingerprintDialog(
    fix: Fix?,
    places: List<PlaceEntity>,
    onSave: (label: String, place: PlaceEntity?) -> Unit,
    onDismiss: () -> Unit,
) {
    var label by remember { mutableStateOf("") }
    val nearest = remember(places, fix) {
        val here = fix?.point
        if (here == null) places.take(5) else places.sortedBy { GeoMath.distanceMeters(here, LatLng(it.latitude, it.longitude)) }.take(5)
    }
    var chosen by remember { mutableStateOf<PlaceEntity?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.lab_save_here)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.lab_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.lab_where), style = MaterialTheme.typography.labelLarge)
                ChoiceRow(
                    selected = chosen == null,
                    text = if (fix != null) stringResource(R.string.lab_at_fix, fix.accuracy.toInt()) else stringResource(R.string.lab_no_fix_yet),
                    onClick = { chosen = null },
                )
                nearest.forEach { place ->
                    ChoiceRow(selected = chosen?.id == place.id, text = stringResource(R.string.lab_at_place, place.name), onClick = { chosen = place })
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(label, chosen) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun ChoiceRow(selected: Boolean, text: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LabCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(title)
            content()
        }
    }
}

/** A transmitter with a bar showing its strength between [weak] and [strong] dBm. */
@Composable
private fun SignalRow(title: String, detail: String, dbm: Int, weak: Int, strong: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("$dbm dBm", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
        }
        Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val fraction = ((dbm - weak).toFloat() / (strong - weak)).coerceIn(0.03f, 1f)
        Box(
            Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(5.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

private fun String.countEntries(): Int = if (isBlank()) 0 else split(';').size
