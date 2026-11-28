package com.taksolutions.uasready.domain.model

import kotlinx.serialization.Serializable

/**
 * One airport/ATC facility that owns a UAS Facility Map cell (APT1..APT5 in the FAA layer).
 * See docs/PLATFORM_REFERENCE.md "FAA UAS Facility Maps".
 */
@Serializable
data class UasfmFacility(
    /** FAA location identifier, e.g. "SAN". */
    val faaId: String,
    /** ICAO identifier, e.g. "KSAN"; may be empty for some facilities. */
    val icao: String,
    val name: String,
    /** `APTn_LAANC` = 1: LAANC can authorize in this cell for this facility. */
    val laancAvailable: Boolean,
    /** `APTn_Enabled`, e.g. ["107-AA", "107-FC", "44809-AA"]. Empty when LAANC is not available. */
    val laancCapabilities: List<String> = emptyList()
) {
    /** The identifier pilots search for in LAANC apps: ICAO when present, else the FAA id. */
    val displayId: String get() = icao.ifBlank { faaId }
}

/**
 * One 30″ × 30″ UAS Facility Map grid cell. Cells are axis-aligned 1/120° squares, so a cell is
 * fully described by its integer grid indices (see [com.taksolutions.uasready.domain.geo.UasfmGridMath]).
 */
@Serializable
data class UasfmCell(
    val latIndex: Int,
    val lonIndex: Int,
    /** Maximum altitude (ft AGL) at which ATC has pre-approved authorization in this cell: 0–400 in 50 ft steps. */
    val ceilingFt: Int,
    val facilities: List<UasfmFacility>,
    /** FAA airspace classes for the cell (AIRSPACE_1..5), e.g. ["B"]. */
    val airspaceClasses: List<String> = emptyList()
) {
    /** LAANC is offered here by at least one facility. */
    val laancAvailable: Boolean get() = facilities.any { it.laancAvailable }
}

/** All UAS Facility Map cells around a point, as published for one FAA effective date. */
@Serializable
data class UasfmSnapshot(
    val centerLat: Double,
    val centerLon: Double,
    /** Half-height of the fetched box, degrees of latitude. */
    val radiusLatDeg: Double,
    val cells: List<UasfmCell>,
    /** FAA `MAP_EFF`, e.g. "11/26/2026"; null when the area has no cells. */
    val effectiveDate: String?,
    val fetchedEpochMs: Long,
    /** True when served from the on-device cache because the live source was unavailable or the cache is fresh. */
    val isCached: Boolean = false
)
