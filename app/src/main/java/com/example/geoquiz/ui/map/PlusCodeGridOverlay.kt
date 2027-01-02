package com.example.geoquiz.ui.map

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Typeface
import com.example.geoquiz.util.PlusCode
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import kotlin.math.floor

/**
 * Draws the Plus Code grid over the map: every cell is one code, so the streets and estates
 * become a grid of short, stable addresses. The cell size follows the zoom, from 1° squares
 * (4-digit codes) down to 14 m squares (10-digit codes), and each cell shows its code digits
 * when there is room.
 */
class PlusCodeGridOverlay(density: Float, color: Int) : Overlay() {

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        alpha = 110
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        alpha = 200
        textSize = 11 * density
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
    }
    private val from = Point()
    private val to = Point()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val zoom = mapView.zoomLevelDouble
        val (step, length) = when {
            zoom >= 18.5 -> 0.000125 to 10
            zoom >= 14.5 -> 0.0025 to 8
            zoom >= 10.5 -> 0.05 to 6
            zoom >= 6.0 -> 1.0 to 4
            else -> return
        }
        val box = mapView.boundingBox
        val south = floor((box.latSouth + 90) / step) * step - 90
        val west = floor((box.lonWest + 180) / step) * step - 180
        val rows = ((box.latNorth - south) / step).toInt() + 1
        val cols = ((box.lonEast - west) / step).toInt() + 1
        if (rows > MAX_LINES || cols > MAX_LINES) return

        val projection = mapView.projection
        for (i in 0..cols) {
            val lon = west + i * step
            projection.toPixels(GeoPoint(box.latNorth, lon), from)
            projection.toPixels(GeoPoint(box.latSouth, lon), to)
            canvas.drawLine(from.x.toFloat(), from.y.toFloat(), to.x.toFloat(), to.y.toFloat(), linePaint)
        }
        for (j in 0..rows) {
            val lat = south + j * step
            projection.toPixels(GeoPoint(lat, box.lonWest), from)
            projection.toPixels(GeoPoint(lat, box.lonEast), to)
            canvas.drawLine(from.x.toFloat(), from.y.toFloat(), to.x.toFloat(), to.y.toFloat(), linePaint)
        }

        // Labels, only when each cell is wide enough for its text.
        projection.toPixels(GeoPoint(south, west), from)
        projection.toPixels(GeoPoint(south, west + step), to)
        val cellWidth = (to.x - from.x).toFloat()
        if (rows * cols > MAX_LABELS || cellWidth < textPaint.measureText("XXXX") + 8) return
        for (j in 0 until rows) {
            for (i in 0 until cols) {
                val lat = south + (j + 0.5) * step
                val lon = west + (i + 0.5) * step
                projection.toPixels(GeoPoint(lat, lon), from)
                canvas.drawText(label(PlusCode.encode(lat, lon, length), length), from.x.toFloat(), from.y + textPaint.textSize / 3, textPaint)
            }
        }
    }

    /** The digits that tell neighbouring cells apart, e.g. "P448" or "+98". */
    private fun label(code: String, length: Int): String = when (length) {
        10 -> "+" + code.substringAfter('+')
        8 -> code.substring(4, 8)
        6 -> code.substring(2, 6)
        else -> code.substring(0, 4)
    }

    private companion object {
        const val MAX_LINES = 60
        const val MAX_LABELS = 400
    }
}
