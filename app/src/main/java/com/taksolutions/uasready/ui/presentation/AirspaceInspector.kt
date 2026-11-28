package com.taksolutions.uasready.ui.presentation

import com.taksolutions.uasready.domain.geo.GeoMath
import com.taksolutions.uasready.domain.geo.UasfmGrid
import com.taksolutions.uasready.domain.model.AirportWarningZone
import com.taksolutions.uasready.domain.model.AirspaceZone
import com.taksolutions.uasready.domain.model.AirspaceZoneType
import com.taksolutions.uasready.domain.model.UasfmCell

/** What a tapped map point lies inside, among the layers currently shown. */
data class InspectionHits(
    val zones: List<AirspaceZone>,
    val warningZones: List<AirportWarningZone>,
    /** LAANC grid cell at the point; only reported while the grid layer is shown. */
    val uasfmCell: UasfmCell? = null
)

/** Pure: the map's tap inspection, independent of the map library. */
object AirspaceInspector {

    fun inspect(
        latitude: Double,
        longitude: Double,
        zones: List<AirspaceZone>,
        enabledTypes: Set<AirspaceZoneType>,
        warningZones: List<AirportWarningZone>,
        showWarningZones: Boolean,
        uasfmGrid: UasfmGrid? = null,
        showUasfmGrid: Boolean = false
    ): InspectionHits = InspectionHits(
        zones = zones.filter { it.type in enabledTypes && contains(it, latitude, longitude) },
        warningZones = if (showWarningZones) {
            warningZones.filter { GeoMath.isPointInPolygon(latitude, longitude, it.polygonCoordinates) }
        } else emptyList(),
        uasfmCell = if (showUasfmGrid) uasfmGrid?.cellAt(latitude, longitude) else null
    )

    /** Polygon zones by ring; zones without a ring are circles of [AirspaceZone.radiusMeters]. */
    fun contains(zone: AirspaceZone, latitude: Double, longitude: Double): Boolean =
        if (zone.polygonCoordinates.size >= 3) GeoMath.isPointInPolygon(latitude, longitude, zone.polygonCoordinates)
        else GeoMath.distanceMeters(latitude, longitude, zone.centerLat, zone.centerLon) <= zone.radiusMeters
}
