package com.taksolutions.uasready.data.repository

/**
 * When the FAA ArcGIS org-wide quota is exhausted (docs/PLATFORM_REFERENCE.md "ArcGIS Online quota"),
 * every query fails for every client until usage drops. The server says "Retry after 60 sec.", and
 * saturation has lasted more than 5 minutes (2026-11-28). A refresh that hit the quota is therefore
 * retried after [delayMs], up to [maxAttempts] times in a row.
 */
class FaaQuotaRetryPolicy(
    val delayMs: Long = 60_000L,
    val maxAttempts: Int = 3
) {
    /** Delay before retry number [attempt] (1-based), or null when the retries are used up. */
    fun delayBefore(attempt: Int): Long? = if (attempt in 1..maxAttempts) delayMs else null

    companion object {
        /** True when [error] is, or was caused or accompanied by, an FAA quota rejection. */
        fun isQuotaFailure(error: Throwable?): Boolean {
            val seen = HashSet<Throwable>()
            fun visit(t: Throwable?): Boolean {
                if (t == null || !seen.add(t)) return false
                if (t is AirspaceQuotaExceededException) return true
                return visit(t.cause) || t.suppressed.any { visit(it) }
            }
            return visit(error)
        }
    }
}
