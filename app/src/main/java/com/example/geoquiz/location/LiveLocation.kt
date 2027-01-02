package com.example.geoquiz.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.util.Log
import androidx.core.content.getSystemService
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.util.hasLocationPermission
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Live position updates from GPS and the network provider (cell towers / Wi-Fi), for the ride
 * session. Works offline. Emits the freshest last-known position first so the map isn't empty.
 */
@Singleton
class LiveLocation @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /** Positions while collected; empty if location permission isn't granted. */
    fun updates(): Flow<LatLng> = fixes().map { LatLng(it.latitude, it.longitude) }

    /** Full fixes (with accuracy and provider) while collected; empty without permission. */
    @SuppressLint("MissingPermission") // Checked first.
    fun fixes(): Flow<Location> {
        if (!context.hasLocationPermission()) return emptyFlow()
        val locationManager = context.getSystemService<LocationManager>() ?: return emptyFlow()

        return callbackFlow {
            var best: Location? = null
            fun offer(location: Location) {
                // Ignore a coarse network fix that arrives right after a better GPS one.
                val current = best
                val muchWorse = current != null &&
                    location.time - current.time < 20_000 &&
                    location.accuracy > current.accuracy * 2
                if (muchWorse) return
                best = location
                trySend(location)
            }

            PROVIDERS
                .mapNotNull { provider -> runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull() }
                .maxByOrNull { it.time }
                ?.let(::offer)

            val listener = LocationListenerCompat { location -> offer(location) }
            val request = LocationRequestCompat.Builder(INTERVAL_MS)
                .setMinUpdateDistanceMeters(MIN_DISTANCE_M)
                .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
                .build()
            PROVIDERS.forEach { provider ->
                try {
                    if (locationManager.allProviders.contains(provider)) {
                        LocationManagerCompat.requestLocationUpdates(
                            locationManager, provider, request, listener, Looper.getMainLooper(),
                        )
                    }
                } catch (e: SecurityException) {
                    Log.w(TAG, "No permission for $provider", e)
                } catch (e: IllegalArgumentException) {
                    Log.w(TAG, "Provider $provider unavailable", e)
                }
            }

            awaitClose { LocationManagerCompat.removeUpdates(locationManager, listener) }
        }
    }

    private companion object {
        const val TAG = "LiveLocation"
        const val INTERVAL_MS = 3_000L
        const val MIN_DISTANCE_M = 5f
        val PROVIDERS = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    }
}
