package com.example.geoquiz.data.routing

import android.util.Log
import com.example.geoquiz.BuildConfig
import com.example.geoquiz.di.IoDispatcher
import com.example.geoquiz.domain.model.GeoMath
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.util.Polyline
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/** A way from one point to another. */
data class Route(
    val points: List<LatLng>,
    val distanceMeters: Double,
    val durationSeconds: Double,
    /** True when this is only a straight line (no data connection or no road found). */
    val isStraightLine: Boolean,
)

/**
 * Finds road routes with the public OSRM server (OpenStreetMap data). It needs a data
 * connection; without one it falls back to a straight line with an estimated time.
 *
 * The public server is free but best-effort: keep requests occasional, identify the app in
 * the User-Agent, and credit OSRM and OpenStreetMap on screen.
 */
@Singleton
class RouteService @Inject constructor(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    suspend fun route(from: LatLng, to: LatLng): Route = withContext(ioDispatcher) {
        try {
            fetchRoadRoute(from, to)
        } catch (e: IOException) {
            Log.i(TAG, "No road route (offline?): ${e.message}")
            straightLine(from, to)
        } catch (e: Exception) {
            Log.w(TAG, "Routing failed", e)
            straightLine(from, to)
        }
    }

    private fun fetchRoadRoute(from: LatLng, to: LatLng): Route {
        val url = URL(
            "$BASE_URL/route/v1/driving/" +
                "${from.longitude},${from.latitude};${to.longitude},${to.latitude}" +
                "?overview=full&geometries=polyline"
        )
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("HTTP ${connection.responseCode}")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            if (json.optString("code") != "Ok") throw IOException("OSRM: ${json.optString("code")}")
            val route = json.getJSONArray("routes").getJSONObject(0)
            val points = Polyline.decode(route.getString("geometry"))
            if (points.size < 2) throw IOException("Empty route")
            return Route(
                points = points,
                distanceMeters = route.getDouble("distance"),
                durationSeconds = route.getDouble("duration"),
                isStraightLine = false,
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun straightLine(from: LatLng, to: LatLng): Route {
        val meters = GeoMath.distanceMeters(from, to)
        return Route(
            points = listOf(from, to),
            distanceMeters = meters,
            durationSeconds = GeoMath.estimateSeconds(meters),
            isStraightLine = true,
        )
    }

    companion object {
        private const val TAG = "RouteService"
        private const val BASE_URL = "https://router.project-osrm.org"
        private const val TIMEOUT_MS = 8_000

        /** Identifies the app to OSRM and the OpenStreetMap tile servers, as their policies ask. */
        val USER_AGENT = "GeoQuizBoda/${BuildConfig.VERSION_NAME} (Android; ${BuildConfig.APPLICATION_ID})"
    }
}
