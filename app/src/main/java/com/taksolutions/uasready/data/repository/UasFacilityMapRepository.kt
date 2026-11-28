package com.taksolutions.uasready.data.repository

import android.util.Log
import com.taksolutions.uasready.domain.geo.GeoMath
import com.taksolutions.uasready.domain.geo.UasfmGridMath
import com.taksolutions.uasready.domain.model.UasfmCell
import com.taksolutions.uasready.domain.model.UasfmFacility
import com.taksolutions.uasready.domain.model.UasfmSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.io.File

/** FAA UAS Facility Map (LAANC grid) cells around a point. */
interface UasFacilityMapRepository {
    suspend fun getFacilityMap(latitude: Double, longitude: Double): Result<UasfmSnapshot>
}

/**
 * Live FAA lookup. Contract: docs/PLATFORM_REFERENCE.md "FAA UAS Facility Maps".
 *
 * Cells are uniform 1/120° squares whose LATITUDE/LONGITUDE is the cell centre, so geometry is not
 * downloaded: the grid is rebuilt from centres. All pages must arrive or the result is a failure.
 */
class LiveUasFacilityMapRepository(
    private val queryUrl: String = FAA_UASFM_URL,
    private val client: ArcGisQueryClient = ArcGisQueryClient(),
    private val radiusLatDeg: Double = RADIUS_LAT_DEG,
    private val pageSize: Int = PAGE_SIZE,
    private val clock: () -> Long = System::currentTimeMillis
) : UasFacilityMapRepository {

    companion object {
        private const val TAG = "UasFacilityMap"
        /** The current layer. NOT `_V5` (frozen 2022) or `_Primary`/`_Secondary` (2023). */
        const val FAA_UASFM_URL =
            "https://services6.arcgis.com/ssFJjBXIUyZDrSYZ/arcgis/rest/services/FAA_UAS_FacilityMap_Data/FeatureServer/0/query"
        /** ≈ 33 NM, matching the airspace display radius. */
        const val RADIUS_LAT_DEG = 0.55
        /** The layer's maxRecordCount. */
        const val PAGE_SIZE = 2000
        /** 10 pages = 20,000 cells; a 33 NM box held at most ~3,400 cells (KLAX) on 2026-11-28. */
        private const val MAX_PAGES = 10
        private const val MAX_FACILITIES = 5
        private val FIELDS = (listOf("CEILING", "LATITUDE", "LONGITUDE", "MAP_EFF", "ARPT_COUNT", "AIRS_COUNT") +
            (1..MAX_FACILITIES).flatMap { n -> listOf("APT${n}_FAAID", "APT${n}_ICAO", "APT${n}_NAME", "APT${n}_LAANC", "APT${n}_Enabled") } +
            (1..MAX_FACILITIES).map { n -> "AIRSPACE_$n" }).joinToString(",")
    }

    override suspend fun getFacilityMap(latitude: Double, longitude: Double): Result<UasfmSnapshot> =
        withContext(Dispatchers.IO) {
            try {
                val lonHalf = GeoMath.longitudeHalfWidthDeg(radiusLatDeg, latitude)
                val url = "$queryUrl?where=1%3D1" +
                    "&geometry=${longitude - lonHalf},${latitude - radiusLatDeg},${longitude + lonHalf},${latitude + radiusLatDeg}" +
                    "&geometryType=esriGeometryEnvelope&inSR=4326&spatialRel=esriSpatialRelIntersects" +
                    "&outFields=$FIELDS&returnGeometry=false&orderByFields=OBJECTID&f=json"
                val features = client.fetchAllFeatures(url, "FAA UAS Facility Map", pageSize, MAX_PAGES)
                val attributes = features.mapNotNull { it.optJSONObject("attributes") }
                val cells = attributes.mapNotNull(::toCell)
                val effective = attributes.asSequence().mapNotNull { text(it, "MAP_EFF") }.firstOrNull()
                Log.i(TAG, "UAS Facility Map: ${cells.size} cells, effective $effective")
                Result.success(UasfmSnapshot(latitude, longitude, radiusLatDeg, cells, effective, clock()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "UAS Facility Map unavailable: ${e.message}")
                Result.failure(e)
            }
        }

    private fun text(a: JSONObject, name: String): String? =
        if (a.isNull(name)) null else a.optString(name, "").trim().takeIf { it.isNotEmpty() && it != "null" }

    /** A feature without a numeric ceiling or centre is skipped: it cannot be placed or evaluated. */
    private fun toCell(a: JSONObject): UasfmCell? {
        if (a.isNull("CEILING") || a.isNull("LATITUDE") || a.isNull("LONGITUDE")) return null
        val lat = a.optDouble("LATITUDE")
        val lon = a.optDouble("LONGITUDE")
        if (lat.isNaN() || lon.isNaN()) return null
        val facilities = (1..MAX_FACILITIES).mapNotNull { n ->
            val faaId = text(a, "APT${n}_FAAID") ?: return@mapNotNull null
            UasfmFacility(
                faaId = faaId,
                icao = text(a, "APT${n}_ICAO").orEmpty(),
                name = text(a, "APT${n}_NAME").orEmpty(),
                laancAvailable = !a.isNull("APT${n}_LAANC") && a.optInt("APT${n}_LAANC", 0) == 1,
                laancCapabilities = text(a, "APT${n}_Enabled")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            )
        }
        return UasfmCell(
            latIndex = UasfmGridMath.indexOf(lat),
            lonIndex = UasfmGridMath.indexOf(lon),
            ceilingFt = a.optInt("CEILING"),
            facilities = facilities,
            airspaceClasses = (1..MAX_FACILITIES).mapNotNull { n -> text(a, "AIRSPACE_$n") }
        )
    }
}

/** Persistence for recently fetched UAS Facility Map snapshots. */
interface UasfmSnapshotStore {
    fun load(): List<UasfmSnapshot>
    fun save(snapshots: List<UasfmSnapshot>)
}

/** JSON in one app-private file. A corrupt or missing file is an empty cache. */
class FileUasfmSnapshotStore(private val file: File) : UasfmSnapshotStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(UasfmSnapshot.serializer())

    override fun load(): List<UasfmSnapshot> = try {
        if (file.exists()) json.decodeFromString(serializer, file.readText()) else emptyList()
    } catch (e: Exception) {
        Log.w("UasfmCache", "Ignoring unreadable UAS Facility Map cache: ${e.message}")
        emptyList()
    }

    override fun save(snapshots: List<UasfmSnapshot>) {
        try {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(serializer, snapshots))
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        } catch (e: Exception) {
            Log.w("UasfmCache", "Could not write UAS Facility Map cache: ${e.message}")
        }
    }
}

/**
 * Decorator. The FAA republishes the facility maps every 56 days, and a 33 NM area is up to ~1 MB of
 * JSON, so a snapshot fetched within [freshMs] near the same point is served without a network call
 * (the 10-minute auto-refresh would otherwise re-download it every time). When the live source fails,
 * a snapshot up to [maxAgeMs] old is served instead. Both are marked [UasfmSnapshot.isCached].
 *
 * "Near" means the point is at least [edgeMarginDeg] inside the cached box, so the map around the
 * pilot is always covered.
 */
class CachingUasFacilityMapRepository(
    private val delegate: UasFacilityMapRepository,
    private val store: UasfmSnapshotStore,
    private val freshMs: Long = 24L * 60 * 60 * 1000,
    private val maxAgeMs: Long = 56L * 24 * 60 * 60 * 1000,
    private val edgeMarginDeg: Double = 0.45,
    private val maxEntries: Int = 4,
    private val clock: () -> Long = System::currentTimeMillis
) : UasFacilityMapRepository {

    private val lock = Any()

    override suspend fun getFacilityMap(latitude: Double, longitude: Double): Result<UasfmSnapshot> {
        bestCached(latitude, longitude, freshMs)?.let { return Result.success(it.copy(isCached = true)) }

        val live = delegate.getFacilityMap(latitude, longitude)
        live.getOrNull()?.let { remember(it); return live }

        val fallback = bestCached(latitude, longitude, maxAgeMs)
        return if (fallback != null) {
            Log.w("UasfmCache", "Live UAS Facility Map failed (${live.exceptionOrNull()?.message}); using cache from ${fallback.fetchedEpochMs}")
            Result.success(fallback.copy(isCached = true))
        } else live
    }

    private fun bestCached(latitude: Double, longitude: Double, maxAge: Long): UasfmSnapshot? = synchronized(lock) {
        store.load()
            .filter { clock() - it.fetchedEpochMs in 0..maxAge && covers(it, latitude, longitude) }
            .maxByOrNull { it.fetchedEpochMs }
    }

    private fun covers(s: UasfmSnapshot, latitude: Double, longitude: Double): Boolean {
        val latInner = s.radiusLatDeg - edgeMarginDeg
        val lonInner = GeoMath.longitudeHalfWidthDeg(s.radiusLatDeg, s.centerLat) -
            GeoMath.longitudeHalfWidthDeg(edgeMarginDeg, s.centerLat)
        return latInner > 0 && kotlin.math.abs(latitude - s.centerLat) <= latInner &&
            kotlin.math.abs(longitude - s.centerLon) <= lonInner
    }

    private fun remember(snapshot: UasfmSnapshot) = synchronized(lock) {
        val kept = store.load().filter {
            clock() - it.fetchedEpochMs <= maxAgeMs && !covers(it, snapshot.centerLat, snapshot.centerLon)
        }
        store.save((listOf(snapshot.copy(isCached = false)) + kept).take(maxEntries))
    }
}
