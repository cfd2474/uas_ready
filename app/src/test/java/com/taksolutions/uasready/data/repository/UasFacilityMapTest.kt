package com.taksolutions.uasready.data.repository

import com.taksolutions.uasready.domain.engine.AssessmentContext
import com.taksolutions.uasready.domain.engine.rules.AirspaceRuleEvaluator
import com.taksolutions.uasready.domain.engine.rules.UasFacilityMapRules
import com.taksolutions.uasready.domain.geo.UasfmGrid
import com.taksolutions.uasready.domain.geo.UasfmGridMath
import com.taksolutions.uasready.domain.model.*
import com.taksolutions.uasready.ui.map.UasfmGridStyle
import com.taksolutions.uasready.ui.presentation.AirspaceCardText
import com.taksolutions.uasready.ui.presentation.UasfmText
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Chunk 10: FAA UAS Facility Map (LAANC grid). Facts: docs/PLATFORM_REFERENCE.md "FAA UAS Facility Maps". */
class UasFacilityMapTest {

    // ---------- Grid maths ----------

    // The real KSAN cell (OBJECTID 77669, 2026-11-28): ring lon −117.175015…−117.166681, lat 32.725005…32.733339,
    // centre −117.17084791 / 32.72917186.
    @Test
    fun centreOfTheRealKsanCellMapsToItsIndices() {
        assertEquals(3927, UasfmGridMath.indexOf(32.72917186))
        assertEquals(-14061, UasfmGridMath.indexOf(-117.17084791))
        assertEquals(32.725, UasfmGridMath.edgeOf(3927), 1e-9)
        assertEquals(-117.175, UasfmGridMath.edgeOf(-14061), 1e-9)
        assertEquals(-117.1666667, UasfmGridMath.edgeOf(-14060), 1e-6)
    }

    @Test
    fun keysAreUniqueForNegativeIndices() {
        val keys = (-2..2).flatMap { i -> (-2..2).map { j -> UasfmGridMath.key(i, j) } }
        assertEquals(25, keys.toSet().size)
    }

    private fun facility(id: String = "SAN", laanc: Boolean = true, caps: List<String> = listOf("107-AA", "107-FC", "44809-AA")) =
        UasfmFacility(id, "K$id", if (id == "SAN") "San Diego Intl" else "$id Field", laanc, if (laanc) caps else emptyList())

    private fun cell(lat: Double, lon: Double, ceiling: Int, vararg f: UasfmFacility = arrayOf(facility())) =
        UasfmCell(UasfmGridMath.indexOf(lat), UasfmGridMath.indexOf(lon), ceiling, f.toList(), listOf("B"))

    private fun snapshot(cells: List<UasfmCell>, lat: Double = 32.73, lon: Double = -117.19, fetched: Long = 1_000L) =
        UasfmSnapshot(lat, lon, 0.55, cells, "11/26/2026", fetched)

    @Test
    fun gridFindsTheCellAtAPointAndNothingNextToIt() {
        val grid = UasfmGrid(snapshot(listOf(cell(32.72917, -117.17085, 0))))
        assertEquals(0, grid.cellAt(32.7260, -117.1740)!!.ceilingFt) // SW corner region
        assertEquals(0, grid.cellAt(32.7330, -117.1670)!!.ceilingFt) // NE corner region
        assertNull(grid.cellAt(32.7340, -117.1700))                    // one cell north
        assertNull(grid.cellAt(32.7300, -117.1760))                    // one cell west
        assertTrue(grid.covers(32.73, -117.17))
        assertFalse(grid.covers(33.40, -117.17))
    }

    // ---------- Repository (MockWebServer) ----------

    private lateinit var server: MockWebServer
    private val requests = mutableListOf<String>()
    private var pages: (Int) -> MockResponse = { MockResponse().setBody("""{"features":[]}""") }

    private val noApt2 = """"APT2_FAAID":null,"APT2_ICAO":null,"APT2_NAME":null,"APT2_LAANC":null,"APT2_Enabled":null"""
    private val nzyApt2 = """"APT2_FAAID":"NZY","APT2_ICAO":"KNZY","APT2_NAME":"North Island NAS","APT2_LAANC":0,"APT2_Enabled":"" """

    private fun feature(lat: Double, lon: Double, ceiling: Any?, apt2: String = noApt2) =
        """{"attributes":{"CEILING":$ceiling,"LATITUDE":$lat,"LONGITUDE":$lon,"MAP_EFF":"11/26/2026","ARPT_COUNT":1,
           "APT1_FAAID":"SAN","APT1_ICAO":"KSAN","APT1_NAME":"San Diego Intl","APT1_LAANC":1,"APT1_Enabled":"107-AA,107-FC,44809-AA",
           $apt2,"AIRSPACE_1":"B"}}"""

    @Before
    fun start() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path ?: ""
                requests += path
                val offset = Regex("resultOffset=(\\d+)").find(path)?.groupValues?.get(1)?.toInt() ?: -1
                return pages(offset)
            }
        }
        server.start()
    }

    @After
    fun stop() = server.shutdown()

    private fun repo(pageSize: Int = 2) = LiveUasFacilityMapRepository(
        queryUrl = server.url("/uasfm/query").toString(),
        client = ArcGisQueryClient(quotaRetryDelayMs = 1L),
        pageSize = pageSize,
        clock = { 42L }
    )

    @Test
    fun repositoryPagesThroughAllCellsWithoutGeometry() = runBlocking {
        pages = { offset ->
            when (offset) {
                0 -> MockResponse().setBody("""{"exceededTransferLimit":true,"features":[${feature(32.72917186, -117.17084791, 0)},${feature(32.72917186, -117.16251458, 200)}]}""")
                2 -> MockResponse().setBody("""{"features":[${feature(32.73750519, -117.17084791, 400, nzyApt2)}]}""")
                else -> MockResponse().setResponseCode(500)
            }
        }
        val s = repo().getFacilityMap(32.73, -117.19).getOrThrow()
        assertEquals(3, s.cells.size)
        assertEquals("11/26/2026", s.effectiveDate)
        assertEquals(42L, s.fetchedEpochMs)
        val grid = UasfmGrid(s)
        assertEquals(0, grid.cellAt(32.729, -117.171)!!.ceilingFt)
        assertEquals(200, grid.cellAt(32.729, -117.163)!!.ceilingFt)
        val shared = grid.cellAt(32.7375, -117.1708)!!
        assertEquals(listOf("KSAN", "KNZY"), shared.facilities.map { it.displayId })
        assertEquals(listOf("107-AA", "107-FC", "44809-AA"), shared.facilities[0].laancCapabilities)
        assertFalse(shared.facilities[1].laancAvailable)
        assertTrue(shared.facilities[1].laancCapabilities.isEmpty())
        assertTrue(shared.laancAvailable)
        assertEquals(2, requests.size)
        assertTrue(requests.all { "returnGeometry=false" in it && "orderByFields=OBJECTID" in it && "resultRecordCount=2" in it })
    }

    @Test
    fun cellsWithoutACeilingOrCentreAreSkipped() = runBlocking {
        pages = { MockResponse().setBody("""{"features":[${feature(32.73, -117.17, null)},${feature(32.73, -117.16, 100)}]}""") }
        assertEquals(listOf(100), repo().getFacilityMap(32.73, -117.19).getOrThrow().cells.map { it.ceilingFt })
    }

    @Test
    fun quotaErrorOnALaterPageFailsTheWholeLookup() = runBlocking {
        pages = { offset ->
            if (offset == 0) MockResponse().setBody("""{"exceededTransferLimit":true,"features":[${feature(32.73, -117.17, 100)}]}""")
            else MockResponse().setBody("""{"error":{"code":429,"message":"Too many requests."}}""")
        }
        assertTrue(repo().getFacilityMap(32.73, -117.19).isFailure)
        assertEquals(3, requests.size) // page 1, page 2, one quota retry of page 2
    }

    @Test
    fun endlessPagingIsAFailureNotAPartialGrid() = runBlocking {
        pages = { MockResponse().setBody("""{"exceededTransferLimit":true,"features":[${feature(32.73, -117.17, 100)}]}""") }
        assertTrue(repo(pageSize = 1).getFacilityMap(32.73, -117.19).isFailure)
        assertEquals(10, requests.size)
    }

    // ---------- Cache ----------

    private class MemoryStore : UasfmSnapshotStore {
        var saved = listOf<UasfmSnapshot>()
        override fun load() = saved
        override fun save(snapshots: List<UasfmSnapshot>) { saved = snapshots }
    }

    private class FakeLive(var result: Result<UasfmSnapshot>) : UasFacilityMapRepository {
        var calls = 0
        override suspend fun getFacilityMap(latitude: Double, longitude: Double): Result<UasfmSnapshot> { calls++; return result }
    }

    private val day = 24L * 60 * 60 * 1000

    @Test
    fun freshCacheIsServedWithoutANetworkCall() = runBlocking {
        val store = MemoryStore().apply { saved = listOf(snapshot(listOf(cell(32.73, -117.17, 200)), fetched = 0L)) }
        val live = FakeLive(Result.failure(RuntimeException("offline")))
        val repo = CachingUasFacilityMapRepository(live, store, clock = { 2 * 60 * 60 * 1000L })
        val s = repo.getFacilityMap(32.75, -117.15).getOrThrow()
        assertTrue(s.isCached)
        assertEquals(0, live.calls)
    }

    @Test
    fun olderCacheIsUsedOnlyWhenLiveFails() = runBlocking {
        val old = snapshot(listOf(cell(32.73, -117.17, 200)), fetched = 0L)
        val store = MemoryStore().apply { saved = listOf(old) }
        val fresh = snapshot(listOf(cell(32.73, -117.17, 300)), fetched = 3 * day)
        val live = FakeLive(Result.success(fresh))
        val repo = CachingUasFacilityMapRepository(live, store, clock = { 3 * day })
        assertEquals(300, repo.getFacilityMap(32.73, -117.19).getOrThrow().cells.single().ceilingFt)
        assertEquals(1, live.calls)
        assertEquals(listOf(3 * day), store.saved.map { it.fetchedEpochMs }) // same area replaced, not duplicated

        live.result = Result.failure(RuntimeException("offline"))
        val repo2 = CachingUasFacilityMapRepository(live, store, clock = { 5 * day })
        val fallback = repo2.getFacilityMap(32.73, -117.19).getOrThrow()
        assertTrue(fallback.isCached)
        assertEquals(300, fallback.cells.single().ceilingFt)
    }

    @Test
    fun cacheFarFromThePointOrPastTheCycleIsNotUsed() = runBlocking {
        val store = MemoryStore().apply { saved = listOf(snapshot(listOf(cell(32.73, -117.17, 200)), fetched = 0L)) }
        val live = FakeLive(Result.failure(RuntimeException("offline")))
        // 0.2° away: outside the inner coverage box, so the cached map would not surround the pilot.
        assertTrue(CachingUasFacilityMapRepository(live, store, clock = { day }).getFacilityMap(32.93, -117.19).isFailure)
        // 57 days old: past the FAA 56-day cycle.
        assertTrue(CachingUasFacilityMapRepository(live, store, clock = { 57 * day }).getFacilityMap(32.73, -117.19).isFailure)
    }

    // ---------- Rules (owner decision 2026-11-28) ----------

    private val base = AirspaceInfo(
        primaryClass = AirspaceClass.CLASS_B, controlledClass = AirspaceClass.CLASS_B,
        controlledAirspaceAuthorizationRequired = true, tfrDataSourced = true, securityAirspaceSourced = true,
        uasFacilityMapSourced = true, uasFacilityMapEffectiveDate = "11/26/2026"
    )

    private fun uasfm(info: AirspaceInfo) = UasFacilityMapRules.evaluate(info)

    @Test
    fun gridAboveZeroIsLaancCautionNamingCeilingAndAirport() {
        val r = uasfm(base.copy(uasFacilityMapCell = cell(32.73, -117.17, 200))).single()
        assertEquals("AIR-UASFM-001" to AssessmentStatus.CAUTION, r.ruleId to r.status)
        assertTrue(r.explanation, r.explanation.startsWith("Get LAANC authorization up to 200 ft from KSAN (San Diego Intl)"))
        assertTrue(r.explanation.contains("11/26/2026"))
    }

    @Test
    fun zeroGridIsNoGo() {
        val r = uasfm(base.copy(uasFacilityMapCell = cell(32.73, -117.17, 0))).single()
        assertEquals("AIR-UASFM-002" to AssessmentStatus.NO_GO, r.ruleId to r.status)
    }

    @Test
    fun gridWithoutLaancIsCautionThroughDroneZone() {
        val r = uasfm(base.copy(uasFacilityMapCell = cell(32.73, -117.17, 100, facility(laanc = false)))).single()
        assertEquals("AIR-UASFM-003" to AssessmentStatus.CAUTION, r.ruleId to r.status)
        assertTrue(r.explanation.contains("up to 100 ft from KSAN"))
        assertTrue(r.explanation.contains("FAADroneZone"))
    }

    @Test
    fun unloadedGridIsUnverifiedOnlyWhereAGridCanExist() {
        val unverified = uasfm(base.copy(uasFacilityMapSourced = false)).single()
        assertEquals("AIR-UASFM-004" to AssessmentStatus.CAUTION, unverified.ruleId to unverified.status)
        assertTrue(uasfm(AirspaceInfo(primaryClass = AirspaceClass.CLASS_G)).isEmpty())
        assertTrue(uasfm(AirspaceInfo(primaryClass = AirspaceClass.CLASS_E, controlledClass = AirspaceClass.CLASS_E)).isEmpty())
        assertEquals(1, uasfm(AirspaceInfo(primaryClass = AirspaceClass.CLASS_D)).size) // fixture with only primaryClass
    }

    @Test
    fun outsideEveryGridNoRuleApplies() {
        assertTrue(uasfm(base.copy(uasFacilityMapCell = null)).isEmpty())
    }

    private fun rules(info: AirspaceInfo, plannedFt: Double): List<RuleResult> {
        val ctx = AssessmentContext(
            aircraft = Aircraft.getDefault(), pilot = Pilot.getDefault(), weather = null, forecast = null,
            spaceWeather = null, airspace = info, sunData = null, flightWindow = FlightWindow(0L, 7_200_000L),
            location = LocationInfo(32.73, -117.17), gnss = null, terrainProfile = null, plannedAltitudeAglFt = plannedFt,
            hasInternetConnection = true
        )
        return AirspaceRuleEvaluator().evaluate(ctx).ruleResults
    }

    @Test
    fun plannedAltitudeDoesNotChangeTheStatus() {
        val info = base.copy(uasFacilityMapCell = cell(32.73, -117.17, 100))
        for (planned in listOf(50.0, 100.0, 400.0)) {
            assertEquals(listOf(AssessmentStatus.CAUTION), rules(info, planned).filter { it.ruleId.startsWith("AIR-UASFM") }.map { it.status })
        }
    }

    @Test
    fun homeCardShowsTheGridResult() {
        fun secondary(info: AirspaceInfo): String {
            val rr = rules(info, 400.0)
            val worst = rr.maxByOrNull { it.status.priority }!!.status
            val result = AssessmentResult(
                overallStatus = worst, primaryHeadline = "", primaryReasons = emptyList(),
                categoryAssessments = listOf(CategoryAssessment(AssessmentCategory.AIRSPACE, worst, rr, "")),
                evaluatedAtEpochMs = 0L, flightWindow = FlightWindow(0L, 7_200_000L), aircraft = Aircraft.getDefault(),
                pilot = Pilot.getDefault(), location = LocationInfo(32.73, -117.17)
            )
            return AirspaceCardText.of(info, result).text.secondary
        }
        assertEquals("LAANC up to 200 ft (KSAN)", secondary(base.copy(uasFacilityMapCell = cell(32.73, -117.17, 200))))
        assertEquals("0 ft LAANC grid (KSAN)", secondary(base.copy(uasFacilityMapCell = cell(32.73, -117.17, 0))))
        assertEquals("Authorization up to 100 ft (FAADroneZone)",
            secondary(base.copy(uasFacilityMapCell = cell(32.73, -117.17, 100, facility(laanc = false)))))
        assertEquals("LAANC grid unverified", secondary(base.copy(uasFacilityMapSourced = false)))
        assertEquals("LAANC Approval Required", secondary(base.copy(uasFacilityMapCell = null)))
    }

    // ---------- Map wording and style ----------

    @Test
    fun inspectionWordingListsLaancOptions() {
        val c = cell(32.73, -117.17, 200)
        assertEquals("LAANC: Part 107 automatic approval, recreational automatic approval, Part 107 further coordination above 200 ft",
            UasfmText.laancOptions(c))
        assertEquals("LAANC not available here: request authorization through FAADroneZone",
            UasfmText.laancOptions(cell(32.73, -117.17, 200, facility(laanc = false))))
        assertEquals("KSAN San Diego Intl", UasfmText.facilitiesText(c))
        // Seen on the emulator 2026-11-28: a 0 ft LAANC cell must not advertise automatic approval.
        assertEquals("LAANC: no automatic approval at 0 ft, Part 107 further coordination",
            UasfmText.laancOptions(cell(32.73, -117.17, 0)))
    }

    @Test
    fun legibilityThresholdAndColourBands() {
        assertFalse(UasfmGridStyle.isLegible(cellWidthPx = 80f, density = 3f)) // 26.7 dp
        assertTrue(UasfmGridStyle.isLegible(cellWidthPx = 84f, density = 3f))  // 28 dp
        assertEquals(UasfmGridStyle.bands[0].rgb, UasfmGridStyle.rgb(0, true))
        assertEquals(UasfmGridStyle.bands[1].rgb, UasfmGridStyle.rgb(100, true))
        assertEquals(UasfmGridStyle.bands[2].rgb, UasfmGridStyle.rgb(150, true))
        assertEquals(UasfmGridStyle.bands[3].rgb, UasfmGridStyle.rgb(300, true))
        assertEquals(UasfmGridStyle.bands[4].rgb, UasfmGridStyle.rgb(400, true))
        assertEquals(UasfmGridStyle.bands[5].rgb, UasfmGridStyle.rgb(400, false))
    }
}
