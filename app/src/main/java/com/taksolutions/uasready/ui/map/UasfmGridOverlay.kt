package com.taksolutions.uasready.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import com.taksolutions.uasready.domain.geo.UasfmGrid
import com.taksolutions.uasready.domain.geo.UasfmGridMath
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay

/**
 * Draws the UAS Facility Map (LAANC grid) cells straight onto the canvas: one rectangle and one
 * ceiling label per visible cell, no osmdroid Polygon per cell (outline paths dominated frame time
 * in chunk 7). Nothing is drawn unless a cell is wide enough on screen for its label to be read
 * ([UasfmGridStyle.isLegible]); [onLegibilityChanged] reports when that flips, for the zoom-in hint.
 */
class UasfmGridOverlay(
    private val density: Float,
    private val onLegibilityChanged: (Boolean) -> Unit
) : Overlay() {

    var grid: UasfmGrid? = null

    /** Last legibility reported; null until the first draw. */
    private var legible: Boolean? = null

    private val fill = Paint().apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f * density }
    private val hatch = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f * density }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        color = 0xFFFFFFFF.toInt()
        textSize = LABEL_DP * density
        setShadowLayer(2f * density, 0f, 0f, 0xFF000000.toInt())
    }
    /**
     * Ceilings take only nine values (0–400 in 50 ft steps), so each label is rendered once, with its
     * shadow, into a bitmap and stamped per cell: 0.74 vs 1.19 ms of UI-thread draw time per frame for
     * ~190 visible cells on the emulator (chunk 10, 2026-11-28).
     */
    private val labelBitmaps = HashMap<Int, Bitmap>()
    private val sw = Point()
    private val ne = Point()
    private val probe = GeoPoint(0.0, 0.0)

    override fun draw(c: Canvas, osmv: MapView, shadow: Boolean) {
        if (!shadow) drawGrid(c, osmv.projection)
    }

    override fun draw(c: Canvas, pj: Projection) = drawGrid(c, pj)

    private fun drawGrid(c: Canvas, pj: Projection) {
        val g = grid ?: return
        val box = pj.boundingBox
        val centerLat = (box.latNorth + box.latSouth) / 2
        val cellPx = cellWidthPx(pj, centerLat)
        report(UasfmGridStyle.isLegible(cellPx, density))
        if (legible != true) return

        val latFrom = UasfmGridMath.indexOf(box.latSouth)
        val latTo = UasfmGridMath.indexOf(box.latNorth)
        val lonFrom = UasfmGridMath.indexOf(box.lonWest)
        val lonTo = UasfmGridMath.indexOf(box.lonEast)
        // Guard against a pathological viewport (e.g. dateline wrap): never iterate more than the screen can show legibly.
        if (latTo < latFrom || lonTo < lonFrom || (latTo - latFrom + 1).toLong() * (lonTo - lonFrom + 1) > MAX_VISIBLE_CELLS) return

        for (i in latFrom..latTo) {
            for (j in lonFrom..lonTo) {
                val cell = g.cell(i, j) ?: continue
                pj.toPixels(probe.apply { latitude = UasfmGridMath.edgeOf(i); longitude = UasfmGridMath.edgeOf(j) }, sw)
                pj.toPixels(probe.apply { latitude = UasfmGridMath.edgeOf(i + 1); longitude = UasfmGridMath.edgeOf(j + 1) }, ne)
                val left = sw.x.toFloat(); val right = ne.x.toFloat()
                val top = ne.y.toFloat(); val bottom = sw.y.toFloat()
                val rgb = UasfmGridStyle.rgb(cell.ceilingFt, cell.laancAvailable)
                fill.color = UasfmGridStyle.argb(FILL_ALPHA, rgb)
                stroke.color = UasfmGridStyle.argb(STROKE_ALPHA, rgb)
                c.drawRect(left, top, right, bottom, fill)
                c.drawRect(left, top, right, bottom, stroke)
                if (!cell.laancAvailable) {
                    hatch.color = UasfmGridStyle.argb(STROKE_ALPHA, rgb)
                    c.drawLine(left, bottom, right, top, hatch)
                }
                val bmp = labelBitmap(cell.ceilingFt)
                c.drawBitmap(bmp, (left + right - bmp.width) / 2, (top + bottom - bmp.height) / 2, null)
            }
        }
    }

    private fun labelBitmap(ceilingFt: Int): Bitmap = labelBitmaps.getOrPut(ceilingFt) {
        val text = ceilingFt.toString()
        val pad = 3f * density // room for the shadow
        val w = (label.measureText(text) + 2 * pad).toInt().coerceAtLeast(1)
        val h = (label.descent() - label.ascent() + 2 * pad).toInt().coerceAtLeast(1)
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
            Canvas(b).drawText(text, w / 2f, pad - label.ascent(), label)
        }
    }

    /** Width on screen of one 1/120° cell at [latitude]. */
    private fun cellWidthPx(pj: Projection, latitude: Double): Float {
        val lon0 = UasfmGridMath.edgeOf(UasfmGridMath.indexOf(pj.boundingBox.lonWest))
        pj.toPixels(probe.apply { this.latitude = latitude; longitude = lon0 }, sw)
        pj.toPixels(probe.apply { this.latitude = latitude; longitude = lon0 + UasfmGridMath.CELL_DEG }, ne)
        return kotlin.math.abs(ne.x - sw.x).toFloat()
    }

    private fun report(now: Boolean) {
        if (legible != now) {
            legible = now
            onLegibilityChanged(now)
        }
    }

    private companion object {
        const val FILL_ALPHA = 70
        const val STROKE_ALPHA = 190
        const val MAX_VISIBLE_CELLS = 5_000L
        /** Fits a three-digit label inside the smallest legible cell (UasfmGridStyle.MIN_LEGIBLE_CELL_DP). */
        const val LABEL_DP = 11f
    }
}
