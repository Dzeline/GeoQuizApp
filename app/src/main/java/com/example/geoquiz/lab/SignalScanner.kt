package com.example.geoquiz.lab

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.CellIdentityNr
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.core.location.GnssStatusCompat
import androidx.core.location.LocationManagerCompat
import com.example.geoquiz.di.IoDispatcher
import com.example.geoquiz.util.hasLocationPermission
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** One satellite in view. */
data class Satellite(val constellation: String, val svid: Int, val cn0: Float, val usedInFix: Boolean)

/** What the GPS/GNSS receiver sees. */
data class GnssSnapshot(val satellites: List<Satellite> = emptyList()) {
    val visible: Int get() = satellites.size
    val used: Int get() = satellites.count { it.usedInFix }

    /** Constellation name → (in view, used). */
    val byConstellation: Map<String, Pair<Int, Int>>
        get() = satellites.groupBy { it.constellation }.mapValues { (_, list) -> list.size to list.count { it.usedInFix } }
}

/** A Wi-Fi scan; [fresh] is false when Android throttled the scan and older results were returned. */
data class WifiScanResult(val readings: List<WifiReading>, val fresh: Boolean)

/**
 * Reads the radio signals a phone can hear, for the positioning lab: mobile cells, Wi-Fi access
 * points and GNSS satellites. Everything needs the location permission, and Wi-Fi results also
 * need location turned on. Android limits apps to four Wi-Fi scans every two minutes.
 */
@Singleton
class SignalScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    /** Cells in range, serving cell first. Asks the modem for fresh data where Android allows it. */
    @SuppressLint("MissingPermission") // Checked first.
    suspend fun cells(): List<CellReading> = withContext(io) {
        if (!context.hasLocationPermission()) return@withContext emptyList()
        val telephony = context.getSystemService<TelephonyManager>() ?: return@withContext emptyList()
        val infos: List<CellInfo> = try {
            val fresh = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                withTimeoutOrNull(CELL_TIMEOUT_MS) {
                    suspendCancellableCoroutine<List<CellInfo>> { continuation ->
                        telephony.requestCellInfoUpdate(
                            ContextCompat.getMainExecutor(context),
                            object : TelephonyManager.CellInfoCallback() {
                                override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                                    if (continuation.isActive) continuation.resume(cellInfo.toList())
                                }
                            },
                        )
                    }
                }
            } else {
                null
            }
            fresh ?: telephony.allCellInfo.orEmpty()
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot read cells", e)
            emptyList()
        }
        infos.mapNotNull(::toReading).sortedWith(compareByDescending<CellReading> { it.registered }.thenByDescending { it.dbm })
    }

    /** Starts a Wi-Fi scan and waits up to 10 s for results. */
    @SuppressLint("MissingPermission") // Checked first.
    @Suppress("DEPRECATION") // startScan and SSID: still the only way for ordinary apps.
    suspend fun wifi(): WifiScanResult {
        if (!context.hasLocationPermission()) return WifiScanResult(emptyList(), fresh = false)
        val wifi = context.applicationContext.getSystemService<WifiManager>() ?: return WifiScanResult(emptyList(), false)
        val done = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                done.complete(intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false))
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val fresh = try {
            val started = try {
                wifi.startScan()
            } catch (e: SecurityException) {
                false
            }
            // false: throttled (4 scans per 2 minutes) or Wi-Fi scanning off; use the last results.
            started && (withTimeoutOrNull(WIFI_TIMEOUT_MS) { done.await() } ?: false)
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
        val results = try {
            wifi.scanResults.orEmpty()
        } catch (e: SecurityException) {
            emptyList()
        }
        val readings = results
            .filter { !it.BSSID.isNullOrBlank() }
            .map { WifiReading(it.BSSID.lowercase(), it.SSID.orEmpty(), it.level, it.frequency) }
            .sortedByDescending { it.rssi }
        return WifiScanResult(readings, fresh)
    }

    /** Satellites in view while collected. */
    @SuppressLint("MissingPermission") // Checked first.
    fun gnss(): Flow<GnssSnapshot> {
        if (!context.hasLocationPermission()) return emptyFlow()
        val locationManager = context.getSystemService<LocationManager>() ?: return emptyFlow()
        return callbackFlow {
            val callback = object : GnssStatusCompat.Callback() {
                override fun onSatelliteStatusChanged(status: GnssStatusCompat) {
                    val satellites = (0 until status.satelliteCount).map { i ->
                        Satellite(
                            constellation = constellationName(status.getConstellationType(i)),
                            svid = status.getSvid(i),
                            cn0 = status.getCn0DbHz(i),
                            usedInFix = status.usedInFix(i),
                        )
                    }
                    trySend(GnssSnapshot(satellites))
                }
            }
            val registered = try {
                LocationManagerCompat.registerGnssStatusCallback(
                    locationManager,
                    ContextCompat.getMainExecutor(context),
                    callback,
                )
            } catch (e: SecurityException) {
                false
            }
            if (!registered) Log.w(TAG, "GNSS status not available")
            awaitClose { LocationManagerCompat.unregisterGnssStatusCallback(locationManager, callback) }
        }
    }

    private fun toReading(info: CellInfo): CellReading? = when {
        info is CellInfoLte -> {
            val id = info.cellIdentity
            val signal = info.cellSignalStrength
            val plmn = plmn(id.mccStringCompat(), id.mncStringCompat())
            val ci = id.ci.known()
            val global = if (plmn != null && ci != null) "LTE:$plmn:${id.tac}:$ci" else null
            CellReading(
                radio = "LTE",
                id = global ?: "LTE~${id.pci}/${id.earfcnCompat()}",
                dbm = signal.dbm,
                timingAdvance = signal.timingAdvance.known(),
                registered = info.isRegistered,
                detail = listOfNotNull(plmn, ci?.let { "CI $it" }, "PCI ${id.pci}", id.earfcnCompat()?.let { "EARFCN $it" }).joinToString(" · "),
            )
        }
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info is CellInfoNr -> {
            val id = info.cellIdentity as CellIdentityNr
            val signal = info.cellSignalStrength as CellSignalStrengthNr
            val plmn = plmn(id.mccString, id.mncString)
            val nci = id.nci.takeIf { it != Long.MAX_VALUE }
            CellReading(
                radio = "5G",
                id = if (plmn != null && nci != null) "NR:$plmn:${id.tac}:$nci" else "NR~${id.pci}/${id.nrarfcn}",
                dbm = signal.dbm,
                registered = info.isRegistered,
                detail = listOfNotNull(plmn, nci?.let { "NCI $it" }, "PCI ${id.pci}").joinToString(" · "),
            )
        }
        info is CellInfoGsm -> {
            val id = info.cellIdentity
            val plmn = plmn(id.mccStringCompat(), id.mncStringCompat())
            val cid = id.cid.known()
            CellReading(
                radio = "2G",
                id = if (plmn != null && cid != null) "GSM:$plmn:${id.lac}:$cid" else "GSM~${id.arfcn}/${id.bsic}",
                dbm = info.cellSignalStrength.dbm,
                timingAdvance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) info.cellSignalStrength.timingAdvance.known() else null,
                registered = info.isRegistered,
                detail = listOfNotNull(plmn, cid?.let { "CID $it" }, id.lac.known()?.let { "LAC $it" }).joinToString(" · "),
            )
        }
        info is CellInfoWcdma -> {
            val id = info.cellIdentity
            val plmn = plmn(id.mccStringCompat(), id.mncStringCompat())
            val cid = id.cid.known()
            CellReading(
                radio = "3G",
                id = if (plmn != null && cid != null) "UMTS:$plmn:${id.lac}:$cid" else "UMTS~${id.psc}/${id.uarfcn}",
                dbm = info.cellSignalStrength.dbm,
                registered = info.isRegistered,
                detail = listOfNotNull(plmn, cid?.let { "CID $it" }, "PSC ${id.psc}").joinToString(" · "),
            )
        }
        else -> null
    }

    private fun plmn(mcc: String?, mnc: String?): String? =
        if (mcc.isNullOrBlank() || mnc.isNullOrBlank()) null else "$mcc-$mnc"

    /** Android reports "unknown" as Int.MAX_VALUE (CellInfo.UNAVAILABLE). */
    private fun Int.known(): Int? = takeIf { it != Int.MAX_VALUE && it >= 0 }

    @Suppress("DEPRECATION")
    private fun android.telephony.CellIdentityLte.mccStringCompat(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) mccString else mcc.known()?.toString()

    @Suppress("DEPRECATION")
    private fun android.telephony.CellIdentityLte.mncStringCompat(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) mncString else mnc.known()?.toString()

    private fun android.telephony.CellIdentityLte.earfcnCompat(): Int? = earfcn.known()

    @Suppress("DEPRECATION")
    private fun android.telephony.CellIdentityGsm.mccStringCompat(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) mccString else mcc.known()?.toString()

    @Suppress("DEPRECATION")
    private fun android.telephony.CellIdentityGsm.mncStringCompat(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) mncString else mnc.known()?.toString()

    @Suppress("DEPRECATION")
    private fun android.telephony.CellIdentityWcdma.mccStringCompat(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) mccString else mcc.known()?.toString()

    @Suppress("DEPRECATION")
    private fun android.telephony.CellIdentityWcdma.mncStringCompat(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) mncString else mnc.known()?.toString()

    private fun constellationName(type: Int): String = when (type) {
        GnssStatusCompat.CONSTELLATION_GPS -> "GPS"
        GnssStatusCompat.CONSTELLATION_GLONASS -> "GLONASS"
        GnssStatusCompat.CONSTELLATION_GALILEO -> "Galileo"
        GnssStatusCompat.CONSTELLATION_BEIDOU -> "BeiDou"
        GnssStatusCompat.CONSTELLATION_QZSS -> "QZSS"
        GnssStatusCompat.CONSTELLATION_SBAS -> "SBAS"
        GnssStatusCompat.CONSTELLATION_IRNSS -> "NavIC"
        else -> "Other"
    }

    private companion object {
        const val TAG = "SignalScanner"
        const val CELL_TIMEOUT_MS = 3_000L
        const val WIFI_TIMEOUT_MS = 10_000L
    }
}
