package com.taksolutions.uasready.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class LocationInfo(
    val latitude: Double,
    val longitude: Double,
    val elevationFt: Double = 0.0,
    val displayName: String = "Acquiring GPS...",
    val accuracyMeters: Float = 0.0f,
    val isGpsDerived: Boolean = false,
    val ctafFrequency: String? = null,
    val ctafType: String? = null,
    val nearestAirportIdent: String? = null,
    val nearestAirportName: String? = null,
    val nearestAirportDistanceNm: Double? = null,
    /** Two-letter US state code from reverse geocoding; null when unknown (e.g. no geocoder / manual entry). */
    val stateCode: String? = null
) {
    val formattedCoordinates: String
        get() = if (latitude == 0.0 && longitude == 0.0) {
            "Searching for satellites..."
        } else {
            String.format(java.util.Locale.US, "%.4f° N, %.4f° W", latitude, Math.abs(longitude))
        }

    val ctafDisplay: String
        get() = when {
            latitude == 0.0 && longitude == 0.0 -> "CTAF: no location yet"
            ctafFrequency != null && nearestAirportIdent != null && nearestAirportDistanceNm != null ->
                "CTAF $ctafFrequency MHz • $nearestAirportIdent (${String.format(java.util.Locale.US, "%.1f", nearestAirportDistanceNm)} NM)"
            ctafFrequency != null && nearestAirportIdent != null ->
                "CTAF $ctafFrequency MHz • $nearestAirportIdent"
            ctafFrequency != null ->
                "CTAF $ctafFrequency MHz"
            else ->
                "CTAF 122.800 MHz (Multicom/Unicom)"
        }

    /** True when this is a real fix the assessment may use (GPS). An unknown location is never assessed. */
    val hasFix: Boolean
        get() = isGpsDerived

    companion object {
        /**
         * Before the first GPS fix. Deliberately not a real place: earlier code used a fixed city here
         * and assessed it whenever GPS failed, showing another place's airspace and weather.
         */
        fun unknown(): LocationInfo = LocationInfo(latitude = 0.0, longitude = 0.0, isGpsDerived = false)
    }
}
