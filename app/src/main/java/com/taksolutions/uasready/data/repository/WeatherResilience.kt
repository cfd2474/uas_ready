package com.taksolutions.uasready.data.repository

import android.util.Log
import com.taksolutions.uasready.domain.geo.GeoMath
import com.taksolutions.uasready.domain.model.WeatherForecast
import com.taksolutions.uasready.domain.model.WeatherObservation
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Retries a failed weather fetch (e.g. a transient timeout) before giving up. */
class RetryingWeatherRepository(
    private val delegate: WeatherRepository,
    private val maxAttempts: Int = 2,
    private val delayMs: Long = 2_000,
    private val sleep: suspend (Long) -> Unit = { delay(it) }
) : WeatherRepository {

    override suspend fun getWeatherData(latitude: Double, longitude: Double): Result<Pair<WeatherObservation, WeatherForecast>> {
        var result = delegate.getWeatherData(latitude, longitude)
        var attempt = 1
        while (result.isFailure && attempt < maxAttempts) {
            Log.w(TAG, "Weather fetch failed (attempt $attempt/$maxAttempts): ${result.exceptionOrNull()?.let { "${it::class.java.simpleName}: ${it.message}" }}")
            sleep(delayMs)
            attempt++
            result = delegate.getWeatherData(latitude, longitude)
        }
        return result
    }

    private companion object { const val TAG = "WeatherRepo" }
}

/** The last weather fetched and where. */
@Serializable
data class CachedWeather(
    val latitude: Double,
    val longitude: Double,
    val observation: WeatherObservation,
    val forecast: WeatherForecast
)

interface WeatherSnapshotStore {
    fun load(): CachedWeather?
    fun save(entry: CachedWeather)
}

/** JSON in one app-private file. A corrupt or missing file is an empty cache. */
class FileWeatherSnapshotStore(private val file: File) : WeatherSnapshotStore {
    private val json = Json { ignoreUnknownKeys = true }

    override fun load(): CachedWeather? = try {
        if (file.exists()) json.decodeFromString(CachedWeather.serializer(), file.readText()) else null
    } catch (e: Exception) {
        Log.w(TAG, "Ignoring unreadable weather cache: ${e.message}")
        null
    }

    override fun save(entry: CachedWeather) {
        try {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(CachedWeather.serializer(), entry))
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not write weather cache: ${e.message}")
        }
    }

    private companion object { const val TAG = "WeatherCache" }
}

/**
 * Decorator: live first, always. When the live fetch fails, the last weather fetched within
 * [maxAgeMs] and [maxDistanceMeters] is served with `isStale = true`, so the freshness rule grades it
 * CAUTION with its real age (the observation keeps its original timestamp). Older or farther data is
 * never used: weather changes quickly and a forecast is only good for the place it was made for.
 */
class CachingWeatherRepository(
    private val delegate: WeatherRepository,
    private val store: WeatherSnapshotStore,
    private val maxAgeMs: Long = 30 * 60 * 1000L,
    private val maxDistanceMeters: Double = 5_000.0,
    private val clock: () -> Long = System::currentTimeMillis
) : WeatherRepository {

    private val lock = Any()

    override suspend fun getWeatherData(latitude: Double, longitude: Double): Result<Pair<WeatherObservation, WeatherForecast>> {
        val live = delegate.getWeatherData(latitude, longitude)
        live.getOrNull()?.let { (observation, forecast) ->
            synchronized(lock) { store.save(CachedWeather(latitude, longitude, observation.copy(isStale = false), forecast)) }
            return live
        }
        val cached = synchronized(lock) { store.load() }
            ?.takeIf { clock() - it.observation.timestampEpochMs in 0..maxAgeMs }
            ?.takeIf { GeoMath.distanceMeters(latitude, longitude, it.latitude, it.longitude) <= maxDistanceMeters }
            ?: return live
        Log.w(TAG, "Live weather failed (${live.exceptionOrNull()?.message}); using weather from ${cached.observation.timestampEpochMs}")
        return Result.success(cached.observation.copy(isStale = true) to cached.forecast)
    }

    private companion object { const val TAG = "WeatherCache" }
}
