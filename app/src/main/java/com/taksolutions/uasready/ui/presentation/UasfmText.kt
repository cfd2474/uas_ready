package com.taksolutions.uasready.ui.presentation

import com.taksolutions.uasready.domain.model.UasfmCell

/** Pilot-facing wording for a UAS Facility Map cell (map inspection card). Pure, so it is unit-testable. */
object UasfmText {

    /**
     * LAANC options offered in the cell, from `APTn_Enabled`. Code meanings are inferred from the data
     * (docs/PLATFORM_REFERENCE.md "FAA UAS Facility Maps"); unknown codes are shown as-is.
     */
    fun laancOptions(cell: UasfmCell): String {
        if (!cell.laancAvailable) return "LAANC not available here: request authorization through FAADroneZone"
        val codes = cell.facilities.filter { it.laancAvailable }.flatMap { it.laancCapabilities }.distinct()
        // Automatic approval is up to the grid ceiling, so at 0 ft it authorizes nothing.
        val zero = cell.ceilingFt <= 0
        val known = listOfNotNull(
            "no automatic approval at 0 ft".takeIf { zero },
            "Part 107 automatic approval".takeIf { !zero && "107-AA" in codes },
            "recreational automatic approval".takeIf { !zero && "44809-AA" in codes },
            (if (zero) "Part 107 further coordination" else "Part 107 further coordination above ${cell.ceilingFt} ft").takeIf { "107-FC" in codes }
        )
        val unknown = codes.filter { it !in setOf("107-AA", "107-FC", "44809-AA") }
        val all = known + unknown
        return if (all.isEmpty()) "LAANC available" else "LAANC: " + all.joinToString(", ")
    }

    fun ceilingText(cell: UasfmCell): String = "${cell.ceilingFt} ft AGL"

    fun facilitiesText(cell: UasfmCell): String =
        cell.facilities.joinToString(" / ") { f -> if (f.name.isBlank()) f.displayId else "${f.displayId} ${f.name}" }
            .ifEmpty { "Controlling facility not listed" }
}
