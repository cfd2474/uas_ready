package com.taksolutions.uasready.domain.engine.rules

import com.taksolutions.uasready.domain.model.*

/**
 * UAS Facility Map (LAANC grid) rules at the launch point. Owner decision 2026-11-28:
 * - cell with ceiling > 0 → CAUTION "get LAANC authorization up to X ft from <airport>"
 *   (LAANC not offered for the cell → same CAUTION, authorization through FAADroneZone);
 * - cell with ceiling 0 → NO-GO;
 * - grid could not be loaded → CAUTION "unverified" (only where a grid can exist);
 * - outside every grid → no rule.
 * The planned altitude does not change the status. Contract: docs/PLATFORM_REFERENCE.md
 * "FAA UAS Facility Maps".
 */
object UasFacilityMapRules {

    private val category = AssessmentCategory.AIRSPACE

    /** Grids exist only in the surface areas of controlled airspace. */
    private val GRID_CLASSES = setOf(AirspaceClass.CLASS_B, AirspaceClass.CLASS_C, AirspaceClass.CLASS_D, AirspaceClass.CLASS_E_SURFACE)

    fun evaluate(airspace: AirspaceInfo): List<RuleResult> {
        if (!airspace.uasFacilityMapSourced) {
            // Class G / Class E above the surface has no grid, so an unloaded grid changes nothing there.
            // Same class resolution as AIR-CTRL-001 in AirspaceRuleEvaluator.
            if ((airspace.controlledClass ?: airspace.primaryClass) !in GRID_CLASSES) return emptyList()
            return listOf(
                RuleResult(
                    ruleId = "AIR-UASFM-004",
                    category = category,
                    status = AssessmentStatus.CAUTION,
                    title = "LAANC Grid Unverified",
                    inputValueFormatted = "Not Checked",
                    thresholdFormatted = "Pilot Verification Required",
                    explanation = "The FAA UAS Facility Map could not be loaded, so the LAANC grid ceiling at the launch point is unverified. " +
                        "Check the grid in your LAANC app or the FAA UAS Data Delivery System before requesting authorization."
                )
            )
        }

        val cell = airspace.uasFacilityMapCell ?: return emptyList()
        val from = facilitiesText(cell)
        val effective = airspace.uasFacilityMapEffectiveDate?.let { " FAA facility map effective $it." }.orEmpty()

        if (cell.ceilingFt <= 0) {
            return listOf(
                RuleResult(
                    ruleId = "AIR-UASFM-002",
                    category = category,
                    status = AssessmentStatus.NO_GO,
                    title = "0 ft LAANC Grid",
                    inputValueFormatted = "Grid ceiling 0 ft AGL",
                    thresholdFormatted = "> 0 ft",
                    explanation = "The launch point is in a 0 ft UAS Facility Map grid cell ($from). " +
                        "LAANC cannot automatically authorize flight here.$effective"
                )
            )
        }

        val rule = if (cell.laancAvailable) {
            RuleResult(
                ruleId = "AIR-UASFM-001",
                category = category,
                status = AssessmentStatus.CAUTION,
                title = "LAANC Authorization Required",
                inputValueFormatted = "Grid ceiling ${cell.ceilingFt} ft AGL",
                thresholdFormatted = "LAANC up to ${cell.ceilingFt} ft",
                explanation = "Get LAANC authorization up to ${cell.ceilingFt} ft from $from before flight.$effective"
            )
        } else {
            RuleResult(
                ruleId = "AIR-UASFM-003",
                category = category,
                status = AssessmentStatus.CAUTION,
                title = "Airspace Authorization Required",
                inputValueFormatted = "Grid ceiling ${cell.ceilingFt} ft AGL",
                thresholdFormatted = "Authorization up to ${cell.ceilingFt} ft",
                explanation = "Authorization is required up to ${cell.ceilingFt} ft from $from. " +
                    "LAANC is not available for this grid cell; request authorization through FAADroneZone.$effective"
            )
        }
        return listOf(rule)
    }

    /** "KSAN (San Diego Intl)", or "KSAN (San Diego Intl) / KNZY (North Island NAS)" for shared cells. */
    fun facilitiesText(cell: UasfmCell): String =
        cell.facilities.joinToString(" / ") { f -> if (f.name.isBlank()) f.displayId else "${f.displayId} (${f.name})" }
            .ifEmpty { "the controlling facility" }
}
