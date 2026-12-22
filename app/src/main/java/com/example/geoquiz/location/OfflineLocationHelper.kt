package com.example.geoquiz.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoWcdma
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.getSystemService
import com.example.geoquiz.di.IoDispatcher
import com.example.geoquiz.util.SharedLocation
import com.example.geoquiz.util.hasLocationPermission
import com.example.geoquiz.util.hasPermission
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Result of an offline location lookup. */
data class LocationData(
    /** True when real coordinates were found. */
    val success: Boolean,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracy: Float = 0f,
    val signalDbm: Int = NO_SIGNAL,
    val timingAdvance: Int = NO_TIMING_ADVANCE,
    /** "gps", "network" or "passive". */
    val provider: String? = null,
) {
    fun toSharedLocation() = SharedLocation(latitude, longitude, accuracy, signalDbm, timingAdvance)

    companion object {
        const val NO_SIGNAL = -999
        const val NO_TIMING_ADVANCE = -1
    }
}

/**
 * Finds the phone's location without mobile data: the freshest last-known fix from GPS,
 * the network (cell towers / Wi-Fi) or other apps, plus the serving cell's signal strength.
 */
@Singleton
class OfflineLocationHelper @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    suspend fun fetchOfflineLocation(): LocationData = withContext(ioDispatcher) { fetch() }

    private fun fetch(): LocationData {
        if (!context.hasLocationPermission()) {
            Log.w(TAG, "Location permission not granted.")
            return LocationData(success = false)
        }

        val cell = readServingCell()
        val location = freshestLastKnownLocation()

        if (location == null) {
            Log.d(TAG, "No last-known location from any provider.")
            return LocationData(
                success = false,
                signalDbm = cell?.dbm ?: LocationData.NO_SIGNAL,
                timingAdvance = cell?.timingAdvance ?: LocationData.NO_TIMING_ADVANCE,
            )
        }

        Log.d(TAG, "Using ${location.provider} fix, accuracy ${location.accuracy} m.")
        return LocationData(
            success = true,
            latitude = location.latitude,
            longitude = location.longitude,
            accuracy = location.accuracy,
            signalDbm = cell?.dbm ?: LocationData.NO_SIGNAL,
            timingAdvance = cell?.timingAdvance ?: LocationData.NO_TIMING_ADVANCE,
            provider = location.provider,
        )
    }

    @SuppressLint("MissingPermission") // Checked in fetch().
    private fun freshestLastKnownLocation(): Location? {
        val locationManager = context.getSystemService<LocationManager>() ?: return null
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )
        return providers
            .mapNotNull { provider ->
                try {
                    locationManager.getLastKnownLocation(provider)
                } catch (e: SecurityException) {
                    Log.w(TAG, "No permission for $provider", e)
                    null
                } catch (e: IllegalArgumentException) {
                    null // Provider not present on this device.
                }
            }
            .maxByOrNull { it.time }
    }

    private data class CellSignal(val dbm: Int, val timingAdvance: Int)

    @SuppressLint("MissingPermission") // Checked below.
    private fun readServingCell(): CellSignal? {
        if (!context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) return null
        val telephony = context.getSystemService<TelephonyManager>() ?: return null

        val cells: List<CellInfo> = try {
            telephony.allCellInfo.orEmpty()
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot read cell info", e)
            emptyList()
        }

        for (info in cells) {
            if (!info.isRegistered) continue
            when (info) {
                is CellInfoLte -> return CellSignal(
                    dbm = info.cellSignalStrength.dbm,
                    timingAdvance = info.cellSignalStrength.timingAdvance,
                )
                is CellInfoGsm -> return CellSignal(info.cellSignalStrength.dbm, LocationData.NO_TIMING_ADVANCE)
                is CellInfoWcdma -> return CellSignal(info.cellSignalStrength.dbm, LocationData.NO_TIMING_ADVANCE)
            }
        }
        return null
    }

    private companion object {
        const val TAG = "OfflineLocationHelper"
    }
}
