package com.example.geoquiz.lab

import com.example.geoquiz.domain.model.GeoMath
import com.example.geoquiz.domain.model.LatLng
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * One mobile cell the phone can hear.
 *
 * [id] identifies the cell: the full global id when the phone reports it
 * (`LTE:639-02:tac:ci`), or a local id from the physical cell id and channel for neighbour cells
 * that only report those (`LTE~pci/earfcn`).
 */
data class CellReading(
    val radio: String,
    val id: String,
    val dbm: Int,
    /** Timing advance (distance steps to the tower) for the serving cell, if reported. */
    val timingAdvance: Int? = null,
    val registered: Boolean = false,
    /** Short human-readable details for the lab screen. */
    val detail: String = "",
)

/** One Wi-Fi access point the phone can hear. The name is shown but never stored. */
data class WifiReading(val bssid: String, val ssid: String, val rssi: Int, val frequencyMhz: Int)

/** A fingerprint: the signals heard at a known point. */
data class Fingerprint(
    val label: String,
    val point: LatLng,
    val cells: Map<String, Int>,
    val wifi: Map<String, Int>,
)

enum class EstimateMethod { WIFI, CELL }

data class FingerprintMatch(val fingerprint: Fingerprint, val signalDistance: Double)

data class PositionEstimate(
    val point: LatLng,
    /** Rough uncertainty in metres. */
    val radiusMeters: Double,
    val method: EstimateMethod,
    /** The closest fingerprints, best first. */
    val matches: List<FingerprintMatch>,
)

/**
 * Compact text forms for storing signals in the database: `id,dbm;id,dbm` for cells and
 * `bssid,rssi;…` for Wi-Fi (network names are not stored).
 */
object SignalCodec {

    fun encodeCells(cells: List<CellReading>): String = cells.joinToString(";") { "${it.id},${it.dbm}" }

    fun encodeWifi(wifi: List<WifiReading>): String = wifi.joinToString(";") { "${it.bssid.lowercase()},${it.rssi}" }

    /** Either form back into id → signal strength. */
    fun decode(text: String): Map<String, Int> = text.split(';')
        .mapNotNull { entry ->
            val id = entry.substringBeforeLast(',', "")
            val level = entry.substringAfterLast(',', "").toIntOrNull()
            if (id.isEmpty() || level == null) null else id to level
        }
        .toMap()
}

/**
 * Estimates position from radio signals alone, by comparing what the phone hears now with the
 * fingerprints recorded earlier at known points (weighted k-nearest neighbours).
 *
 * Signal distance is the root-mean-square difference in dBm over all transmitters heard in
 * either scan, a missing transmitter counting as very weak. Wi-Fi is much more local than
 * mobile cells, so a Wi-Fi match is preferred and a cell-only match gets a wider radius.
 */
object FingerprintLocator {

    private const val WIFI_MISSING_DBM = -100
    private const val CELL_MISSING_DBM = -140
    private const val CELL_ONLY_PENALTY = 30.0
    private const val MIN_RADIUS_WIFI = 15.0
    private const val MIN_RADIUS_CELL = 150.0

    fun estimate(
        cells: Map<String, Int>,
        wifi: Map<String, Int>,
        fingerprints: List<Fingerprint>,
        k: Int = 3,
    ): PositionEstimate? {
        val scored = fingerprints.mapNotNull { fp ->
            val wifiShared = wifi.keys.count { it in fp.wifi }
            val cellShared = cells.keys.count { it in fp.cells }
            val wifiDistance = if (wifiShared > 0) rms(wifi, fp.wifi, WIFI_MISSING_DBM) else null
            val cellDistance = if (cellShared > 0) rms(cells, fp.cells, CELL_MISSING_DBM) else null
            val distance = when {
                wifiDistance != null -> wifiDistance + 0.25 * (cellDistance ?: 20.0)
                cellDistance != null -> cellDistance + CELL_ONLY_PENALTY
                else -> return@mapNotNull null
            }
            Triple(fp, distance, wifiDistance != null)
        }.sortedBy { it.second }
        if (scored.isEmpty()) return null

        val best = scored.take(k)
        val weights = best.map { 1.0 / (it.second + 1.0).pow(2) }
        val total = weights.sum()
        val lat = best.indices.sumOf { best[it].first.point.latitude * weights[it] } / total
        val lon = best.indices.sumOf { best[it].first.point.longitude * weights[it] } / total
        val estimate = LatLng(lat, lon)
        val spread = best.indices.sumOf { GeoMath.distanceMeters(estimate, best[it].first.point) * weights[it] } / total
        val method = if (best.first().third) EstimateMethod.WIFI else EstimateMethod.CELL
        val radius = max(spread, if (method == EstimateMethod.WIFI) MIN_RADIUS_WIFI else MIN_RADIUS_CELL)
        return PositionEstimate(estimate, radius, method, best.map { FingerprintMatch(it.first, it.second) })
    }

    private fun rms(a: Map<String, Int>, b: Map<String, Int>, missing: Int): Double {
        val keys = a.keys + b.keys
        val sum = keys.sumOf { key ->
            val d = (a[key] ?: missing) - (b[key] ?: missing)
            (d * d).toDouble()
        }
        return sqrt(sum / keys.size)
    }
}
