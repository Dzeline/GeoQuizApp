package com.example.geoquiz.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.geoquiz.R
import com.example.geoquiz.data.local.database.LocationLogEntity
import com.example.geoquiz.data.local.database.hasCoordinates
import com.example.geoquiz.data.local.database.isOwn
import com.example.geoquiz.domain.repository.LocationLogRepository
import com.example.geoquiz.domain.repository.RiderRepository
import com.example.geoquiz.location.LocationData
import com.example.geoquiz.ui.common.displayName
import com.example.geoquiz.ui.common.formatClock
import com.example.geoquiz.ui.common.formatDayHeader
import com.example.geoquiz.ui.common.startOfDay
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.components.EmptyState
import com.example.geoquiz.ui.components.SectionLabel
import com.example.geoquiz.ui.components.TabHeader
import com.example.geoquiz.util.samePhoneNumber
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.Locale
import javax.inject.Inject

data class HistoryEntry(val log: LocationLogEntity, val fromName: String?)
data class HistoryDay(val label: String, val entries: List<HistoryEntry>)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    logRepository: LocationLogRepository,
    riderRepository: RiderRepository,
) : ViewModel() {

    /** Logs grouped by day, newest first; null until the first load finishes. */
    val days: StateFlow<List<HistoryDay>?> = combine(logRepository.getAllLogs(), riderRepository.getAllRiders()) { logs, riders ->
        logs.filter { it.hasCoordinates }
            .groupBy { startOfDay(it.timestamp) }
            .entries
            .sortedByDescending { it.key }
            .map { (day, dayLogs) ->
                HistoryDay(
                    label = formatDayHeader(day),
                    entries = dayLogs.map { log ->
                        val from = log.source?.let { source ->
                            riders.firstOrNull { samePhoneNumber(it.phoneNumber, source) }?.displayName() ?: source
                        }
                        HistoryEntry(log, from)
                    },
                )
            }
    }.stateIn<List<HistoryDay>?>(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Every location recorded on this phone or received by SMS, grouped by day. */
@Composable
fun HistoryScreen(
    onOpenMap: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val days by viewModel.days.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            TabHeader(title = stringResource(R.string.tab_history), subtitle = stringResource(R.string.history_subtitle)) {
                OutlinedButton(onClick = onOpenMap) {
                    AppIcon(R.drawable.icn_pin, null, tint = MaterialTheme.colorScheme.primary, size = 16.dp)
                    Text(stringResource(R.string.on_map), modifier = Modifier.padding(start = 6.dp))
                }
            }
        }

        val list = days
        if (list != null && list.isEmpty()) {
            item {
                EmptyState(
                    icon = R.drawable.icn_history,
                    title = stringResource(R.string.no_history_title),
                    body = stringResource(R.string.no_history_body),
                )
            }
        }

        list.orEmpty().forEach { day ->
            item(key = "day-${day.label}") {
                SectionLabel(day.label, Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp))
            }
            items(day.entries, key = { it.log.id }) { entry ->
                HistoryRow(entry, Modifier.padding(horizontal = 20.dp))
            }
        }
    }
}

@Composable
private fun HistoryRow(entry: HistoryEntry, modifier: Modifier = Modifier) {
    val log = entry.log
    val own = log.isOwn
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (own) colors.primaryContainer else colors.tertiaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(R.drawable.icn_pin, null, tint = if (own) colors.onPrimaryContainer else colors.onTertiaryContainer, size = 20.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row {
                    Text(
                        if (own) stringResource(R.string.my_location) else stringResource(R.string.from_name, entry.fromName.orEmpty()),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Text(formatClock(log.timestamp), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
                Text(
                    String.format(Locale.US, "%.5f, %.5f", log.latitude, log.longitude),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    metaLine(log),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

private fun metaLine(log: LocationLogEntity): String = buildList {
    add(String.format(Locale.US, "± %.0f m", log.accuracy))
    log.provider?.let { add(it.uppercase(Locale.US)) }
    if (log.signalDbm != LocationData.NO_SIGNAL) add("${log.signalDbm} dBm")
    if (log.timingAdvance != LocationData.NO_TIMING_ADVANCE) add("TA ${log.timingAdvance}")
}.joinToString(" · ")
