package com.taksolutions.uasready.ui.presentation

import com.taksolutions.uasready.domain.engine.CloudCeiling
import com.taksolutions.uasready.domain.model.AircraftLimitations
import com.taksolutions.uasready.domain.model.AssessmentStatus
import com.taksolutions.uasready.domain.model.HourlyForecastInterval
import com.taksolutions.uasready.domain.model.PrecipitationType
import com.taksolutions.uasready.domain.model.WeatherForecast
import com.taksolutions.uasready.domain.model.WeatherObservation
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/** Weather for one forecast block, taken from the live (or cached) observation or hourly forecast. */
data class ForecastBlockConditions(
    val tempF: Double,
    val windSpeedMph: Double,
    val windGustMph: Double,
    val windDirectionDegrees: Int,
    val windDirectionCardinal: String,
    val cloudCoverPercent: Int?,
    val cloudCeilingFt: Double?,
    val lowCloudCoverPercent: Int?,
    val precipitationProbabilityPercent: Int,
    val precipitationRateInchesPerHour: Double,
    val precipitationType: PrecipitationType,
    val conditionsDescription: String
)

/** One 30-minute block of the 120-minute forecast. [conditions] null = no data for this time (DATA_UNAVAILABLE). */
data class ForecastTimeBlock(
    val offsetMinutes: Int,
    val timeFormatted: String,
    val offsetLabel: String,
    val conditions: ForecastBlockConditions?,
    val status: AssessmentStatus
)

/**
 * Builds the 120-minute forecast blocks shown on the Detailed Report.
 *
 * Rule (same as [OverviewCardText]): a block never shows a value that did not come from a weather
 * source. Earlier code fell back to invented values (72°F, 8 mph gusting 14, "Clear Sky") when no
 * weather had loaded and graded them GO.
 */
object ForecastBlocks {

    val OFFSETS_MIN = listOf(0, 30, 60, 90, 120)

    /** An hourly interval stands for a block only when it is this close to the block's time. */
    const val MAX_INTERVAL_GAP_MS = 90 * 60 * 1000L

    fun of(
        observation: WeatherObservation?,
        forecast: WeatherForecast?,
        flightStartEpochMs: Long,
        limitations: AircraftLimitations,
        timeFormat: SimpleDateFormat = SimpleDateFormat("HH:mm", Locale.US)
    ): List<ForecastTimeBlock> = OFFSETS_MIN.map { offsetMin ->
        val targetMs = flightStartEpochMs + offsetMin * 60_000L
        val conditions = if (offsetMin == 0 && observation != null) fromObservation(observation)
        else nearestInterval(forecast, targetMs)?.let(::fromInterval)
        ForecastTimeBlock(
            offsetMinutes = offsetMin,
            timeFormatted = timeFormat.format(Date(targetMs)),
            offsetLabel = if (offsetMin == 0) "T+0m (Launch)" else "T+${offsetMin}m",
            conditions = conditions,
            status = conditions?.let { status(it, limitations) } ?: AssessmentStatus.DATA_UNAVAILABLE
        )
    }

    private fun nearestInterval(forecast: WeatherForecast?, targetMs: Long): HourlyForecastInterval? =
        forecast?.intervals
            ?.minByOrNull { abs(it.timestampEpochMs - targetMs) }
            ?.takeIf { abs(it.timestampEpochMs - targetMs) <= MAX_INTERVAL_GAP_MS }

    private fun fromObservation(o: WeatherObservation) = ForecastBlockConditions(
        tempF = o.temperatureF,
        windSpeedMph = o.windSpeedMph,
        windGustMph = o.windGustMph,
        windDirectionDegrees = o.windDirectionDegrees,
        windDirectionCardinal = degreesToCardinal(o.windDirectionDegrees),
        cloudCoverPercent = o.cloudCoverPercent,
        cloudCeilingFt = o.cloudCeilingFt,
        lowCloudCoverPercent = o.lowCloudCoverPercent,
        precipitationProbabilityPercent = o.precipitationProbabilityPercent,
        precipitationRateInchesPerHour = o.precipitationRateInchesPerHour,
        precipitationType = o.precipitationType,
        conditionsDescription = o.conditionsDescription
    )

    private fun fromInterval(h: HourlyForecastInterval) = ForecastBlockConditions(
        tempF = h.temperatureF,
        windSpeedMph = h.windSpeedMph,
        windGustMph = h.windGustMph,
        windDirectionDegrees = h.windDirectionDegrees,
        windDirectionCardinal = degreesToCardinal(h.windDirectionDegrees),
        cloudCoverPercent = h.cloudCoverPercent,
        cloudCeilingFt = h.cloudCeilingFt,
        lowCloudCoverPercent = h.lowCloudCoverPercent,
        precipitationProbabilityPercent = h.precipitationProbabilityPercent,
        precipitationRateInchesPerHour = h.precipitationRateInchesPerHour,
        precipitationType = h.precipitationType,
        conditionsDescription = h.conditionsDescription
    )

    private fun status(c: ForecastBlockConditions, l: AircraftLimitations): AssessmentStatus = when {
        c.tempF < l.minOperatingTempF || c.tempF > l.maxOperatingTempF -> AssessmentStatus.NO_GO
        c.windGustMph > l.maxGustSpeedMph || c.windSpeedMph > l.maxSustainedWindSpeedMph -> AssessmentStatus.NO_GO
        c.precipitationType != PrecipitationType.NONE && !l.precipitationAllowed && c.precipitationRateInchesPerHour > 0.0 -> AssessmentStatus.NO_GO
        c.tempF <= l.minOperatingTempF + 5.0 || c.tempF >= l.maxOperatingTempF - 5.0 -> AssessmentStatus.CAUTION
        c.windGustMph >= l.maxGustSpeedMph - 5.0 || c.windSpeedMph >= l.maxSustainedWindSpeedMph - 4.0 -> AssessmentStatus.CAUTION
        c.precipitationProbabilityPercent >= 30 || (c.cloudCeilingFt != null && c.cloudCeilingFt < 1000.0) -> AssessmentStatus.CAUTION
        c.cloudCeilingFt == null && CloudCeiling.status(c.lowCloudCoverPercent) != AssessmentStatus.GO -> AssessmentStatus.CAUTION
        else -> AssessmentStatus.GO
    }

    /** Ceiling line of a block: a reported height, or what low cloud says; never "Unlimited" without data. */
    fun ceilingText(c: ForecastBlockConditions): String = c.cloudCeilingFt?.let { "${it.toInt()} ft" }
        ?: when (CloudCeiling.classify(c.lowCloudCoverPercent)) {
            CloudCeiling.Unreported.NO_LOW_CEILING -> "No low ceiling"
            CloudCeiling.Unreported.LOW_CLOUD_HEIGHT_UNKNOWN -> "Low cloud ${c.lowCloudCoverPercent}%"
            CloudCeiling.Unreported.NO_CLOUD_DATA -> "Not reported"
        }

    fun degreesToCardinal(degrees: Int): String {
        val directions = arrayOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
        val index = (((degrees % 360) + 360) % 360 / 22.5 + 0.5).toInt() % 16
        return directions[index]
    }
}
