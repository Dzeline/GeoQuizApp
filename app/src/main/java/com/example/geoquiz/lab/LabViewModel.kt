package com.example.geoquiz.lab

import android.location.Location
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.geoquiz.R
import com.example.geoquiz.data.local.database.FingerprintDao
import com.example.geoquiz.data.local.database.FingerprintEntity
import com.example.geoquiz.data.local.database.PlaceDao
import com.example.geoquiz.data.local.database.PlaceEntity
import com.example.geoquiz.domain.model.GeoMath
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.location.LiveLocation
import com.example.geoquiz.ui.common.UiEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

/** A GPS/network fix, as the lab shows it. */
data class Fix(val point: LatLng, val accuracy: Float, val provider: String)

/** The last offline estimate and, when a GPS fix was available, how far off it was. */
data class EstimateResult(val estimate: PositionEstimate, val errorMeters: Double?)

data class LabUiState(
    val fix: Fix? = null,
    val gnss: GnssSnapshot = GnssSnapshot(),
    val cells: List<CellReading> = emptyList(),
    val wifi: List<WifiReading> = emptyList(),
    /** False when Android throttled the last Wi-Fi scan and the list is older. */
    val wifiFresh: Boolean = true,
    val isScanningWifi: Boolean = false,
    val fingerprints: List<FingerprintEntity> = emptyList(),
    val places: List<PlaceEntity> = emptyList(),
    val estimate: EstimateResult? = null,
)

/**
 * The positioning lab: watch the signals the phone hears, record them at known points
 * ("fingerprints"), then estimate position from signals alone and compare with GPS.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LabViewModel @Inject constructor(
    private val scanner: SignalScanner,
    liveLocation: LiveLocation,
    private val fingerprintDao: FingerprintDao,
    placeDao: PlaceDao,
) : ViewModel() {

    private val running = MutableStateFlow(false)
    private val cells = MutableStateFlow<List<CellReading>>(emptyList())
    private val wifi = MutableStateFlow(WifiScanResult(emptyList(), fresh = true))
    private val scanningWifi = MutableStateFlow(false)
    private val estimate = MutableStateFlow<EstimateResult?>(null)

    private val fix: Flow<Location?> = running.flatMapLatest { on -> if (on) liveLocation.fixes() else emptyFlow() }
    private val gnss: Flow<GnssSnapshot> = running.flatMapLatest { on -> if (on) scanner.gnss() else emptyFlow() }

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    /** CSV text to hand to the share sheet. */
    private val _exports = Channel<String>(Channel.BUFFERED)
    val exports: Flow<String> = _exports.receiveAsFlow()

    private val signals = combine(cells, wifi, scanningWifi) { c, w, scanning -> Triple(c, w, scanning) }
    private val live = combine(fix.stateIn(viewModelScope, SharingStarted.Eagerly, null), gnss.stateIn(viewModelScope, SharingStarted.Eagerly, GnssSnapshot())) { f, g -> f to g }

    val uiState: StateFlow<LabUiState> = combine(
        live,
        signals,
        fingerprintDao.observeAll(),
        placeDao.observeAll(),
        estimate,
    ) { (location, satellites), (cellList, wifiScan, scanning), fingerprints, places, result ->
        LabUiState(
            fix = location?.let { Fix(LatLng(it.latitude, it.longitude), it.accuracy, it.provider.orEmpty()) },
            gnss = satellites,
            cells = cellList,
            wifi = wifiScan.readings,
            wifiFresh = wifiScan.fresh,
            isScanningWifi = scanning,
            fingerprints = fingerprints,
            places = places,
            estimate = result,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LabUiState())

    /** Call once location permission is granted. */
    fun start() {
        if (running.value) return
        running.value = true
        viewModelScope.launch {
            while (isActive) {
                cells.value = scanner.cells()
                delay(CELL_REFRESH_MS)
            }
        }
        scanWifi()
    }

    fun scanWifi() {
        if (scanningWifi.value) return
        viewModelScope.launch {
            scanningWifi.value = true
            try {
                wifi.value = scanner.wifi()
            } finally {
                scanningWifi.value = false
            }
        }
    }

    /**
     * Records what the phone hears now, at [place]'s point or, without one, at the current fix.
     */
    fun saveFingerprint(label: String, place: PlaceEntity?) {
        val state = uiState.value
        val point: LatLng
        val accuracy: Float
        if (place != null) {
            point = LatLng(place.latitude, place.longitude)
            accuracy = PLACE_ACCURACY_M
        } else {
            val current = state.fix
            if (current == null) {
                _events.trySend(UiEvent.ShowMessage(R.string.lab_need_fix))
                return
            }
            point = current.point
            accuracy = current.accuracy
        }
        if (state.cells.isEmpty() && state.wifi.isEmpty()) {
            _events.trySend(UiEvent.ShowMessage(R.string.lab_no_signals))
            return
        }
        viewModelScope.launch {
            fingerprintDao.insert(
                FingerprintEntity(
                    timestamp = System.currentTimeMillis(),
                    latitude = point.latitude,
                    longitude = point.longitude,
                    accuracy = accuracy,
                    label = label.trim().ifEmpty { place?.name ?: String.format(Locale.US, "%.5f, %.5f", point.latitude, point.longitude) },
                    placeId = place?.id,
                    cells = SignalCodec.encodeCells(state.cells),
                    wifi = SignalCodec.encodeWifi(state.wifi),
                ),
            )
            _events.send(UiEvent.ShowMessage(R.string.lab_fingerprint_saved, listOf(state.cells.size, state.wifi.size)))
        }
    }

    /** Estimates position from the current signals and the saved fingerprints, without GPS. */
    fun estimateNow() {
        val state = uiState.value
        val fingerprints = state.fingerprints.map {
            Fingerprint(it.label, LatLng(it.latitude, it.longitude), SignalCodec.decode(it.cells), SignalCodec.decode(it.wifi))
        }
        if (fingerprints.isEmpty()) {
            _events.trySend(UiEvent.ShowMessage(R.string.lab_need_fingerprints))
            return
        }
        val result = FingerprintLocator.estimate(
            cells = state.cells.associate { it.id to it.dbm },
            wifi = state.wifi.associate { it.bssid to it.rssi },
            fingerprints = fingerprints,
        )
        if (result == null) {
            estimate.value = null
            _events.trySend(UiEvent.ShowMessage(R.string.lab_no_match))
            return
        }
        estimate.value = EstimateResult(result, state.fix?.let { GeoMath.distanceMeters(it.point, result.point) })
    }

    fun deleteFingerprint(id: Int) {
        viewModelScope.launch { fingerprintDao.delete(id) }
    }

    fun deleteAllFingerprints() {
        viewModelScope.launch {
            fingerprintDao.deleteAll()
            estimate.value = null
        }
    }

    /** All fingerprints as CSV (one row per transmitter), for analysis in a spreadsheet. */
    fun exportCsv() {
        val rows = buildString {
            append("fingerprint_id,label,timestamp,latitude,longitude,accuracy_m,type,transmitter,dbm\n")
            uiState.value.fingerprints.forEach { fp ->
                fun row(type: String, id: String, dbm: Int) {
                    append(fp.id).append(',').append(fp.label.replace(',', ' ')).append(',').append(fp.timestamp).append(',')
                    append(String.format(Locale.US, "%.6f,%.6f,%.0f", fp.latitude, fp.longitude, fp.accuracy))
                    append(',').append(type).append(',').append(id).append(',').append(dbm).append('\n')
                }
                SignalCodec.decode(fp.cells).forEach { (id, dbm) -> row("cell", id, dbm) }
                SignalCodec.decode(fp.wifi).forEach { (id, dbm) -> row("wifi", id, dbm) }
            }
        }
        _exports.trySend(rows)
    }

    private companion object {
        const val CELL_REFRESH_MS = 5_000L
        const val PLACE_ACCURACY_M = 10f
    }
}
