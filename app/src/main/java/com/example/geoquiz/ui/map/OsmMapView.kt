package com.example.geoquiz.ui.map

import android.content.Context
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.geoquiz.R
import com.example.geoquiz.data.routing.Route
import com.example.geoquiz.data.routing.RouteService
import com.example.geoquiz.domain.model.LatLng
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polyline
import java.io.File

/** Nairobi CBD: where the map opens before any location is known. */
val DEFAULT_MAP_CENTER = LatLng(-1.286389, 36.817223)

/** What a marker on the map stands for; decides its icon. */
enum class PinKind(@DrawableRes val icon: Int, val anchoredAtBottom: Boolean) {
    ME(R.drawable.ic_marker_me, anchoredAtBottom = false),
    PICKUP(R.drawable.ic_marker_pickup, anchoredAtBottom = true),
    DROPOFF(R.drawable.ic_marker_dropoff, anchoredAtBottom = true),
    MY_LATEST(R.drawable.ic_marker_pickup, anchoredAtBottom = true),
    MY_HISTORY(R.drawable.ic_marker_history, anchoredAtBottom = true),
    RECEIVED(R.drawable.ic_marker_received, anchoredAtBottom = true),
    PLACE(R.drawable.ic_marker_place, anchoredAtBottom = true),
    ESTIMATE(R.drawable.ic_marker_estimate, anchoredAtBottom = false),
}

data class MapPin(val point: LatLng, val kind: PinKind, val title: String? = null)

/**
 * OpenStreetMap map (osmdroid) for Compose. Tiles download while online and are cached on the
 * phone, so places already viewed still show without data. Attribution stays visible, as the
 * OpenStreetMap tile policy requires.
 *
 * @param fitKey when this value changes, the map zooms to show all of [fitPoints].
 * @param centerOn when [centerKey] changes, the map pans here.
 * @param onCenterChanged called as the person pans or zooms (used by the point picker).
 * @param showCodeGrid draws the Plus Code grid (see [PlusCodeGridOverlay]).
 */
@Composable
fun OsmMapView(
    pins: List<MapPin>,
    modifier: Modifier = Modifier,
    route: Route? = null,
    fitKey: Any? = null,
    fitPoints: List<LatLng> = pins.map { it.point } + route?.points.orEmpty(),
    centerOn: LatLng? = null,
    centerKey: Any? = centerOn,
    initialCenter: LatLng = DEFAULT_MAP_CENTER,
    initialZoom: Double = 15.0,
    onCenterChanged: ((LatLng) -> Unit)? = null,
    showCodeGrid: Boolean = false,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val routeColor = MaterialTheme.colorScheme.primary.toArgb()
    val latestOnCenterChanged by rememberUpdatedState(onCenterChanged)

    val mapView = remember {
        configureOsmdroid(context)
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            isTilesScaledToDpi = true
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 4.0
            controller.setZoom(initialZoom)
            controller.setCenter(GeoPoint(initialCenter.latitude, initialCenter.longitude))
            overlays.add(CopyrightOverlay(context).apply { setAlignRight(true) })
            addMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    notifyCenter()
                    return false
                }

                override fun onZoom(event: ZoomEvent?): Boolean {
                    notifyCenter()
                    return false
                }

                private fun notifyCenter() {
                    val center = mapCenter
                    latestOnCenterChanged?.invoke(LatLng(center.latitude, center.longitude))
                }
            })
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

    // Plus Code grid, under everything else.
    val gridColor = MaterialTheme.colorScheme.primary.toArgb()
    val grid = remember(gridColor) { PlusCodeGridOverlay(density, gridColor) }
    LaunchedEffect(showCodeGrid, grid) {
        mapView.overlays.removeAll { it is PlusCodeGridOverlay }
        if (showCodeGrid) mapView.overlays.add(0, grid)
        mapView.invalidate()
    }

    // Markers and route line.
    val ownOverlays = remember { mutableListOf<Overlay>() }
    LaunchedEffect(pins, route) {
        mapView.overlays.removeAll(ownOverlays)
        ownOverlays.clear()

        route?.let { r ->
            ownOverlays += Polyline(mapView).apply {
                setPoints(r.points.map { GeoPoint(it.latitude, it.longitude) })
                outlinePaint.color = routeColor
                outlinePaint.strokeWidth = 6f * density
                outlinePaint.strokeCap = Paint.Cap.ROUND
                outlinePaint.strokeJoin = Paint.Join.ROUND
                if (r.isStraightLine) {
                    outlinePaint.pathEffect = DashPathEffect(floatArrayOf(10f * density, 8f * density), 0f)
                }
            }
        }
        pins.forEach { pin ->
            val marker = Marker(mapView)
            marker.setPosition(GeoPoint(pin.point.latitude, pin.point.longitude))
            marker.setAnchor(Marker.ANCHOR_CENTER, if (pin.kind.anchoredAtBottom) Marker.ANCHOR_BOTTOM else Marker.ANCHOR_CENTER)
            marker.setIcon(ContextCompat.getDrawable(context, pin.kind.icon))
            if (pin.title != null) marker.setTitle(pin.title) else marker.setInfoWindow(null)
            ownOverlays += marker
        }
        // Above the grid, under the attribution, which stays on top.
        val firstAboveGrid = mapView.overlays.count { it is PlusCodeGridOverlay }
        mapView.overlays.addAll(firstAboveGrid, ownOverlays)
        mapView.invalidate()
    }

    // Zoom to fit.
    LaunchedEffect(fitKey) {
        if (fitKey == null) return@LaunchedEffect
        val points = fitPoints.filter { it.isValid }.map { GeoPoint(it.latitude, it.longitude) }
        when {
            points.isEmpty() -> Unit
            points.size == 1 -> mapView.controller.animateTo(points.first())
            else -> {
                val fit = {
                    val box = BoundingBox.fromGeoPointsSafe(points)
                    mapView.zoomToBoundingBox(box, true, (64 * density).toInt())
                }
                if (mapView.width > 0) fit() else mapView.addOnFirstLayoutListener { _, _, _, _, _ -> fit() }
            }
        }
    }

    // Pan to a point.
    LaunchedEffect(centerKey) {
        centerOn?.takeIf { it.isValid }?.let { mapView.controller.animateTo(GeoPoint(it.latitude, it.longitude)) }
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}

/** osmdroid setup: identify the app (tile policy) and cache tiles in app storage (no permission needed). */
fun configureOsmdroid(context: Context) {
    val config = Configuration.getInstance()
    val basePath = File(context.getExternalFilesDir(null) ?: context.filesDir, "osmdroid")
    val tileCache = File(basePath, "tiles")
    if (!tileCache.exists() && !tileCache.mkdirs()) {
        Log.e("OsmMapView", "Could not create tile cache: ${tileCache.absolutePath}")
    }
    config.setOsmdroidBasePath(basePath)
    config.setOsmdroidTileCache(tileCache)
    config.setUserAgentValue(RouteService.USER_AGENT)
}
