package com.taksolutions.uasready.data.repository

import android.util.Log
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The FAA ArcGIS org-wide request quota was exceeded (see docs/PLATFORM_REFERENCE.md). */
class AirspaceQuotaExceededException(message: String) : IOException(message)

/**
 * Shared transport for FAA ArcGIS FeatureServer queries.
 *
 * Contract (docs/PLATFORM_REFERENCE.md "ArcGIS Online quota and error behaviour"): ArcGIS reports
 * query errors, including the org-wide quota, as an `error` object in an HTTP 200 body, and can
 * silently truncate results. Both are failures here, never an empty result.
 */
class ArcGisQueryClient(
    private val quotaRetryDelayMs: Long = 3_000L,
    private val timeoutMs: Int = 20_000
) {
    /** The quota is shared org-wide and refills continuously; one short retry often succeeds. */
    suspend fun <T> retryOnQuota(block: () -> T): T = try {
        block()
    } catch (e: AirspaceQuotaExceededException) {
        Log.w(TAG, "FAA quota exceeded; retrying once in $quotaRetryDelayMs ms")
        delay(quotaRetryDelayMs)
        block()
    }

    /** GET [url] and parse the body. Throws on any transport, HTTP, ArcGIS, truncation or parse failure. */
    fun fetchJson(url: String, label: String): JSONObject {
        val json = request(url, label)
        // A truncated result would silently drop restrictions; treat it as a failure.
        if (isTruncated(json)) throw IOException("$label result truncated (exceededTransferLimit)")
        return json
    }

    /**
     * All features of a query, fetched page by page. [queryUrl] must not contain `resultOffset` /
     * `resultRecordCount` and must order by a unique field (e.g. `orderByFields=OBJECTID`) so pages
     * neither overlap nor skip. Here `exceededTransferLimit` means "more pages", not truncation.
     * More than [maxPages] pages is a failure rather than a partial answer.
     */
    suspend fun fetchAllFeatures(queryUrl: String, label: String, pageSize: Int, maxPages: Int): List<JSONObject> {
        val features = mutableListOf<JSONObject>()
        for (page in 0 until maxPages) {
            val json = retryOnQuota { request("$queryUrl&resultOffset=${page * pageSize}&resultRecordCount=$pageSize", "$label (page ${page + 1})") }
            val array = json.optJSONArray("features") ?: JSONArray()
            for (i in 0 until array.length()) array.optJSONObject(i)?.let(features::add)
            if (!isTruncated(json)) return features
        }
        throw IOException("$label: more than $maxPages pages of $pageSize features")
    }

    private fun isTruncated(json: JSONObject): Boolean =
        json.optBoolean("exceededTransferLimit", false) ||
            json.optJSONObject("properties")?.optBoolean("exceededTransferLimit", false) == true

    /** GET and parse; throws on transport, HTTP, ArcGIS error or missing features. Does not judge truncation. */
    private fun request(url: String, label: String): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "UASReady-Android-App/1.0")
        }
        try {
            val code = conn.responseCode
            if (code == 429) throw AirspaceQuotaExceededException("$label: HTTP 429")
            if (code != 200) throw IOException("$label query failed: HTTP $code")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            json.optJSONObject("error")?.let { err ->
                val message = "$label query error ${err.optInt("code")}: ${err.optString("message", "unknown")}"
                if (err.optInt("code") == 429) throw AirspaceQuotaExceededException(message)
                throw IOException(message)
            }
            if (!json.has("features")) throw IOException("$label response has no features array")
            return json
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val TAG = "ArcGis"

        /** Outer rings of a GeoJSON Polygon / MultiPolygon feature as (lat, lon) lists. */
        fun outerRings(feature: JSONObject): List<List<Pair<Double, Double>>> {
            val result = mutableListOf<List<Pair<Double, Double>>>()
            val geometry = feature.optJSONObject("geometry") ?: return result
            val coords = geometry.optJSONArray("coordinates") ?: return result
            val polygons: List<JSONArray> = when (geometry.optString("type", "")) {
                "Polygon" -> listOf(coords)
                "MultiPolygon" -> (0 until coords.length()).mapNotNull { coords.optJSONArray(it) }
                else -> emptyList()
            }
            for (poly in polygons) {
                val outerRing = poly.optJSONArray(0) ?: continue
                val pts = (0 until outerRing.length()).mapNotNull { p ->
                    outerRing.optJSONArray(p)?.takeIf { it.length() >= 2 }?.let { Pair(it.optDouble(1), it.optDouble(0)) }
                }
                if (pts.size >= 3) result += pts
            }
            return result
        }
    }
}
