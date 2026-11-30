package com.taksolutions.uasready.data.repository

import com.taksolutions.uasready.domain.engine.AssessmentContext
import com.taksolutions.uasready.domain.engine.rules.DataFreshnessRuleEvaluator
import com.taksolutions.uasready.domain.engine.rules.WeatherRuleEvaluator
import com.taksolutions.uasready.domain.model.*
import com.taksolutions.uasready.ui.presentation.ForecastBlocks
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

/** Chunk 14: readable status labels, accurate offline wording, real cloud data, no invented ceiling. */
class HonestLabelsAndCloudsTest {

    // ---------- Labels ----------

    @Test
    fun statusAndPrecipitationLabelsHaveNoUnderscores() {
        assertEquals(listOf("GO", "CAUTION", "NO-GO", "DATA UNAVAILABLE"), AssessmentStatus.values().map { it.label })
        assertEquals("Freezing rain", PrecipitationType.FREEZING_RAIN.label)
        assertTrue(PrecipitationType.values().none { it.label.contains('_') })
    }

    // ---------- Offline wording ----------

    @Test
    fun offlineRuleDescribesTheCachesTheAppActuallyHas() {
        val r = DataFreshnessRuleEvaluator().evaluate(context(weather = null, hasInternet = false))
        val net = r.ruleResults.single { it.ruleId == "DAT-NET-001" }
        assertFalse(net.explanation, net.explanation.contains("strictly disabled"))
        assertTrue(net.explanation.contains("never makes a flight GO"))
        assertEquals(AssessmentStatus.DATA_UNAVAILABLE, r.status)
    }

    // ---------- Cloud data from Open-Meteo ----------

    private fun openMeteo(currentCloud: String, hourlyCloud: String): String = """
        {"current":{"temperature_2m":60,"relative_humidity_2m":50,"apparent_temperature":60,"precipitation":0,
          "weather_code":45,"surface_pressure":1000,"wind_speed_10m":5,"wind_direction_10m":200,"wind_gusts_10m":8,
          "visibility":20000$currentCloud},
         "hourly":{"time":["2026-11-30T00:00","2026-11-30T01:00"],"temperature_2m":[60,59],"precipitation_probability":[0,0],
          "precipitation":[0,0],"weather_code":[45,3],"visibility":[20000,20000],"wind_speed_10m":[5,5],
          "wind_gusts_10m":[8,8],"wind_direction_10m":[200,200]$hourlyCloud}}
    """.trimIndent()

    private fun repoServing(body: String) = LiveWeatherRepository(
        OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }).build()
    )

    @Test
    fun cloudCoverComesFromTheSourceAndNoCeilingIsInvented() = runBlocking {
        val (o, f) = repoServing(openMeteo(
            ""","cloud_cover":96,"cloud_cover_low":88""",
            ""","cloud_cover":[96,40],"cloud_cover_low":[88,null]"""
        )).getWeatherData(33.9, -117.6).getOrThrow()
        // Weather code 45 (fog) used to give "75 % cover, no ceiling" (shown as Unlimited, GO).
        assertEquals(96, o.cloudCoverPercent)
        assertEquals(88, o.lowCloudCoverPercent)
        assertNull(o.cloudCeilingFt)
        assertEquals(listOf(96, 40), f.intervals.map { it.cloudCoverPercent })
        assertEquals(listOf(88, null), f.intervals.map { it.lowCloudCoverPercent })
        assertTrue(f.intervals.all { it.cloudCeilingFt == null })
    }

    @Test
    fun missingCloudFieldsAreNotReportedRatherThanGuessed() = runBlocking {
        val (o, f) = repoServing(openMeteo("", "")).getWeatherData(33.9, -117.6).getOrThrow()
        assertNull(o.cloudCoverPercent)
        assertNull(o.lowCloudCoverPercent)
        assertTrue(f.intervals.all { it.cloudCoverPercent == null && it.lowCloudCoverPercent == null })
    }

    // ---------- Ceiling rule ----------

    private fun obs(low: Int?, ceiling: Double? = null) = WeatherObservation(
        temperatureF = 60.0, apparentTemperatureF = 60.0, windSpeedMph = 5.0, windGustMph = 7.0, windDirectionDegrees = 200,
        visibilityStatuteMiles = 10.0, cloudCoverPercent = low, cloudCeilingFt = ceiling, lowCloudCoverPercent = low,
        precipitationProbabilityPercent = 0, precipitationRateInchesPerHour = 0.0, relativeHumidityPercent = 40,
        pressureInHg = 29.9, conditionsDescription = "x", timestampEpochMs = System.currentTimeMillis()
    )

    private fun context(weather: WeatherObservation?, hasInternet: Boolean = true) = AssessmentContext(
        aircraft = Aircraft.getDefault(), pilot = Pilot.getDefault(), weather = weather, forecast = null,
        spaceWeather = null, airspace = null, sunData = null, flightWindow = FlightWindow.defaultTwoHours(),
        location = ScenarioSimulator.DEMO_LOCATION, hasInternetConnection = hasInternet
    )

    private fun ceilingRule(o: WeatherObservation) =
        WeatherRuleEvaluator().evaluate(context(o)).ruleResults.single { it.ruleId.startsWith("WX-CEIL") }

    @Test
    fun unreportedCeilingIsJudgedFromLowCloudAndNeverAssumedClear() {
        assertEquals("WX-CEIL-004" to AssessmentStatus.GO, ceilingRule(obs(low = 10)).let { it.ruleId to it.status })
        assertEquals("WX-CEIL-005" to AssessmentStatus.CAUTION, ceilingRule(obs(low = 50)).let { it.ruleId to it.status })
        assertEquals("WX-CEIL-006" to AssessmentStatus.CAUTION, ceilingRule(obs(low = null)).let { it.ruleId to it.status })
        // A reported ceiling still goes through the height rules.
        assertEquals("WX-CEIL-001", ceilingRule(obs(low = 90, ceiling = 600.0)).ruleId)
    }

    @Test
    fun forecastBlocksShowCloudHonestly() {
        val start = 1_000_000L * 60_000
        fun block(low: Int?, cover: Int?) = ForecastBlocks.of(
            obs(low).copy(cloudCoverPercent = cover, timestampEpochMs = start), null, start, Aircraft.getDefault().limitations
        )[0]
        val clear = block(low = 5, cover = 5)
        assertEquals("No low ceiling", ForecastBlocks.ceilingText(clear.conditions!!))
        assertEquals(AssessmentStatus.GO, clear.status)
        val fog = block(low = 92, cover = 100)
        assertEquals("Low cloud 92%", ForecastBlocks.ceilingText(fog.conditions!!))
        assertEquals(AssessmentStatus.CAUTION, fog.status)
        val unknown = block(low = null, cover = null)
        assertEquals("Not reported", ForecastBlocks.ceilingText(unknown.conditions!!))
        assertNull(unknown.conditions!!.cloudCoverPercent)
        assertEquals(AssessmentStatus.CAUTION, unknown.status)
    }
}
