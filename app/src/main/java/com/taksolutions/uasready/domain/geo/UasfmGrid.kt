package com.taksolutions.uasready.domain.geo

import com.taksolutions.uasready.domain.model.UasfmCell
import com.taksolutions.uasready.domain.model.UasfmSnapshot
import kotlin.math.floor

/**
 * Index maths for the FAA UAS Facility Map grid: every cell is an axis-aligned 1/120° square
 * (30 arc-seconds), verified on the live layer (docs/PLATFORM_REFERENCE.md "FAA UAS Facility Maps").
 * Index i covers [i / 120, (i + 1) / 120) degrees.
 */
object UasfmGridMath {
    const val CELLS_PER_DEGREE = 120
    const val CELL_DEG = 1.0 / CELLS_PER_DEGREE

    /** Grid index of the cell containing [degrees] (latitude or longitude). */
    fun indexOf(degrees: Double): Int = floor(degrees * CELLS_PER_DEGREE).toInt()

    /** South or west edge of cell [index], degrees. */
    fun edgeOf(index: Int): Double = index.toDouble() / CELLS_PER_DEGREE

    fun key(latIndex: Int, lonIndex: Int): Long = (latIndex.toLong() shl 32) or (lonIndex.toLong() and 0xFFFFFFFFL)
}

/** O(1) lookup of the UAS Facility Map cell at a point. Immutable; build once per snapshot. */
class UasfmGrid(val snapshot: UasfmSnapshot) {

    private val byKey: Map<Long, UasfmCell> =
        snapshot.cells.associateBy { UasfmGridMath.key(it.latIndex, it.lonIndex) }

    val cellCount: Int get() = byKey.size

    fun cellAt(latitude: Double, longitude: Double): UasfmCell? =
        cell(UasfmGridMath.indexOf(latitude), UasfmGridMath.indexOf(longitude))

    fun cell(latIndex: Int, lonIndex: Int): UasfmCell? = byKey[UasfmGridMath.key(latIndex, lonIndex)]

    /**
     * True when [latitude]/[longitude] lies inside the fetched box, i.e. "no cell here" means
     * "outside every grid" rather than "not fetched".
     */
    fun covers(latitude: Double, longitude: Double): Boolean {
        val lonHalf = GeoMath.longitudeHalfWidthDeg(snapshot.radiusLatDeg, snapshot.centerLat)
        return kotlin.math.abs(latitude - snapshot.centerLat) <= snapshot.radiusLatDeg &&
            kotlin.math.abs(longitude - snapshot.centerLon) <= lonHalf
    }
}
