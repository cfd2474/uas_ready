package com.taksolutions.uasready.domain.engine

import com.taksolutions.uasready.domain.model.AssessmentStatus

/**
 * What can be said about the cloud ceiling when no ceiling height is reported.
 *
 * Open-Meteo gives cloud cover by level but no cloud base (docs/PLATFORM_REFERENCE.md):
 * `cloud_cover_low` is "low level clouds and fog up to 3 km altitude". A ceiling is a broken or
 * overcast layer, i.e. ≥ 5/8 ≈ 50 % cover. So ≥ 50 % low cloud means a ceiling may be below the
 * flight's 500 ft clearance and cannot be ruled out; less than that means no low ceiling.
 * Unknown low cloud is never assumed clear.
 */
object CloudCeiling {

    const val CEILING_COVER_PERCENT = 50

    enum class Unreported { NO_LOW_CEILING, LOW_CLOUD_HEIGHT_UNKNOWN, NO_CLOUD_DATA }

    fun classify(lowCloudCoverPercent: Int?): Unreported = when {
        lowCloudCoverPercent == null -> Unreported.NO_CLOUD_DATA
        lowCloudCoverPercent >= CEILING_COVER_PERCENT -> Unreported.LOW_CLOUD_HEIGHT_UNKNOWN
        else -> Unreported.NO_LOW_CEILING
    }

    fun status(lowCloudCoverPercent: Int?): AssessmentStatus =
        if (classify(lowCloudCoverPercent) == Unreported.NO_LOW_CEILING) AssessmentStatus.GO else AssessmentStatus.CAUTION
}
