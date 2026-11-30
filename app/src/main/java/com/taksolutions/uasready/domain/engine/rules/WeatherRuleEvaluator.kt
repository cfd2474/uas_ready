package com.taksolutions.uasready.domain.engine.rules

import com.taksolutions.uasready.domain.engine.AssessmentContext
import com.taksolutions.uasready.domain.engine.CategoryRuleEvaluator
import com.taksolutions.uasready.domain.engine.CloudCeiling
import com.taksolutions.uasready.domain.model.*

class WeatherRuleEvaluator(
    private val nowEpochMs: () -> Long = System::currentTimeMillis
) : CategoryRuleEvaluator {
    override val category: AssessmentCategory = AssessmentCategory.WEATHER

    override fun evaluate(context: AssessmentContext): CategoryAssessment {
        val weather = context.weather
        if (weather == null) {
            return CategoryAssessment(
                category = category,
                status = AssessmentStatus.DATA_UNAVAILABLE,
                ruleResults = listOf(
                    RuleResult(
                        ruleId = "WX-MISSING",
                        category = category,
                        status = AssessmentStatus.DATA_UNAVAILABLE,
                        title = "Live Weather Unavailable",
                        inputValueFormatted = "No Data",
                        thresholdFormatted = "Live Connection Required",
                        explanation = "Live weather telemetry could not be retrieved. Flight assessment cannot be certified safe."
                    )
                ),
                summary = "Missing live meteorological telemetry"
            )
        }

        val rules = mutableListOf<RuleResult>()

        // 1. Visibility Rule (Part 107 requires >= 3 Statute Miles)
        val vis = weather.visibilityStatuteMiles
        when {
            vis < 3.0 -> rules.add(
                RuleResult(
                    ruleId = "WX-VIS-001",
                    category = category,
                    status = AssessmentStatus.NO_GO,
                    title = "Flight Visibility (Below Minimum)",
                    inputValueFormatted = String.format("%.1f SM", vis),
                    thresholdFormatted = ">= 3.0 SM (14 CFR § 107.51(c))",
                    explanation = String.format("Current flight visibility of %.1f SM is below the 3.0 statute mile statutory minimum for sUAS operations.", vis)
                )
            )
            vis < 4.0 -> rules.add(
                RuleResult(
                    ruleId = "WX-VIS-002",
                    category = category,
                    status = AssessmentStatus.CAUTION,
                    title = "Flight Visibility (Marginal)",
                    inputValueFormatted = String.format("%.1f SM", vis),
                    thresholdFormatted = ">= 4.0 SM recommended",
                    explanation = String.format("Marginal visibility of %.1f SM. Visual Observer and heightened manned-aircraft scan required.", vis)
                )
            )
            else -> rules.add(
                RuleResult(
                    ruleId = "WX-VIS-003",
                    category = category,
                    status = AssessmentStatus.GO,
                    title = "Flight Visibility",
                    inputValueFormatted = String.format("%.1f SM", vis),
                    thresholdFormatted = ">= 3.0 SM",
                    explanation = String.format("Visibility (%.1f SM) satisfies operational minimums.", vis)
                )
            )
        }

        // 2. Cloud Ceiling Clearance Rule (500 ft below clouds)
        val ceiling = weather.cloudCeilingFt
        val plannedAlt = context.plannedAltitudeAglFt
        val minRequiredCeiling = plannedAlt + 500.0

        if (ceiling != null) {
            when {
                ceiling < minRequiredCeiling -> rules.add(
                    RuleResult(
                        ruleId = "WX-CEIL-001",
                        category = category,
                        status = AssessmentStatus.NO_GO,
                        title = "Cloud Ceiling Clearance",
                        inputValueFormatted = String.format("%.0f ft AGL", ceiling),
                        thresholdFormatted = String.format(">= %.0f ft AGL (500 ft above planned %.0f ft flight)", minRequiredCeiling, plannedAlt),
                        explanation = String.format("Cloud ceiling of %.0f ft AGL violates the required 500 ft vertical cloud clearance for a %.0f ft AGL flight.", ceiling, plannedAlt)
                    )
                )
                ceiling < minRequiredCeiling + 400.0 -> rules.add(
                    RuleResult(
                        ruleId = "WX-CEIL-002",
                        category = category,
                        status = AssessmentStatus.CAUTION,
                        title = "Low Cloud Ceiling",
                        inputValueFormatted = String.format("%.0f ft AGL", ceiling),
                        thresholdFormatted = String.format("> %.0f ft AGL", minRequiredCeiling + 400.0),
                        explanation = String.format("Cloud ceiling (%.0f ft AGL) is near the regulatory 500 ft buffer above planned operating altitude.", ceiling)
                    )
                )
                else -> rules.add(
                    RuleResult(
                        ruleId = "WX-CEIL-003",
                        category = category,
                        status = AssessmentStatus.GO,
                        title = "Cloud Ceiling",
                        inputValueFormatted = String.format("%.0f ft AGL", ceiling),
                        thresholdFormatted = String.format(">= %.0f ft AGL", minRequiredCeiling),
                        explanation = String.format("Cloud ceiling (%.0f ft AGL) provides ample clearance above operating altitude.", ceiling)
                    )
                )
            }
        } else {
            // No ceiling height reported (Open-Meteo has none): judge from low cloud cover, never assume clear.
            val low = weather.lowCloudCoverPercent
            val required = String.format(java.util.Locale.US, ">= %.0f ft AGL", minRequiredCeiling)
            val confirm = String.format(java.util.Locale.US, "Confirm the ceiling is at least %.0f ft AGL (nearest airport METAR or visually) before flight.", minRequiredCeiling)
            rules.add(
                when (CloudCeiling.classify(low)) {
                    CloudCeiling.Unreported.NO_LOW_CEILING -> RuleResult(
                        ruleId = "WX-CEIL-004",
                        category = category,
                        status = AssessmentStatus.GO,
                        title = "Cloud Ceiling",
                        inputValueFormatted = "No low ceiling (low cloud $low%)",
                        thresholdFormatted = ">= 500 ft above flight",
                        explanation = "Low cloud below 3 km covers $low% of the sky: no broken or overcast low layer that could form a ceiling."
                    )
                    CloudCeiling.Unreported.LOW_CLOUD_HEIGHT_UNKNOWN -> RuleResult(
                        ruleId = "WX-CEIL-005",
                        category = category,
                        status = AssessmentStatus.CAUTION,
                        title = "Low Cloud, Ceiling Height Not Reported",
                        inputValueFormatted = "Low cloud $low%",
                        thresholdFormatted = required,
                        explanation = "Broken or overcast cloud (or fog) below 3 km covers $low% of the sky, but its height is not reported. $confirm"
                    )
                    CloudCeiling.Unreported.NO_CLOUD_DATA -> RuleResult(
                        ruleId = "WX-CEIL-006",
                        category = category,
                        status = AssessmentStatus.CAUTION,
                        title = "Cloud Ceiling Not Reported",
                        inputValueFormatted = "Not reported",
                        thresholdFormatted = required,
                        explanation = "The weather source did not report cloud cover or ceiling. $confirm"
                    )
                }
            )
        }

        // 3. Thunderstorm & Severe Convective Weather Rule
        val tstormProb = weather.thunderstormProbabilityPercent
        when {
            weather.precipitationType == PrecipitationType.THUNDERSTORM || tstormProb >= 50 -> rules.add(
                RuleResult(
                    ruleId = "WX-STM-001",
                    category = category,
                    status = AssessmentStatus.NO_GO,
                    title = "Thunderstorm / Severe Convective Activity",
                    inputValueFormatted = if (weather.precipitationType == PrecipitationType.THUNDERSTORM) "Active Thunderstorm" else "$tstormProb% Probability",
                    thresholdFormatted = "< 25% Probability",
                    explanation = "Active or imminent thunderstorm activity in operational zone. Extreme risk of severe downdrafts, microbursts, and lightning."
                )
            )
            tstormProb >= 25 -> rules.add(
                RuleResult(
                    ruleId = "WX-STM-002",
                    category = category,
                    status = AssessmentStatus.CAUTION,
                    title = "Convective Activity Risk",
                    inputValueFormatted = "$tstormProb% Probability",
                    thresholdFormatted = "< 25% Probability",
                    explanation = "Elevated probability of thunderstorm formation during flight operations."
                )
            )
            else -> rules.add(
                RuleResult(
                    ruleId = "WX-STM-003",
                    category = category,
                    status = AssessmentStatus.GO,
                    title = "Convective Activity",
                    inputValueFormatted = "Low / None ($tstormProb%)",
                    thresholdFormatted = "< 25%",
                    explanation = "No significant thunderstorm or convective activity detected."
                )
            )
        }

        // 4. Forecast degradation evaluation across 120-minute flight window
        val forecast = context.forecast
        if (forecast != null && forecast.intervals.isNotEmpty()) {
            val windowSampling = context.flightWindow.getSamplingIntervals()
            for (sampleTime in windowSampling) {
                // Find matching forecast interval
                val interval = forecast.intervals.minByOrNull { Math.abs(it.timestampEpochMs - sampleTime) }
                if (interval != null) {
                    val offsetMin = (sampleTime - context.flightWindow.startEpochMs) / (60 * 1000)
                    if (interval.visibilityStatuteMiles < 3.0) {
                        val status = if (offsetMin < 60) AssessmentStatus.NO_GO else AssessmentStatus.CAUTION
                        rules.add(
                            RuleResult(
                                ruleId = if (offsetMin < 60) "WX-FCST-VIS-001" else "WX-FCST-VIS-002",
                                category = category,
                                status = status,
                                title = if (offsetMin < 60) "Forecast Visibility Below Min (< 60m)" else "Forecast Visibility Degraded in 60-120m Window",
                                inputValueFormatted = String.format("%.1f SM at +%dm", interval.visibilityStatuteMiles, offsetMin),
                                thresholdFormatted = ">= 3.0 SM",
                                explanation = if (offsetMin < 60) {
                                    String.format("Forecast visibility drops below 3.0 SM (%.1f SM) at +%d min into the 0–60 min flight window. Flight prohibited.", interval.visibilityStatuteMiles, offsetMin)
                                } else {
                                    String.format("Forecast visibility drops to %.1f SM at +%d min (60–120 min window). Short flight under 60 min permitted; plan for deteriorating visibility.", interval.visibilityStatuteMiles, offsetMin)
                                },
                                isForecastDerived = true,
                                forecastTimeOffsetMinutes = offsetMin
                            )
                        )
                    }
                    if (interval.thunderstormProbabilityPercent >= 50) {
                        val status = if (offsetMin < 60) AssessmentStatus.NO_GO else AssessmentStatus.CAUTION
                        rules.add(
                            RuleResult(
                                ruleId = if (offsetMin < 60) "WX-FCST-STM-001" else "WX-FCST-STM-002",
                                category = category,
                                status = status,
                                title = if (offsetMin < 60) "Forecast Thunderstorm Hazard (< 60m)" else "Forecast Thunderstorm in 60-120m Window",
                                inputValueFormatted = String.format("%d%% at +%dm", interval.thunderstormProbabilityPercent, offsetMin),
                                thresholdFormatted = "< 50%",
                                explanation = if (offsetMin < 60) {
                                    String.format("Forecast thunderstorm probability increases to %d%% at +%d min into the 0–60 min flight window. Immediate flight prohibited.", interval.thunderstormProbabilityPercent, offsetMin)
                                } else {
                                    String.format("Forecast convective activity increases to %d%% at +%d min (60–120 min window). Caution: Complete operations before cell development.", interval.thunderstormProbabilityPercent, offsetMin)
                                },
                                isForecastDerived = true,
                                forecastTimeOffsetMinutes = offsetMin
                            )
                        )
                    }
                }
            }
        }

        // 5. Operating Temperature vs Aircraft Limits
        val temp = weather.temperatureF
        val minTemp = context.aircraft.limitations.minOperatingTempF
        val maxTemp = context.aircraft.limitations.maxOperatingTempF
        when {
            temp < minTemp -> rules.add(
                RuleResult(
                    ruleId = "WX-TEMP-001",
                    category = category,
                    status = AssessmentStatus.NO_GO,
                    title = "Temperature Below Operating Limit",
                    inputValueFormatted = String.format(java.util.Locale.US, "%.1f°F", temp),
                    thresholdFormatted = String.format(java.util.Locale.US, "Min %.1f°F (%s)", minTemp, context.aircraft.displayName),
                    explanation = String.format(java.util.Locale.US, "Current temperature (%.1f°F) is below %s's certified minimum operating temperature (%.1f°F). High risk of LiPo battery voltage collapse.", temp, context.aircraft.displayName, minTemp),
                    applicableAircraft = context.aircraft.displayName
                )
            )
            temp > maxTemp -> rules.add(
                RuleResult(
                    ruleId = "WX-TEMP-002",
                    category = category,
                    status = AssessmentStatus.NO_GO,
                    title = "Temperature Above Operating Limit",
                    inputValueFormatted = String.format(java.util.Locale.US, "%.1f°F", temp),
                    thresholdFormatted = String.format(java.util.Locale.US, "Max %.1f°F (%s)", maxTemp, context.aircraft.displayName),
                    explanation = String.format(java.util.Locale.US, "Current temperature (%.1f°F) exceeds %s's maximum operating temperature (%.1f°F). Severe risk of ESC thermal shutdown and battery overheating.", temp, context.aircraft.displayName, maxTemp),
                    applicableAircraft = context.aircraft.displayName
                )
            )
            temp <= minTemp + 5.0 || temp >= maxTemp - 5.0 -> rules.add(
                RuleResult(
                    ruleId = "WX-TEMP-003",
                    category = category,
                    status = AssessmentStatus.CAUTION,
                    title = "Temperature Near Operational Boundary",
                    inputValueFormatted = String.format(java.util.Locale.US, "%.1f°F", temp),
                    thresholdFormatted = String.format(java.util.Locale.US, "%.1f°F to %.1f°F", minTemp, maxTemp),
                    explanation = String.format(java.util.Locale.US, "Current temperature (%.1f°F) is near %s's operating limits (%.1f°F to %.1f°F). Monitor battery temperatures continuously.", temp, context.aircraft.displayName, minTemp, maxTemp),
                    applicableAircraft = context.aircraft.displayName
                )
            )
            else -> rules.add(
                RuleResult(
                    ruleId = "WX-TEMP-004",
                    category = category,
                    status = AssessmentStatus.GO,
                    title = "Operating Temperature",
                    inputValueFormatted = String.format(java.util.Locale.US, "%.1f°F", temp),
                    thresholdFormatted = String.format(java.util.Locale.US, "%.1f°F to %.1f°F", minTemp, maxTemp),
                    explanation = String.format(java.util.Locale.US, "Ambient temperature (%.1f°F) is within nominal operating range.", temp),
                    applicableAircraft = context.aircraft.displayName
                )
            )
        }

        // 6. Surface Wind & Gust Limits
        val windSpeed = weather.windSpeedMph
        val windGust = weather.windGustMph
        val maxSustained = context.aircraft.limitations.maxSustainedWindSpeedMph
        val maxGust = context.aircraft.limitations.maxGustSpeedMph

        when {
            windSpeed > maxSustained -> rules.add(
                RuleResult(
                    ruleId = "WX-WIND-001",
                    category = category,
                    status = AssessmentStatus.NO_GO,
                    title = "Sustained Wind Exceeded",
                    inputValueFormatted = String.format(java.util.Locale.US, "%.1f MPH", windSpeed),
                    thresholdFormatted = String.format(java.util.Locale.US, "Max %.1f MPH (%s)", maxSustained, context.aircraft.displayName),
                    explanation = String.format(java.util.Locale.US, "Sustained wind of %.1f MPH exceeds %s's limit (%.1f MPH).", windSpeed, context.aircraft.displayName, maxSustained),
                    applicableAircraft = context.aircraft.displayName
                )
            )
            windSpeed >= maxSustained - 4.0 -> rules.add(
                RuleResult(
                    ruleId = "WX-WIND-002",
                    category = category,
                    status = AssessmentStatus.CAUTION,
                    title = "Elevated Sustained Wind",
                    inputValueFormatted = String.format(java.util.Locale.US, "%.1f MPH", windSpeed),
                    thresholdFormatted = String.format(java.util.Locale.US, "< %.1f MPH", maxSustained - 4.0),
                    explanation = String.format(java.util.Locale.US, "Sustained wind (%.1f MPH) is near maximum aircraft limit (%.1f MPH).", windSpeed, maxSustained),
                    applicableAircraft = context.aircraft.displayName
                )
            )
            else -> rules.add(
                RuleResult(
                    ruleId = "WX-WIND-003",
                    category = category,
                    status = AssessmentStatus.GO,
                    title = "Sustained Wind Speed",
                    inputValueFormatted = String.format(java.util.Locale.US, "%.1f MPH", windSpeed),
                    thresholdFormatted = String.format(java.util.Locale.US, "Max %.1f MPH", maxSustained),
                    explanation = String.format(java.util.Locale.US, "Sustained winds (%.1f MPH) are within acceptable limits.", windSpeed),
                    applicableAircraft = context.aircraft.displayName
                )
            )
        }

        when {
            windGust > maxGust -> rules.add(
                RuleResult(
                    ruleId = "WX-GUST-001",
                    category = category,
                    status = AssessmentStatus.NO_GO,
                    title = "Wind Gust Limit Exceeded",
                    inputValueFormatted = String.format(java.util.Locale.US, "%.1f MPH", windGust),
                    thresholdFormatted = String.format(java.util.Locale.US, "Max %.1f MPH (%s)", maxGust, context.aircraft.displayName),
                    explanation = String.format(java.util.Locale.US, "Wind gusts (%.1f MPH) exceed %s's maximum certified limit (%.1f MPH).", windGust, context.aircraft.displayName, maxGust),
                    applicableAircraft = context.aircraft.displayName
                )
            )
            windGust >= maxGust - 5.0 -> rules.add(
                RuleResult(
                    ruleId = "WX-GUST-002",
                    category = category,
                    status = AssessmentStatus.CAUTION,
                    title = "Elevated Wind Gusts",
                    inputValueFormatted = String.format(java.util.Locale.US, "%.1f MPH", windGust),
                    thresholdFormatted = String.format(java.util.Locale.US, "< %.1f MPH", maxGust - 5.0),
                    explanation = String.format(java.util.Locale.US, "Wind gusts (%.1f MPH) are near maximum aircraft limit (%.1f MPH).", windGust, maxGust),
                    applicableAircraft = context.aircraft.displayName
                )
            )
            else -> rules.add(
                RuleResult(
                    ruleId = "WX-GUST-003",
                    category = category,
                    status = AssessmentStatus.GO,
                    title = "Wind Gusts",
                    inputValueFormatted = String.format(java.util.Locale.US, "%.1f MPH", windGust),
                    thresholdFormatted = String.format(java.util.Locale.US, "Max %.1f MPH", maxGust),
                    explanation = String.format(java.util.Locale.US, "Wind gusts (%.1f MPH) are within aircraft limits.", windGust),
                    applicableAircraft = context.aircraft.displayName
                )
            )
        }

        // Served from the on-device cache because the live fetch failed: never GO (chunk 13).
        if (weather.isStale) {
            val ageMin = ((nowEpochMs() - weather.timestampEpochMs) / 60_000L).coerceAtLeast(0)
            rules.add(
                RuleResult(
                    ruleId = "WX-CACHE-001",
                    category = category,
                    status = AssessmentStatus.CAUTION,
                    title = "Weather From Cache",
                    inputValueFormatted = "Observed $ageMin min ago",
                    thresholdFormatted = "Live weather",
                    explanation = "Live weather could not be retrieved; these are the conditions observed here $ageMin min ago. " +
                        "Check current wind and visibility on site before flight."
                )
            )
        }

        val worstStatus = rules.maxByOrNull { it.status.priority }?.status ?: AssessmentStatus.GO
        val summary = when (worstStatus) {
            AssessmentStatus.NO_GO -> "Meteorological or environmental limitations exceeded"
            AssessmentStatus.CAUTION -> "Marginal meteorological / environmental conditions detected"
            AssessmentStatus.GO -> "All weather and environmental conditions satisfy operational criteria"
            AssessmentStatus.DATA_UNAVAILABLE -> "Weather data incomplete"
        }

        return CategoryAssessment(
            category = category,
            status = worstStatus,
            ruleResults = rules,
            summary = summary
        )
    }
}
