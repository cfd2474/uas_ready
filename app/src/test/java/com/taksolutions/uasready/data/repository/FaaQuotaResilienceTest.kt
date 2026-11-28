package com.taksolutions.uasready.data.repository

import com.taksolutions.uasready.domain.model.*
import com.taksolutions.uasready.ui.presentation.AirspaceCardText
import com.taksolutions.uasready.ui.presentation.CardText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

/** Chunk 11: FAA ArcGIS org-wide quota saturation (docs/PLATFORM_REFERENCE.md, 2026-11-28). */
class FaaQuotaResilienceTest {

    // ---------- Quota detection and retry policy ----------

    @Test
    fun quotaRejectionIsRecognisedDirectlyAsCauseAndAsSuppressed() {
        val quota = AirspaceQuotaExceededException("FAA Special_Use_Airspace query error 429")
        assertTrue(FaaQuotaRetryPolicy.isQuotaFailure(quota))
        assertTrue(FaaQuotaRetryPolicy.isQuotaFailure(IOException("wrapped", quota)))
        // LiveAirspaceRepository's parallel queries: the first failure carries the second as suppressed (seen on device).
        val first = IOException("FAA Class_Airspace query failed: HTTP 500").apply { addSuppressed(quota) }
        assertTrue(FaaQuotaRetryPolicy.isQuotaFailure(first))
        assertFalse(FaaQuotaRetryPolicy.isQuotaFailure(IOException("Unable to resolve host")))
        assertFalse(FaaQuotaRetryPolicy.isQuotaFailure(null))
    }

    @Test
    fun selfReferencingCausesDoNotLoop() {
        val a = IOException("a"); val b = IOException("b", a); a.addSuppressed(b)
        assertFalse(FaaQuotaRetryPolicy.isQuotaFailure(a))
    }

    @Test
    fun retriesFollowTheServerHintAndStop() {
        val p = FaaQuotaRetryPolicy()
        assertEquals(listOf(60_000L, 60_000L, 60_000L, null), (1..4).map { p.delayBefore(it) })
        assertNull(p.delayBefore(0))
    }

    // ---------- Cache first ----------

    @get:Rule
    val tmp = TemporaryFolder()

    private val hour = 60 * 60 * 1000L
    private var now = 1_000 * hour
    private var liveCalls = 0
    private var liveFails = false

    private val live = object : AirspaceRepository {
        override suspend fun getAirspaceSnapshot(latitude: Double, longitude: Double): Result<AirspaceSnapshot> {
            liveCalls++
            return if (liveFails) Result.failure(AirspaceQuotaExceededException("429"))
            else Result.success(AirspaceSnapshot(latitude, longitude, emptyList(), fetchedEpochMs = now, sourceName = "live"))
        }
    }

    private fun repo() = CachingAirspaceRepository(live, FileAirspaceSnapshotStore(tmp.root.resolve("cache.json")), clock = { now })

    @Test
    fun snapshotUnderADayOldIsServedWithoutANetworkCallAsCurrent() = runBlocking {
        repo().getAirspaceSnapshot(34.0, -117.0)
        assertEquals(1, liveCalls)
        now += 23 * hour
        liveFails = true // the FAA is saturated, but the fresh snapshot means no query is made
        val r = repo().getAirspaceSnapshot(34.02, -117.02).getOrThrow()
        assertEquals(1, liveCalls)
        assertFalse("fresh data is current, not the stale fallback", r.isCached)
    }

    @Test
    fun afterADayTheLiveSourceIsAskedAgainAndOlderCacheIsTheMarkedFallback() = runBlocking {
        repo().getAirspaceSnapshot(34.0, -117.0)
        now += 25 * hour
        liveFails = true
        val r = repo().getAirspaceSnapshot(34.0, -117.0).getOrThrow()
        assertEquals(2, liveCalls)
        assertTrue(r.isCached)
    }

    // ---------- Home card wording ----------

    @Test
    fun missingAirspaceSaysFaaBusyWhenTheQuotaWasHit() {
        assertEquals(CardText("FAA service busy", "Retrying automatically"),
            AirspaceCardText.of(null, null, faaQuotaLimited = true, faaRetrying = true).text)
        assertEquals(CardText("FAA service busy", "Tap refresh to try again"),
            AirspaceCardText.of(null, null, faaQuotaLimited = true, faaRetrying = false).text)
        assertEquals(CardText("Airspace Unavailable", "Live FAA data required"), AirspaceCardText.of(null, null).text)
    }
}
