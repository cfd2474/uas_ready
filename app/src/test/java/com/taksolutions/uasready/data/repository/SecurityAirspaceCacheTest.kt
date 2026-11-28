package com.taksolutions.uasready.data.repository

import com.taksolutions.uasready.domain.engine.rules.SecurityAirspaceRules
import com.taksolutions.uasready.domain.model.*
import com.taksolutions.uasready.ui.presentation.AirspaceCardText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

/** Chunk 12: 24 h fallback cache for national-security / DC SFRA (owner decision 2026-11-28). */
class SecurityAirspaceCacheTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val hour = 60 * 60 * 1000L
    private var now = 1_000 * hour
    private var liveFails = false
    private var liveCalls = 0

    private val site = NationalSecurityUasSite("20261016-DHS-ZLA-1", "US–Mexico border 1 NM UAS zone (ZLA)", "DHS CBP",
        "Surface", "400' AGL", "WAIVERS@EXAMPLE.GOV", isMexicoBorderStrip = true)

    private val live = object : SecurityAirspaceRepository {
        override suspend fun getSecurityAirspace(latitude: Double, longitude: Double): Result<SecurityAirspaceSnapshot> {
            liveCalls++
            return if (liveFails) Result.failure(AirspaceQuotaExceededException("429"))
            else Result.success(SecurityAirspaceSnapshot(listOf(site), emptyList(), DcSfraZone.SFRA, fetchedEpochMs = now))
        }
    }

    private fun repo() = CachingSecurityAirspaceRepository(live, FileSecuritySnapshotStore(tmp.root.resolve("sec.json")), clock = { now })

    @Test
    fun liveIsAlwaysAskedFirstEvenWithAFreshCache() = runBlocking {
        repo().getSecurityAirspace(32.55, -117.03)
        now += hour
        val r = repo().getSecurityAirspace(32.55, -117.03).getOrThrow()
        assertEquals(2, liveCalls)
        assertFalse(r.isCached)
    }

    @Test
    fun whenLiveFailsAFreshCheckAtTheSameSpotIsServedMarkedCached() = runBlocking {
        repo().getSecurityAirspace(32.55, -117.03)
        liveFails = true
        now += 23 * hour
        val r = repo().getSecurityAirspace(32.5505, -117.0305).getOrThrow() // ≈ 70 m away
        assertTrue(r.isCached)
        assertEquals(listOf(site.faaId), r.sitesAtLaunchPoint.map { it.faaId })
        assertEquals(DcSfraZone.SFRA, r.dcSfraZone)
    }

    @Test
    fun cacheIsNotUsedAfter24hOrAwayFromTheCheckedSpot() = runBlocking {
        repo().getSecurityAirspace(32.55, -117.03)
        liveFails = true
        now += 2 * hour
        // 0.01° ≈ 0.6 NM away: "inside" was decided for a different point.
        assertTrue(repo().getSecurityAirspace(32.56, -117.03).isFailure)
        now += 23 * hour // 25 h old
        assertTrue(repo().getSecurityAirspace(32.55, -117.03).isFailure)
    }

    @Test
    fun liveFailureWithoutCacheStaysAFailure() = runBlocking {
        liveFails = true
        assertTrue(repo().getSecurityAirspace(32.55, -117.03).isFailure)
    }

    // ---------- Rules and card ----------

    private val checked = AirspaceInfo(tfrDataSourced = true, securityAirspaceSourced = true, timestampEpochMs = 10 * hour)

    @Test
    fun cachedClearIsCautionNotGo() {
        // The airspace snapshot itself is from 9 h (cache-first); the age must be measured from "now" (seen on the emulator).
        val info = checked.copy(timestampEpochMs = 9 * hour, securityAirspaceCachedAtEpochMs = 8 * hour)
        val r = SecurityAirspaceRules.evaluate(info, nowEpochMs = 8 * hour + 4 * 60_000L)
        assertEquals(listOf("AIR-NSUAS-005" to AssessmentStatus.CAUTION), r.map { it.ruleId to it.status })
        assertTrue(r.single().explanation, r.single().explanation.contains("4 min ago"))
        assertTrue(SecurityAirspaceRules.evaluate(info, nowEpochMs = 11 * hour).single().explanation.contains("3 h ago"))
        assertEquals(listOf("AIR-NSUAS-003" to AssessmentStatus.GO), SecurityAirspaceRules.evaluate(checked).map { it.ruleId to it.status })
    }

    @Test
    fun cachedInsideStaysNoGo() {
        val r = SecurityAirspaceRules.evaluate(checked.copy(nationalSecuritySitesAtLaunch = listOf(site), securityAirspaceCachedAtEpochMs = 9 * hour))
        assertEquals(AssessmentStatus.NO_GO, r.maxByOrNull { it.status.priority }!!.status)
        assertTrue(r.any { it.ruleId == "AIR-NSUAS-001" } && r.any { it.ruleId == "AIR-NSUAS-005" })
    }

    @Test
    fun homeCardSaysTheCheckIsCached() {
        val info = checked.copy(securityAirspaceCachedAtEpochMs = 9 * hour)
        assertEquals("No-drone zones: cached check", AirspaceCardText.of(info, null).text.secondary)
    }
}
