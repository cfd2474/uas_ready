package com.taksolutions.uasready.data.repository

import com.taksolutions.uasready.domain.geo.UasfmGrid
import com.taksolutions.uasready.domain.geo.UasfmGridMath
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * Live FAA UAS Facility Map checks (opt-in: `./gradlew testDebugUnitTest -PliveTests`).
 * Facts: docs/PLATFORM_REFERENCE.md "FAA UAS Facility Maps".
 */
class LiveUasFacilityMapIntegrationTest {

    @Before
    fun requireLiveTestsFlag() {
        assumeTrue("Live tests skipped (enable with -PliveTests)", System.getProperty("uasready.liveTests") == "true")
    }

    // The FAA ArcGIS quota is org-wide; wait out a throttle instead of failing the run.
    private val repo = LiveUasFacilityMapRepository(client = ArcGisQueryClient(quotaRetryDelayMs = 65_000L))

    @Test
    fun sanDiegoGridMatchesThePlatformReference() = runBlocking {
        val start = System.currentTimeMillis()
        val s = repo.getFacilityMap(32.73, -117.19).getOrThrow()
        println("KSAN area: ${s.cells.size} cells, effective ${s.effectiveDate}, ${System.currentTimeMillis() - start} ms")
        assertNotNull(s.effectiveDate)
        assertTrue("cell count ${s.cells.size}", s.cells.size in 1_000..6_000)
        assertEquals("one cell per grid index", s.cells.size, s.cells.map { UasfmGridMath.key(it.latIndex, it.lonIndex) }.toSet().size)
        assertTrue(s.cells.all { it.ceilingFt in 0..400 && it.ceilingFt % 50 == 0 })

        // 32.73, −117.17: the KSAN Class B cell, 0 ft, no LAANC (verified 2026-11-28).
        val ksan = UasfmGrid(s).cellAt(32.73, -117.17)!!
        println("KSAN cell: $ksan")
        assertEquals(0, ksan.ceilingFt)
        assertEquals("KSAN", ksan.facilities.first().displayId)
        assertFalse(ksan.laancAvailable)
        assertEquals(listOf("B"), ksan.airspaceClasses)

        assertTrue("some LAANC 400 ft cells", s.cells.any { it.ceilingFt == 400 && it.laancAvailable })
        assertTrue("LAANC cells list their options", s.cells.filter { it.laancAvailable }.all { c ->
            c.facilities.filter { it.laancAvailable }.all { it.laancCapabilities.isNotEmpty() }
        })
    }
}
