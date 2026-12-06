// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.repository

import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.data.model.*
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Live answers count as current for a minute (unchanged since build 1.0). */
const val OVERVIEW_LIVE_MILLIS = 60_000L
/**
 * Build 158: how long the connections of an earlier answer may stand in while the overview asks again
 * (the same limit as a saved search). They are never a reason to skip a request.
 */
const val OVERVIEW_STANDIN_MILLIS = JOURNEY_CACHE_TTL
/** A GPS start within this distance counts as the same start for a stand-in (as for a saved search). */
const val OVERVIEW_STANDIN_ORIGIN_METERS = JOURNEY_CACHE_ORIGIN_METERS
/**
 * Build 163: the upcoming connections of an earlier answer stand in for up to three hours, so a row whose connection
 * has left shows the next one at once. They are never a reason to skip a request.
 */
const val OVERVIEW_AHEAD_MILLIS = 3 * 60 * 60_000L
/** Build 163: an answer with fewer upcoming connections than this is continued once with its next page. */
const val OVERVIEW_AHEAD_TRIPS = 3
private const val OVERVIEW_SAVED_KEYS = 24
private const val OVERVIEW_SAVED_TRIPS = 8
private const val OVERVIEW_FILE_LIMIT = 2L * 1024 * 1024

/** Everything that shapes an overview request apart from its time. */
@Serializable
internal data class OverviewCacheKey(
    val origin: Location,
    val target: Location,
    val products: Set<LineType>,
    val timetable: String,
    val buffer: Float,
    val preferences: OverviewRoutingPreferences,
    val walkingSpeed: WalkingSpeed,
    val ignoreWalking: Boolean,
    val transportFilter: Set<FavoriteTransport>?,
    /** Forced via points of the network plan; a via request never shares the direct cache. */
    val waypoints: List<String>,
    val dwell: Map<String, Float>,
)

// Keep alternatives, not only yesterday's winner: every cache hit rechecks the new time floor.
@Serializable
internal data class OverviewCachedTrips(val key: OverviewCacheKey, val trips: List<Trip>, val capturedAt: Long,
    /** Read back from the device after a restart: shown only as a stand-in until a live answer confirms it. */
    @kotlinx.serialization.Transient val restored: Boolean = false)

/** A connection the overview can show at once while it asks again (Build 158). */
data class OverviewStandIn(val trip: Trip, val capturedAt: Long, val restored: Boolean)

/** One row of the last overview, kept on the device for the next start of the app (Build 158). */
@Serializable
data class OverviewSavedRow(val favoriteId: String, val query: JourneyQuery, val trip: Trip,
    val network: OverviewSavedNetwork? = null)

@Serializable
data class OverviewSavedNetwork(val anchorId: String, val targetId: String, val firstEdgeIds: Set<String>,
    val candidates: List<OverviewSavedCandidate>, val shownKey: String? = null, val anchorIcon: FavoriteIcon? = null,
    val directEdgeId: String? = null)

@Serializable
data class OverviewSavedCandidate(val viaNodeIds: List<String>, val query: JourneyQuery)

/**
 * The last shown overview. [routing] identifies the settings it was made with, [start] the place it
 * started from; [deviceStart] marks a start measured by the device (only shown again when the device
 * is still near it).
 */
@Serializable
data class OverviewSnapshot(val routing: String, val savedAt: Long, val start: Location?, val deviceStart: Boolean,
    val anchorId: String?, val rows: List<OverviewSavedRow>)

@Serializable
private data class OverviewFile(val entries: List<OverviewCachedTrips> = emptyList(), val snapshot: OverviewSnapshot? = null)

/** Bounded overview lookup, independent of the three-hour results paginator. */
class OverviewRepository(
    private val provider: (AppSettings) -> TransitRepository,
    /** Build 158: private cache file; null keeps everything in memory (tests). */
    private val file: File? = null,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val cache = object : LinkedHashMap<OverviewCacheKey, OverviewCachedTrips>(64, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<OverviewCacheKey, OverviewCachedTrips>?) = size > 64
    }
    private val mutex = Mutex()
    private val requests = Semaphore(3)
    private var snapshot: OverviewSnapshot? = null
    private val io = Mutex()
    private var restored = file == null
    private val writes = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var writer: Job? = null
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun key(query: JourneyQuery, settings: AppSettings) = OverviewCacheKey(query.origin, query.destination, query.products,
        TimetableProfile.identity(settings), settings.overview.bufferMinutes, settings.overview.routingPreferences, settings.walkingSpeed,
        settings.ignoreWalking, query.transportFilter, query.waypoints.map(::waypointIdentity), query.waypointDwellMinutes)

    /** Reads the saved answers once per process (no network, no position). */
    suspend fun restore() {
        if (restored) return
        io.withLock {
            if (restored) return@withLock
            val saved = withContext(Dispatchers.IO) {
                try {
                    if (file?.isFile == true && file.length() <= OVERVIEW_FILE_LIMIT) json.decodeFromString(OverviewFile.serializer(), file.readText())
                    else null
                } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            }
            val time = now()
            mutex.withLock {
                saved?.entries.orEmpty().filter { time - it.capturedAt in 0 until OVERVIEW_AHEAD_MILLIS }
                    .sortedBy { it.capturedAt }
                    .forEach { entry -> if (entry.key !in cache) cache[entry.key] = entry.copy(restored = true) }
                if (snapshot == null) snapshot = saved?.snapshot?.takeIf { time - it.savedAt in 0 until OVERVIEW_STANDIN_MILLIS }
            }
            restored = true
        }
    }

    /** The last shown overview if it is younger than [OVERVIEW_STANDIN_MILLIS]. */
    suspend fun savedOverview(): OverviewSnapshot? {
        restore()
        return mutex.withLock { snapshot?.takeIf { now() - it.savedAt in 0 until OVERVIEW_STANDIN_MILLIS } }
    }

    suspend fun saveOverview(value: OverviewSnapshot?) {
        mutex.withLock { snapshot = value }
        persist()
    }

    /** Forgets every saved answer and the last overview (memory and file). */
    suspend fun clear() {
        mutex.withLock { cache.clear(); snapshot = null }
        writer?.cancel()
        io.withLock { withContext(Dispatchers.IO) { runCatching { file?.delete() } } }
    }

    /**
     * Build 158: the best connection of an earlier answer for the same request (stale-while-revalidate; since build
     * 163 from answers up to [OVERVIEW_AHEAD_MILLIS] old).
     * No request is made. The time floor of [query] and [accept] apply as for a live answer; a start
     * measured by the device may have moved up to [OVERVIEW_STANDIN_ORIGIN_METERS].
     */
    suspend fun standIn(query: JourneyQuery, settings: AppSettings, accept: (Trip) -> Boolean = { true }): OverviewStandIn? {
        if (query.timeMode != TimeMode.DEPARTURE || query.products.isEmpty()) return null
        restore()
        val wanted = key(query, settings)
        val time = now()
        val candidates = mutex.withLock {
            cache.values.filter { time - it.capturedAt in 0 until OVERVIEW_AHEAD_MILLIS && sameRequest(it.key, wanted) }
                .sortedByDescending { it.capturedAt }
        }
        val preferences = settings.overview.routingPreferences
        for (entry in candidates) {
            val trip = SmartRouteSelector.select(entry.trips.filter(accept), query.withWalking(settings), preferences) ?: continue
            return OverviewStandIn(trip, entry.capturedAt, entry.restored)
        }
        return null
    }

    /** [accept] drops options the person cannot reach (network plan start up to 500 m away). */
    suspend fun next(query: JourneyQuery, settings: AppSettings, force: Boolean = false, accept: (Trip) -> Boolean = { true }): Trip? {
        require(query.timeMode == TimeMode.DEPARTURE)
        require(query.products.isNotEmpty()) { tr("Bitte mindestens ein Verkehrsmittel auswählen.") }
        val preferences = settings.overview.routingPreferences
        val key = key(query, settings)
        if (!force) {
            // Only a live answer of this process: an answer read back from the device is a stand-in, not a reason to skip.
            val cached = mutex.withLock { cache[key] }
                ?.takeIf { !it.restored && now() - it.capturedAt in 0 until OVERVIEW_LIVE_MILLIS }
            if (cached != null) SmartRouteSelector.select(cached.trips.filter(accept), query.withWalking(settings), preferences)?.let { return it }
        }
        return requests.withPermit {
            val engine = provider(settings)
            val request = TimetableProfile.requestTime(query, settings)
            val candidates = LinkedHashMap<String, Trip>()
            var cursor: String? = null
            val visited = mutableSetOf<String?>()
            suspend fun result(): Trip? {
                currentCoroutineContext().ensureActive()
                val trips = candidates.values.toList()
                val chosen = SmartRouteSelector.select(trips.filter(accept), query.withWalking(settings), preferences)
                if (chosen != null) { mutex.withLock { cache[key] = OverviewCachedTrips(key, trips, now()) }; persist() }
                return chosen
            }
            // Maximum two native pages, even when every preference is enabled.
            repeat(2) {
                currentCoroutineContext().ensureActive()
                if (!visited.add(cursor)) return@withPermit result()
                val page = try { if (force) kotlinx.coroutines.withContext(FreshTransitResponse) { engine.journeyPage(request, cursor) }
                    else engine.journeyPage(request, cursor) }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    // An optional second-page outage cannot erase a valid first-page trip.
                    return@withPermit result() ?: throw e
                }
                page.shown.take(256).forEach { candidates[it.id] = it }
                val best = SmartRouteSelector.select(candidates.values.toList().filter(accept), query.withWalking(settings), preferences)
                // Build 163: a short answer is continued once, so later connections can follow without another request.
                val ahead = candidates.values.count { it.startTime >= query.time && !it.cancelled }
                if (best != null && !preferences.enabled && ahead >= OVERVIEW_AHEAD_TRIPS) return@withPermit result()
                val next = page.nextCursor
                if (next.isNullOrBlank() || next in visited) return@withPermit result()
                cursor = next
            }
            result()
        }
    }

    /** Writes the young answers (upcoming trips only) and the last overview a second after the last change. */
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
            OverviewFile(
                cache.values.filter { time - it.capturedAt in 0 until OVERVIEW_AHEAD_MILLIS }
                    .sortedByDescending { it.capturedAt }.take(OVERVIEW_SAVED_KEYS)
                    .mapNotNull { entry ->
                        val upcoming = entry.trips.filter { it.endTime >= time }.sortedBy { it.startTime }.take(OVERVIEW_SAVED_TRIPS)
                        if (upcoming.isEmpty()) null else entry.copy(trips = upcoming)
                    },
                snapshot?.takeIf { time - it.savedAt in 0 until OVERVIEW_STANDIN_MILLIS },
            )
        }
        io.withLock {
            withContext(Dispatchers.IO) {
                try {
                    var saved = content
                    var text = json.encodeToString(OverviewFile.serializer(), saved)
                    while (text.length > OVERVIEW_FILE_LIMIT / 2 && saved.entries.isNotEmpty()) {
                        saved = saved.copy(entries = saved.entries.dropLast(1))
                        text = json.encodeToString(OverviewFile.serializer(), saved)
                    }
                    target.parentFile?.mkdirs()
                    val temp = File(target.parentFile, target.name + ".tmp")
                    temp.writeText(text)
                    try { Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) }
                    catch (_: java.nio.file.AtomicMoveNotSupportedException) { Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING) }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { /* A cache failure never blocks the overview. */ }
            }
        }
    }
}

/** Same request apart from small moves of a measured start (stops and chosen places must match exactly). */
internal fun sameRequest(saved: OverviewCacheKey, wanted: OverviewCacheKey): Boolean =
    saved == wanted || (saved.copy(origin = wanted.origin) == wanted && sameOverviewStart(saved.origin, wanted.origin))

/** Two starts of the overview count as one: equal, or two measured points at most 200 m apart. */
fun sameOverviewStart(a: Location, b: Location): Boolean {
    if (a == b) return true
    if (a.kind == LocationKind.STOP || b.kind == LocationKind.STOP || !a.id.isNullOrBlank() || !b.id.isNullOrBlank()) return false
    if (!a.hasCoordinates || !b.hasCoordinates) return false
    return (distanceMeters(a, b) ?: Double.MAX_VALUE) <= OVERVIEW_STANDIN_ORIGIN_METERS
}

/** The same row request at another time, possibly from a start that moved a little. */
fun sameOverviewRequest(a: JourneyQuery, b: JourneyQuery): Boolean =
    a.copy(time = 0, origin = b.origin) == b.copy(time = 0) && sameOverviewStart(a.origin, b.origin)
