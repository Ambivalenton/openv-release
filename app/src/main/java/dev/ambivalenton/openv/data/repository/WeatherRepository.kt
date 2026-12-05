// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
// Modified for the Öpen-V 1.0 FOSS release (2026-10-27).

package dev.ambivalenton.openv.data.repository

import dev.ambivalenton.openv.data.model.ArrivalWeather
import dev.ambivalenton.openv.data.model.Location
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlin.math.round

fun interface ArrivalWeatherSource {
    suspend fun atArrival(destination: Location, arrival: Long): ArrivalWeather?
}

/** A forecast younger than this is used as it is. */
const val WEATHER_FRESH_MILLIS = 30 * 60_000L
/**
 * Build 158: an older forecast (also one read back from the device after a restart) is still shown
 * for up to three hours, while a new one is asked for in the background – only when weather is
 * actually needed, never on a timer.
 */
const val WEATHER_STALE_MILLIS = 3 * 60 * 60_000L
private const val WEATHER_FAILURE_PAUSE = 120_000L
private const val WEATHER_SAVED_PLACES = 24
/** Saved forecasts keep the hours from one hour ago to three days ahead. */
private const val WEATHER_SAVED_HOURS_AHEAD = 72

@Serializable
private data class SavedForecast(val key: String, val fetchedAt: Long, val data: JsonElement)

/** Bounded, per-coordinate cache. No device position or place names are sent to Open-Meteo. */
class WeatherRepository(
    private val network: NetworkClient,
    private val base: HttpUrl = "https://api.open-meteo.com/v1/forecast".toHttpUrl(),
    private val now: () -> Long = System::currentTimeMillis,
    /** Build 158: private cache file for the forecasts; null keeps them in memory only. */
    private val file: File? = null,
) : ArrivalWeatherSource {
    private data class Cached(val data: JsonElement?, val fetchedAt: Long, val retryAfter: Long = 0)
    private val cache = LinkedHashMap<String, Cached>(48, .75f, true)
    private val locks = List(16) { Mutex() }
    private val slots = Semaphore(3)
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshing = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val io = Mutex()
    @Volatile private var restored = file == null
    private var writer: Job? = null
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun atArrival(destination: Location, arrival: Long): ArrivalWeather? {
        val timestamp = now()
        if (!destination.hasCoordinates || arrival !in timestamp - 3_600_000..timestamp + 15 * 86_400_000L)
            return null
        restore()
        val lat = round(destination.latitude!! * 1000) / 1000
        val lon = round(destination.longitude!! * 1000) / 1000
        val key = "$lat:$lon"
        return locks[Math.floorMod(key.hashCode(), locks.size)].withLock {
            val cached = synchronized(cache) { cache[key] }
            val age = cached?.let { now() - it.fetchedAt } ?: Long.MAX_VALUE
            val data = when {
                cached?.data != null && age in 0 until WEATHER_FRESH_MILLIS -> cached.data
                // Stale-while-revalidate: the saved forecast now, a new one for the next look.
                cached?.data != null && age in 0 until WEATHER_STALE_MILLIS -> {
                    if (now() >= cached.retryAfter && refreshing.add(key)) background.launch {
                        try { fetch(key, lat, lon, cached) } finally { refreshing.remove(key) }
                    }
                    cached.data
                }
                cached != null && cached.data == null && now() < cached.retryAfter -> null
                else -> fetch(key, lat, lon, cached?.takeIf { it.data != null && age in 0 until WEATHER_STALE_MILLIS })
            }
            data?.let { parseArrivalWeather(it, arrival) }
        }
    }

    /** One request; a failure keeps an older forecast (if any) and pauses the next attempt for two minutes. */
    private suspend fun fetch(key: String, lat: Double, lon: Double, fallback: Cached?): JsonElement? {
        val response = try {
            slots.withPermit {
                network.get(base.newBuilder()
                    .addQueryParameter("latitude", lat.toString())
                    .addQueryParameter("longitude", lon.toString())
                    .addQueryParameter("hourly", "temperature_2m,apparent_temperature,weather_code,precipitation_probability,precipitation,wind_speed_10m,is_day")
                    .addQueryParameter("timezone", "auto")
                    .addQueryParameter("timeformat", "unixtime")
                    .addQueryParameter("forecast_days", "16")
                    .addQueryParameter("temperature_unit", "celsius")
                    .addQueryParameter("wind_speed_unit", "kmh")
                    .build())
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
        synchronized(cache) {
            cache[key] = if (response != null) Cached(response, now())
                else fallback?.copy(retryAfter = now() + WEATHER_FAILURE_PAUSE) ?: Cached(null, now(), now() + WEATHER_FAILURE_PAUSE)
            while (cache.size > 48) cache.remove(cache.keys.first())
        }
        if (response != null) persist()
        return response ?: fallback?.data
    }

    /** Forgets every forecast in memory and on the device. */
    suspend fun clear() {
        restore()
        synchronized(cache) { cache.clear() }
        synchronized(this) { writer?.cancel(); writer = null }
        io.withLock { withContext(Dispatchers.IO) { runCatching { file?.delete() } } }
    }

    /** Reads the saved forecasts once per process. */
    private suspend fun restore() {
        if (restored) return
        io.withLock {
            if (restored) return@withLock
            val saved = withContext(Dispatchers.IO) {
                try {
                    if (file?.isFile == true && file.length() <= 2L * 1024 * 1024)
                        json.decodeFromString(ListSerializer(SavedForecast.serializer()), file.readText())
                    else emptyList()
                } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
            }
            val time = now()
            synchronized(cache) {
                saved.filter { time - it.fetchedAt in 0 until WEATHER_STALE_MILLIS }.sortedBy { it.fetchedAt }
                    .forEach { if (it.key !in cache) cache[it.key] = Cached(it.data, it.fetchedAt) }
            }
            restored = true
        }
    }

    private fun persist() {
        if (file == null) return
        synchronized(this) {
            writer?.cancel()
            writer = background.launch { delay(1_000); flush() }
        }
    }

    private suspend fun flush() {
        val target = file ?: return
        val time = now()
        val saved = synchronized(cache) {
            cache.entries.mapNotNull { (key, value) ->
                value.data?.takeIf { time - value.fetchedAt in 0 until WEATHER_STALE_MILLIS }?.let { SavedForecast(key, value.fetchedAt, it) }
            }
        }.sortedByDescending { it.fetchedAt }.take(WEATHER_SAVED_PLACES)
            .map { it.copy(data = trimmedForecast(it.data, time / 1000 - 3_600, time / 1000 + WEATHER_SAVED_HOURS_AHEAD * 3_600L)) }
        io.withLock {
            withContext(Dispatchers.IO) {
                try {
                    target.parentFile?.mkdirs()
                    val temp = File(target.parentFile, target.name + ".tmp")
                    temp.writeText(json.encodeToString(ListSerializer(SavedForecast.serializer()), saved))
                    try { Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) }
                    catch (_: java.nio.file.AtomicMoveNotSupportedException) { Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING) }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { /* Weather is optional. */ }
            }
        }
    }
}

/** Keeps the hourly cells between [fromSeconds] and [untilSeconds] (Unix time); everything else stays as it is. */
internal fun trimmedForecast(root: JsonElement, fromSeconds: Long, untilSeconds: Long): JsonElement {
    val obj = root as? JsonObject ?: return root
    val hourly = obj["hourly"] as? JsonObject ?: return root
    val times = (hourly["time"] as? JsonArray) ?: return root
    val keep = times.indices.filter { i -> times[i].text()?.toLongOrNull()?.let { it in fromSeconds..untilSeconds } == true }
    if (keep.size == times.size) return root
    val trimmed = JsonObject(hourly.mapValues { (_, value) ->
        val cells = value as? JsonArray
        if (cells != null && cells.size == times.size) JsonArray(keep.map { cells[it] }) else value
    })
    return JsonObject(obj + ("hourly" to trimmed))
}

/** Missing/out-of-range hourly cells never become made-up sunshine or a 0 °C forecast. */
internal fun parseArrivalWeather(root: JsonElement, arrival: Long): ArrivalWeather? {
    val hourly = root.field("hourly") ?: return null
    val times = hourly.field("time").elements()
    val index = times.indexOfLast { value ->
        value.text()?.toLongOrNull()?.let { it <= arrival / 1000 } == true
    }
    if (index < 0) return null
    val hour = times[index].text()?.toLongOrNull()?.times(1000) ?: return null
    if (arrival - hour !in 0..3_599_999) return null
    fun cell(name: String) = hourly.field(name).elements().getOrNull(index).text()?.toDoubleOrNull()?.takeIf { it.isFinite() }
    val temperature = cell("temperature_2m")?.takeIf { it in -100.0..70.0 } ?: return null
    val code = cell("weather_code")?.takeIf { it % 1.0 == 0.0 }?.toInt() ?: return null
    if (code !in setOf(0, 1, 2, 3, 45, 48, 51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 71, 73, 75, 77, 80, 81, 82, 85, 86, 95, 96, 99)) return null
    return ArrivalWeather(
        hour, temperature,
        cell("apparent_temperature")?.takeIf { it in -120.0..90.0 } ?: temperature,
        code,
        cell("precipitation_probability")?.takeIf { it in 0.0..100.0 }?.toInt(),
        cell("precipitation")?.takeIf { it >= 0 },
        cell("wind_speed_10m")?.takeIf { it >= 0 },
        cell("is_day") == 1.0,
        root.text("timezone") ?: "UTC",
    )
}
