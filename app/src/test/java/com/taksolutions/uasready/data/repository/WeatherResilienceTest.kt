package com.taksolutions.uasready.data.repository

import com.taksolutions.uasready.domain.model.*
import com.taksolutions.uasready.ui.presentation.FetchFailureText
import com.taksolutions.uasready.ui.presentation.ForecastBlocks
import com.taksolutions.uasready.ui.presentation.OverviewCardText
import kotlinx.coroutines.runBlocking
import org.json.JSONException
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Chunk 13: no invented forecast values; weather failure reason, retry and 30-min cache. */
class WeatherResilienceTest {

    private val minute = 60_000L
    private val start = 1_000_000 * minute
    private val limits = Aircraft.getDefault().limitations

    private fun obs(at: Long, tempF: Double = 61.0) = WeatherObservation(
        temperatureF = tempF, apparentTemperatureF = tempF, windSpeedMph = 5.0, windGustMph = 7.0,
        windDirectionDegrees = 200, visibilityStatuteMiles = 10.0, cloudCoverPercent = 20, cloudCeilingFt = null, lowCloudCoverPercent = 10,
        precipitationProbabilityPercent = 0, precipitationRateInchesPerHour = 0.0, relativeHumidityPercent = 40,
        pressureInHg = 29.9, conditionsDescription = "Mainly Clear", timestampEpochMs = at
    )

    private fun hour(at: Long, gust: Double = 9.0) = HourlyForecastInterval(
        timestampEpochMs = at, temperatureF = 60.0, windSpeedMph = 6.0, windGustMph = gust, windDirectionDegrees = 210,
        visibilityStatuteMiles = 10.0, cloudCeilingFt = null, precipitationProbabilityPercent = 0,
        precipitationRateInchesPerHour = 0.0, conditionsDescription = "Clear Sky",
        cloudCoverPercent = 15, lowCloudCoverPercent = 10
    )

    // ---------- Forecast blocks ----------

    @Test
    fun withoutWeatherEveryBlockIsUnavailableAndHasNoValues() {
        // Seen on the Tab S10 FE 2026-11-29: five identical "Clear Sky • 72°F" blocks graded GO with no weather loaded.
        val blocks = ForecastBlocks.of(null, null, start, limits)
        assertEquals(5, blocks.size)
        assertTrue(blocks.all { it.conditions == null && it.status == AssessmentStatus.DATA_UNAVAILABLE })
    }

    @Test
    fun blocksUseTheObservationAtLaunchAndOnlyNearbyHourlyIntervals() {
        val forecast = WeatherForecast(listOf(hour(start + 30 * minute, gust = 9.0), hour(start + 60 * minute, gust = limits.maxGustSpeedMph + 5)), start)
        val blocks = ForecastBlocks.of(obs(start), forecast, start, limits)
        assertEquals(61.0, blocks[0].conditions!!.tempF, 0.0)
        assertEquals(AssessmentStatus.GO, blocks[1].status)
        assertEquals(AssessmentStatus.NO_GO, blocks[2].status)
        // T+90 is 30 min from the last interval: used. T+120 is 60 min away: still within 90 min.
        assertNotNull(blocks[3].conditions)
        // An interval more than 90 min away never stands in for a block.
        val far = ForecastBlocks.of(null, WeatherForecast(listOf(hour(start - 3 * 60 * minute)), start), start, limits)
        assertTrue(far.all { it.status == AssessmentStatus.DATA_UNAVAILABLE })
    }

    // ---------- Failure reason and Home card ----------

    @Test
    fun failureReasonsAreShortAndFollowTheCauseChain() {
        assertEquals("timed out", FetchFailureText.reason(SocketTimeoutException("Read timed out")))
        assertEquals("timed out", FetchFailureText.reason(IOException("wrapped", SocketTimeoutException())))
        assertEquals("no connection", FetchFailureText.reason(UnknownHostException("api.open-meteo.com")))
        assertEquals("server error 503", FetchFailureText.reason(Exception("Weather API HTTP Error: 503")))
        assertEquals("unexpected response", FetchFailureText.reason(JSONException("No value for current")))
        assertEquals("failed", FetchFailureText.reason(IllegalStateException("x")))
        assertNull(FetchFailureText.reason(null))
    }

    @Test
    fun homeCardShowsTheReasonOrTheCacheAge() {
        assertEquals(CardTextExpect("No live data", "Weather service: timed out"),
            OverviewCardText.weather(null, null, "timed out").let { CardTextExpect(it.primary, it.secondary) })
        assertEquals("Weather service unreachable", OverviewCardText.weather(null, null).secondary)
        val cached = OverviewCardText.weather(null, obs(start).copy(isStale = true), nowEpochMs = start + 12 * minute)
        assertTrue(cached.primary, cached.primary.endsWith("Cached 12 min"))
    }

    private data class CardTextExpect(val primary: String, val secondary: String)

    // ---------- Retry ----------

    private var now = start
    private var calls = 0
    private var failuresLeft = 0

    private val live = object : WeatherRepository {
        override suspend fun getWeatherData(latitude: Double, longitude: Double): Result<Pair<WeatherObservation, WeatherForecast>> {
            calls++
            return if (failuresLeft-- > 0) Result.failure(SocketTimeoutException("Read timed out"))
            else Result.success(obs(now) to WeatherForecast(listOf(hour(now)), now))
        }
    }

    @Test
    fun aFailedFetchIsRetriedOnceThenGivesUp() = runBlocking {
        val sleeps = mutableListOf<Long>()
        val retrying = RetryingWeatherRepository(live, sleep = { sleeps += it })
        failuresLeft = 1
        assertTrue(retrying.getWeatherData(33.9, -117.6).isSuccess)
        assertEquals(2, calls)
        assertEquals(listOf(2_000L), sleeps)
        failuresLeft = 5; calls = 0
        assertTrue(retrying.getWeatherData(33.9, -117.6).isFailure)
        assertEquals(2, calls)
    }

    // ---------- Cache ----------

    @get:Rule
    val tmp = TemporaryFolder()

    private fun cache() = CachingWeatherRepository(live, FileWeatherSnapshotStore(tmp.root.resolve("wx.json")), clock = { now })

    @Test
    fun liveWeatherIsCurrentAndRecentWeatherNearbyIsTheMarkedFallback() = runBlocking {
        assertFalse(cache().getWeatherData(33.90, -117.60).getOrThrow().first.isStale)
        now += 25 * minute
        failuresLeft = 1
        val (o, f) = cache().getWeatherData(33.92, -117.60).getOrThrow() // ≈ 2.2 km away
        assertTrue(o.isStale)
        assertEquals(start, o.timestampEpochMs) // keeps its real age for the freshness rule
        assertEquals(1, f.intervals.size)
    }

    @Test
    fun cacheIsNotUsedAfter30MinOrFartherThan5Km() = runBlocking {
        cache().getWeatherData(33.90, -117.60)
        now += 10 * minute
        failuresLeft = 1
        assertTrue(cache().getWeatherData(34.00, -117.60).isFailure) // ≈ 11 km
        now += 21 * minute // 31 min old
        failuresLeft = 1
        assertTrue(cache().getWeatherData(33.90, -117.60).isFailure)
    }

    @Test
    fun cachedWeatherIsGradedStaleByTheFreshnessRule() {
        val r = com.taksolutions.uasready.domain.engine.rules.DataFreshnessRuleEvaluator()
        val ctx = com.taksolutions.uasready.domain.engine.AssessmentContext(
            aircraft = Aircraft.getDefault(), pilot = Pilot.getDefault(),
            weather = obs(System.currentTimeMillis() - 2 * minute).copy(isStale = true), forecast = null,
            spaceWeather = null, airspace = null, sunData = null, flightWindow = FlightWindow.defaultTwoHours(),
            location = ScenarioSimulator.DEMO_LOCATION
        )
        val wx = r.evaluate(ctx).ruleResults.first { it.ruleId.startsWith("DAT-WX") }
        assertEquals("DAT-WX-001" to AssessmentStatus.CAUTION, wx.ruleId to wx.status)
    }

    @Test
    fun cachedWeatherIsNeverGoOnTheWeatherCard() {
        // Seen on the emulator: the cached card was badged GO.
        val evaluator = com.taksolutions.uasready.domain.engine.rules.WeatherRuleEvaluator(nowEpochMs = { start + 7 * minute })
        fun ctx(o: WeatherObservation) = com.taksolutions.uasready.domain.engine.AssessmentContext(
            aircraft = Aircraft.getDefault(), pilot = Pilot.getDefault(), weather = o, forecast = null,
            spaceWeather = null, airspace = null, sunData = null, flightWindow = FlightWindow.defaultTwoHours(),
            location = ScenarioSimulator.DEMO_LOCATION
        )
        val cached = evaluator.evaluate(ctx(obs(start).copy(isStale = true)))
        assertEquals(AssessmentStatus.CAUTION, cached.status)
        assertEquals("Observed 7 min ago", cached.ruleResults.single { it.ruleId == "WX-CACHE-001" }.inputValueFormatted)
        val live = evaluator.evaluate(ctx(obs(start)))
        assertEquals(AssessmentStatus.GO, live.status)
        assertTrue(live.ruleResults.none { it.ruleId == "WX-CACHE-001" })
    }
}
