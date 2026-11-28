package com.taksolutions.uasready.ui.map

/**
 * Colours and the legibility threshold of the LAANC grid layer. Pure (ARGB ints, no Android types),
 * so the rules are unit-testable and shared by the overlay and the legend.
 */
object UasfmGridStyle {

    /**
     * The grid is drawn only when one cell is at least this wide on screen: room for a legible
     * three-digit ceiling label (owner decision 2026-11-28: on by default, drawn only when readable).
     */
    const val MIN_LEGIBLE_CELL_DP = 28f

    fun isLegible(cellWidthPx: Float, density: Float): Boolean = cellWidthPx >= MIN_LEGIBLE_CELL_DP * density

    /** One colour band of the legend. */
    data class Band(val label: String, val rgb: Int)

    private const val RED = 0xDA3633
    private const val ORANGE = 0xFF8C00
    private const val AMBER = 0xE3B341
    private const val LIME = 0xA3BE3C
    private const val GREEN = 0x3FB950
    private const val GREY = 0x8B949E

    /** Legend order, lowest ceiling first, then cells without LAANC. */
    val bands: List<Band> = listOf(
        Band("0 ft", RED),
        Band("50–100", ORANGE),
        Band("150–200", AMBER),
        Band("250–300", LIME),
        Band("350–400", GREEN),
        Band("No LAANC", GREY)
    )

    /** RGB (no alpha) for a cell. Cells where no facility offers LAANC are grey whatever their ceiling. */
    fun rgb(ceilingFt: Int, laancAvailable: Boolean): Int = when {
        !laancAvailable -> GREY
        ceilingFt <= 0 -> RED
        ceilingFt <= 100 -> ORANGE
        ceilingFt <= 200 -> AMBER
        ceilingFt <= 300 -> LIME
        else -> GREEN
    }

    fun argb(alpha: Int, rgb: Int): Int = (alpha shl 24) or (rgb and 0xFFFFFF)
}
