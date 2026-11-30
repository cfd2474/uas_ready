package com.taksolutions.uasready.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class PrecipitationType {
    NONE,
    RAIN,
    DRIZZLE,
    SNOW,
    FREEZING_RAIN,
    SLEET,
    HAIL,
    THUNDERSTORM;

    /** How the type is written for people, e.g. "Freezing rain" (never the enum name). */
    val label: String
        get() = name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}

@Serializable
data class WeatherObservation(
    val temperatureF: Double,
    val apparentTemperatureF: Double,
    val windSpeedMph: Double,
    val windGustMph: Double,
    val windDirectionDegrees: Int,
    val visibilityStatuteMiles: Double,
    /** Total cloud cover; null = not reported. */
    val cloudCoverPercent: Int?,
    /** Cloud ceiling height when a source reports one; null = not reported (NOT "unlimited"). */
    val cloudCeilingFt: Double?,
    /** Low cloud and fog below 3 km (Open-Meteo `cloud_cover_low`); null = not reported. */
    val lowCloudCoverPercent: Int? = null,
    val precipitationProbabilityPercent: Int,
    val precipitationRateInchesPerHour: Double,
    val precipitationType: PrecipitationType = PrecipitationType.NONE,
    val relativeHumidityPercent: Int,
    val pressureInHg: Double,
    val thunderstormProbabilityPercent: Int = 0,
    val conditionsDescription: String,
    val timestampEpochMs: Long,
    val sourceName: String = "NOAA/NWS Live",
    val isStale: Boolean = false
)

@Serializable
data class HourlyForecastInterval(
    val timestampEpochMs: Long,
    val temperatureF: Double,
    val windSpeedMph: Double,
    val windGustMph: Double,
    val windDirectionDegrees: Int,
    val visibilityStatuteMiles: Double,
    /** Cloud ceiling height when a source reports one; null = not reported (NOT "unlimited"). */
    val cloudCeilingFt: Double?,
    val precipitationProbabilityPercent: Int,
    val precipitationRateInchesPerHour: Double,
    val precipitationType: PrecipitationType = PrecipitationType.NONE,
    val thunderstormProbabilityPercent: Int = 0,
    val conditionsDescription: String,
    /** Total cloud cover; null = not reported. */
    val cloudCoverPercent: Int? = null,
    /** Low cloud and fog below 3 km (Open-Meteo `cloud_cover_low`); null = not reported. */
    val lowCloudCoverPercent: Int? = null
)

@Serializable
data class WeatherForecast(
    val intervals: List<HourlyForecastInterval>,
    val generatedAtEpochMs: Long,
    val sourceName: String = "NOAA/NWS Hourly Forecast"
)
