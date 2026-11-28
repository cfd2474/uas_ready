package com.taksolutions.uasready.data.repository

import android.util.Log
import com.taksolutions.uasready.domain.geo.GeoMath
import com.taksolutions.uasready.domain.model.SecurityAirspaceSnapshot
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** A national-security snapshot and the launch point it was fetched for. */
@Serializable
data class CachedSecuritySnapshot(val latitude: Double, val longitude: Double, val snapshot: SecurityAirspaceSnapshot)

interface SecuritySnapshotStore {
    fun load(): List<CachedSecuritySnapshot>
    fun save(entries: List<CachedSecuritySnapshot>)
}

/** JSON in one app-private file. A corrupt or missing file is an empty cache. */
class FileSecuritySnapshotStore(private val file: File) : SecuritySnapshotStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(CachedSecuritySnapshot.serializer())

    override fun load(): List<CachedSecuritySnapshot> = try {
        if (file.exists()) json.decodeFromString(serializer, file.readText()) else emptyList()
    } catch (e: Exception) {
        Log.w(TAG, "Ignoring unreadable national-security cache: ${e.message}")
        emptyList()
    }

    override fun save(entries: List<CachedSecuritySnapshot>) {
        try {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(serializer, entries))
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not write national-security cache: ${e.message}")
        }
    }

    private companion object { const val TAG = "SecurityCache" }
}

/**
 * Decorator (owner decision 2026-11-28: national security gets a 24 h cache).
 *
 * Live first, always: these restrictions are added at short notice (the US–Mexico border strip
 * appeared on 2026-10-16). Only when the live layers fail (e.g. FAA org-wide quota saturation) is a
 * snapshot up to [maxAgeMs] old served, marked [SecurityAirspaceSnapshot.isCached], and only within
 * [maxDistanceNm] of the point it was fetched for: "inside" comes from a server-side point
 * intersection, so a cached answer is valid only at essentially the same launch spot.
 */
class CachingSecurityAirspaceRepository(
    private val delegate: SecurityAirspaceRepository,
    private val store: SecuritySnapshotStore,
    private val maxAgeMs: Long = 24L * 60 * 60 * 1000,
    private val maxDistanceNm: Double = 0.1,
    private val maxEntries: Int = 10,
    private val clock: () -> Long = System::currentTimeMillis
) : SecurityAirspaceRepository {

    private val lock = Any()

    override suspend fun getSecurityAirspace(latitude: Double, longitude: Double): Result<SecurityAirspaceSnapshot> {
        val live = delegate.getSecurityAirspace(latitude, longitude)
        live.getOrNull()?.let { remember(latitude, longitude, it); return live }

        val cached = synchronized(lock) {
            store.load()
                .filter { clock() - it.snapshot.fetchedEpochMs in 0..maxAgeMs && distanceNm(latitude, longitude, it) <= maxDistanceNm }
                .maxByOrNull { it.snapshot.fetchedEpochMs }
        }
        return if (cached != null) {
            Log.w("SecurityCache", "Live national-security layers failed (${live.exceptionOrNull()?.message}); using check from ${cached.snapshot.fetchedEpochMs}")
            Result.success(cached.snapshot.copy(isCached = true))
        } else live
    }

    private fun remember(latitude: Double, longitude: Double, snapshot: SecurityAirspaceSnapshot) = synchronized(lock) {
        val kept = store.load().filter {
            clock() - it.snapshot.fetchedEpochMs <= maxAgeMs && distanceNm(latitude, longitude, it) > maxDistanceNm
        }
        store.save((listOf(CachedSecuritySnapshot(latitude, longitude, snapshot.copy(isCached = false))) + kept).take(maxEntries))
    }

    private fun distanceNm(latitude: Double, longitude: Double, e: CachedSecuritySnapshot) =
        GeoMath.distanceMeters(latitude, longitude, e.latitude, e.longitude) / 1852.0
}
