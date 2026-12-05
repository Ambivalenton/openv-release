// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.repository

import dev.ambivalenton.openv.data.model.*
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
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Build 159: loaded departures of a stop stay on the device for at most a day. */
const val DEPARTURE_MEMORY_MILLIS = 24L * 60 * 60_000
/** Stops and rows per stop the memory keeps (the oldest stop goes first). */
const val DEPARTURE_MEMORY_STOPS = 16
const val DEPARTURE_MEMORY_ROWS = 40
/**
 * A prognosis older than this is no longer shown as one: the row returns to its planned time until a
 * new answer reports the delay again (a cancellation stays visible, it is the safer mistake).
 */
const val DEPARTURE_FORECAST_MILLIS = 20L * 60_000
/** A remembered answer younger than this is current enough: no new request (unchanged board rule of one minute). */
const val DEPARTURE_FRESH_MILLIS = 60_000L
private const val DEPARTURE_MEMORY_FILE_LIMIT = 1L * 1024 * 1024

/** One stop's last loaded rows and when they arrived. */
@Serializable
data class RememberedDepartures(val stop: Location, val departures: List<Departure>, val fetchedAt: Long)

@Serializable
internal data class DepartureMemoryFile(val boards: List<RememberedDepartures> = emptyList())

/**
 * Build 159 · "Abfahrten merken": the departures already loaded for a stop, kept up to 24 hours on the
 * device, so a board appears at once (switching between stops, the nearest stop and back) and a new
 * answer only has to bring what changed – delays, cancellations, platforms. It never asks the
 * timetable service by itself; every request is still made by the visible board.
 */
class DepartureMemory(
    /** Private file; null keeps the rows in memory only (tests). */
    private val file: File? = null,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val boards = LinkedHashMap<String, RememberedDepartures>()
    private val mutex = Mutex()
    private val io = Mutex()
    private var restored = file == null
    private val writes = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var writer: Job? = null
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private suspend fun restore() {
        if (restored) return
        io.withLock {
            if (restored) return@withLock
            val saved = withContext(Dispatchers.IO) {
                try {
                    if (file?.isFile == true && file.length() <= DEPARTURE_MEMORY_FILE_LIMIT)
                        json.decodeFromString(DepartureMemoryFile.serializer(), file.readText())
                    else null
                } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            }
            mutex.withLock {
                saved?.boards.orEmpty().sortedBy { it.fetchedAt }.forEach { entry ->
                    val key = boardLocationKey(entry.stop)
                    if (key !in boards) boards[key] = entry
                }
            }
            restored = true
        }
    }

    /** The rows of [stop] that are still ahead, aged by [rememberedRows]; null when nothing young enough is known. */
    suspend fun recall(stop: Location): RememberedDepartures? {
        restore()
        val time = now()
        return mutex.withLock { boards[boardLocationKey(stop)] }?.let { rememberedRows(it, time) }
    }

    /**
     * The remembered stop that stands for the place [point] (the nearest stop found in the shipped
     * catalogue): same name within 150 m, or any stop within 40 m. Spares the request that only
     * translates a place into the timetable service's stop.
     */
    suspend fun near(point: Location, name: String? = null): RememberedDepartures? {
        restore()
        val time = now()
        val wanted = name?.let(::stopNameKey)
        return mutex.withLock { boards.values.toList() }
            .filter { time - it.fetchedAt in 0 until DEPARTURE_MEMORY_MILLIS && it.stop.hasCoordinates }
            .mapNotNull { entry -> distanceMeters(point, entry.stop)?.let { entry to it } }
            .filter { (entry, meters) ->
                meters <= 40.0 || meters <= 150.0 && wanted != null && sameStopName(wanted, stopNameKey(entry.stop.name))
            }
            .minByOrNull { it.second }?.first?.let { rememberedRows(it, time) }
    }

    /** Keeps the rows of one answer (without attached journeys) and drops what is older than a day. */
    suspend fun remember(stop: Location, departures: List<Departure>, fetchedAt: Long = now()) {
        restore()
        val rows = departures.filter { it.time >= fetchedAt - 60_000 }.sortedBy { it.time }.distinctBy { it.id }
            .take(DEPARTURE_MEMORY_ROWS).map { it.copy(journey = null, journeyQuery = null) }
        mutex.withLock {
            val key = boardLocationKey(stop)
            boards.remove(key)
            if (rows.isNotEmpty()) boards[key] = RememberedDepartures(stop, rows, fetchedAt)
            boards.entries.removeAll { fetchedAt - it.value.fetchedAt !in 0 until DEPARTURE_MEMORY_MILLIS }
            while (boards.size > DEPARTURE_MEMORY_STOPS) boards.remove(boards.keys.first())
        }
        persist()
    }

    /** Forgets every remembered departure (memory and file). */
    suspend fun clear() {
        mutex.withLock { boards.clear() }
        synchronized(this) { writer?.cancel() }
        io.withLock { withContext(Dispatchers.IO) { runCatching { file?.delete() } } }
    }

    internal suspend fun count(): Int { restore(); return mutex.withLock { boards.size } }

    private fun persist() {
        if (file == null) return
        synchronized(this) {
            writer?.cancel()
            writer = writes.launch { delay(1_000); flush() }
        }
    }

    internal suspend fun flush() {
        val target = file ?: return
        val time = now()
        val content = mutex.withLock {
            DepartureMemoryFile(boards.values.filter { time - it.fetchedAt in 0 until DEPARTURE_MEMORY_MILLIS }
                .map { it.copy(departures = it.departures.filter { row -> row.time >= time - 60_000 }) }
                .filter { it.departures.isNotEmpty() })
        }
        io.withLock {
            withContext(Dispatchers.IO) {
                try {
                    var saved = content
                    var text = json.encodeToString(DepartureMemoryFile.serializer(), saved)
                    // The newest stops are at the end; the oldest give way first.
                    while (text.length > DEPARTURE_MEMORY_FILE_LIMIT / 2 && saved.boards.isNotEmpty()) {
                        saved = saved.copy(boards = saved.boards.drop(1))
                        text = json.encodeToString(DepartureMemoryFile.serializer(), saved)
                    }
                    target.parentFile?.mkdirs()
                    val temp = File(target.parentFile, target.name + ".tmp")
                    temp.writeText(text)
                    try { Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) }
                    catch (_: java.nio.file.AtomicMoveNotSupportedException) { Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING) }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { /* A memory failure never blocks a board. */ }
            }
        }
    }
}

/**
 * What a remembered answer may still say at [now] (pure, unit-tested): only rows still ahead; a
 * prognosis older than [DEPARTURE_FORECAST_MILLIS] falls back to the planned time ("Soll-Fahrplan") and
 * its delay becomes unknown again – an old delay is no current information.
 */
fun rememberedRows(entry: RememberedDepartures, now: Long): RememberedDepartures? {
    if (now - entry.fetchedAt !in 0 until DEPARTURE_MEMORY_MILLIS) return null
    val aged = now - entry.fetchedAt >= DEPARTURE_FORECAST_MILLIS
    val rows = entry.departures
        .map { row -> if (aged && !row.delay.cancelled) row.copy(time = row.plannedTime, delay = DelayInfo()) else row }
        .filter { it.time >= now - 60_000 }
        .sortedBy { it.time }
    return if (rows.isEmpty()) null else entry.copy(departures = rows)
}

/**
 * A new answer replaces only what changed (pure, unit-tested): a row that is the same service as a
 * shown one keeps the shown identity, so the board turns only the cells of a changed time, delay or
 * platform and leaves everything else standing.
 */
fun settleDepartures(shown: List<Departure>, live: List<Departure>): List<Departure> {
    if (shown.isEmpty()) return live
    val used = HashSet<String>()
    return live.map { row ->
        val earlier = shown.firstOrNull { it.id == row.id && it.id !in used }
            ?: shown.firstOrNull { it.id !in used && sameDepartureService(it, row) && stopNameKey(it.destination) == stopNameKey(row.destination) }
        if (earlier == null) row else {
            used += earlier.id
            if (live.any { it !== row && it.id == earlier.id }) row else row.copy(id = earlier.id)
        }
    }.distinctBy { it.id }
}

internal fun stopNameKey(name: String): String =
    name.lowercase().replace("ß", "ss").replace("ä", "a").replace("ö", "o").replace("ü", "u").filter { it.isLetterOrDigit() }

private fun sameStopName(a: String, b: String) = a.isNotEmpty() && b.isNotEmpty() && (a == b || a.contains(b) || b.contains(a))
