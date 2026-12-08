// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
// Modified for the Öpen-V 1.0 FOSS release (2026-10-27).

package dev.ambivalenton.openv.data.repository

import dev.ambivalenton.openv.localization.tr

import dev.ambivalenton.openv.data.model.*
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

fun boardLocationKey(place: Location): String =
    if (!place.id.isNullOrBlank()) "${place.provider}:${place.id}"
    else "${place.latitude}:${place.longitude}:${place.name}"

/** Independent of favorite visibility: a hidden place still participates in station selection. */
fun boardCandidates(state: StoredState): List<Location> =
    boardPlaces(state).filterNot { boardLocationKey(it) in state.boardDisabledKeys }

internal fun boardConfigurationKey(state: StoredState): String {
    val settings = state.settings
    val input =
        "${settings.originMode}|${settings.manualOrigin}|${TimetableProfile.identity(settings)}|${settings.includeLongDistance}|${settings.walkingSpeed}|${settings.ignoreWalking}|${settings.board.products.sortedBy { it.name }}|${settings.board.selectedStop}|" +
            "${activeBoardSelection(state)}|"+boardCandidates(state).joinToString {
                "${boardLocationKey(it)}:${it.latitude}:${it.longitude}"
            }
    return MessageDigest.getInstance("SHA-256").digest(input.toByteArray()).joinToString("") {
        "%02x".format(it)
    }
}

/**
 * What a new position can change on the board: the nearest saved place in automatic mode. The board
 * shows departures only; favourites and the network plan never influence it. A GPS update that keeps this choice must neither cancel nor
 * discard a board request; otherwise frequent fixes (an active journey) never let a slower
 * automatic request finish, while a manually chosen stop still loads.
 */
fun boardChoiceSignature(state: StoredState, now: Long = System.currentTimeMillis()): String {
    val fixed = activeBoardSelection(state)
    // A fix that arrived after the request started is judged at its own time, not as "future".
    val at = maxOf(now, state.presence?.capturedAt ?: now)
    val position = fixed ?: boardPosition(state, at)
    val place = fixed ?: position?.let { from ->
        boardCandidates(state).filter { it.hasCoordinates }.minWithOrNull(
            compareBy<Location> { distanceMeters(from, it) ?: Double.MAX_VALUE }.thenBy(::boardLocationKey))
    }
    return "${place?.let(::boardLocationKey)}|${position != null}"
}

/** Position for "nächstgelegene Haltestelle": the app's start position, else the last known device
 * position even if it is older or coarse (approximate location). The nearest list member of a
 * rough position is still the best answer; the board labels an older position as outdated. */
internal fun boardPosition(state: StoredState, now: Long): Location? =
    state.routingPosition(now) ?: state.routingPresence(now)?.location?.takeIf { it.hasCoordinates }

/**
 * Build 174 · "Nur erreichbare Abfahrten" (off by default): the earliest departure time at [stop] the person can still
 * reach on foot from a current position (at most 15 minutes old), or null – setting off, walking times ignored, no
 * current position, or within the 200-metre station tolerance, where an inaccurate fix must not hide anything. Without
 * this setting the board shows every departure; the position never removes a row.
 */
fun boardReachableFrom(state: StoredState, stop: Location?, now: Long): Long? {
    val settings = state.settings
    if (!settings.board.reachableOnly || settings.ignoreWalking || stop == null || !stop.hasCoordinates) return null
    val here = state.routingPresence(now)?.takeIf { now - it.capturedAt in 0..BOARD_REACH_FIX_MILLIS }?.location
        ?.takeIf { it.hasCoordinates } ?: return null
    val meters = distanceMeters(here, stop) ?: return null
    if (meters <= BOARD_REACH_TOLERANCE_METERS) return null
    return now + kotlin.math.ceil(meters / settings.walkingSpeed.metersPerSecond * 1000).toLong()
}

internal const val BOARD_REACH_FIX_MILLIS = 15 * 60_000L
internal const val BOARD_REACH_TOLERANCE_METERS = 200.0

internal fun nearestBoardStop(origin: Location, stops: List<Location>): Location? =
    stops
        .filter { it.kind == LocationKind.STOP && it.hasCoordinates && !it.id.isNullOrBlank() }
        .minWithOrNull(
            compareBy<Location> { distanceMeters(origin, it) ?: Double.MAX_VALUE }
                .thenBy(::boardLocationKey)
        )

/**
 * Resolve all configured places, then choose the physically closest station, never an arbitrary API
 * result.
 */
internal suspend fun resolveBoardStops(
    candidates: List<Location>,
    provider: TransitRepository,
): List<Location> = coroutineScope {
    val slots = Semaphore(3)
    candidates
        .map { candidate ->
            async {
                slots.withPermit {
                    try {
                        // A station ID from a different provider must be resolved through the
                        // selected service.
                        val belongs =
                            candidate.provider == provider.name ||
                                (provider.name.startsWith("VRR") && candidate.provider == "VRR") ||
                                (provider.name.startsWith("VBB") && candidate.provider == "VBB")
                        val stop =
                            if (candidate.kind == LocationKind.STOP && belongs) candidate
                            else if (candidate.hasCoordinates)
                                provider
                                    .nearby(candidate.latitude!!, candidate.longitude!!, 2500)
                                    .filter { it.hasCoordinates }
                                    .minByOrNull {
                                        distanceMeters(candidate, it) ?: Double.MAX_VALUE
                                    }
                            else
                                provider.locations(candidate.name).firstOrNull {
                                    it.kind == LocationKind.STOP && it.hasCoordinates
                                }
                        if (stop?.hasCoordinates == true) stop
                        else
                            stop?.let { missing ->
                                provider.locations(missing.name).firstOrNull {
                                    it.kind == LocationKind.STOP &&
                                        it.id == missing.id &&
                                        it.hasCoordinates
                                }
                            }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
            }
        }
        .mapNotNull { it.await() }
        .distinctBy(::boardLocationKey)
}

/** The rows a board shows from one answer: still ahead, the chosen kinds of transport, sorted, at most 30. */
internal fun filterBoardRows(rows: List<Departure>, settings: AppSettings, now: Long): List<Departure> =
    rows.filter {
        it.time >= now - 60_000 &&
            it.lineType in settings.board.products &&
            (settings.includeLongDistance || !isLongDistance(it.lineType, it.lineName))
    }
        .sortedBy { it.time }
        .distinctBy { it.id }
        .take(30)

/** Build 171: answers kept for the rotation's next stops (two ahead plus the one being shown). */
internal const val AHEAD_STOPS = 3

/** Build 171: the longest the rotation waits for its next stops to load before it moves on anyway. */
const val BOARD_PRELOAD_TIMEOUT_MILLIS = 25_000L

class DepartureBoardRepository(
    private val locations: LocationRepository,
    private val providerFor: (AppSettings) -> TransitRepository,
    private val paused: () -> Boolean,
    /** Build 129: planned departures of the person's stations when no live answer comes. */
    private val timetable: RegionalTimetable? = null,
    /** Build 131: remembers the boards loaded here and stands in for stations without a shipped timetable. */
    private val learned: LearnedTimetable? = null,
    /** Build 159: the rows already loaded per stop (up to 24 hours), shown at once while the board asks again. */
    private val memory: DepartureMemory? = null,
) {
    constructor(locations: LocationRepository, providerFor: (AppSettings) -> TransitRepository) :
        this(locations, providerFor, { false })

    constructor(
        locations: LocationRepository,
        providers: TransitProviderFactory,
    ) : this(locations, providers::get)

    private val lock = Mutex()
    private var cachedStops: Pair<String, List<Location>>? = null
    private var cachedUntil = 0L
    /** Build 171: answers loaded ahead for the rotation's next stops (board stop key → answer); at most a few. */
    private val ahead = LinkedHashMap<String, AheadAnswer>()
    private val aheadLock = Mutex()

    private class AheadAnswer(val rows: List<Departure>, val fetchedAt: Long, val limit: Int)

    /** The resolved stops of the list – the cache of [refresh] when it is current, else resolved now. */
    private suspend fun resolvedStops(state: StoredState, provider: TransitRepository, now: Long, candidates: List<Location>): List<Location> {
        val stopKey = "${TimetableProfile.identity(state.settings)}|$candidates"
        cachedStops?.takeIf { it.first == stopKey && now < cachedUntil }?.second?.let { return it }
        return resolveBoardStops(candidates, provider).also {
            cachedStops = if (it.isEmpty()) null else stopKey to it
            cachedUntil = now + if (it.size < candidates.size) 60_000 else 30 * 60_000
        }
    }

    private fun stopFor(place: Location, stops: List<Location>): Location? =
        stops.firstOrNull { boardLocationKey(it) == boardLocationKey(place) } ?: nearestBoardStop(place, stops)

    /**
     * Build 171 · loads the departures of the rotation's next stops ([places], list members) before the board turns to
     * them, so the change shows finished rows at once and moves only the cells that differ. Each stop is asked at most
     * once a minute; an answer that is still fresh is not asked again, and [refresh] uses it instead of asking itself.
     * Returns when every stop was tried – a failed one does not hold the rotation up (its board shows what is known).
     */
    suspend fun preload(places: List<Location>, limit: Int = 8, now: () -> Long = System::currentTimeMillis) {
        if (places.isEmpty() || paused()) return
        val state = locations.state.first()
        val candidates = boardCandidates(state)
        if (candidates.isEmpty()) return
        val provider = providerFor(state.settings)
        val stops = try { lock.withLock { resolvedStops(state, provider, now(), candidates) } }
            catch (e: CancellationException) { throw e } catch (_: Exception) { return }
        val wanted = limit.coerceIn(8, 30)
        for (place in places) {
            val stop = stopFor(place, stops) ?: continue
            val key = boardLocationKey(stop)
            val time = now()
            val known = aheadLock.withLock { ahead[key] }
            if (known != null && time - known.fetchedAt in 0 until DEPARTURE_FRESH_MILLIS && known.limit >= wanted) continue
            try {
                val loaded = provider.departures(stop, wanted)
                val at = now()
                if (state.settings.learnTimetable) learned?.observeDepartures(stop, loaded)
                memory?.remember(stop, loaded, at)
                aheadLock.withLock {
                    ahead.remove(key); ahead[key] = AheadAnswer(loaded, at, wanted)
                    while (ahead.size > AHEAD_STOPS) ahead.remove(ahead.keys.first())
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        }
    }

    /** A fresh answer loaded ahead for [stop] with at least [wanted] rows asked for, or null. */
    private suspend fun aheadAnswer(stop: Location, wanted: Int, now: Long): AheadAnswer? = aheadLock.withLock {
        ahead[boardLocationKey(stop)]?.takeIf { now - it.fetchedAt in 0 until DEPARTURE_FRESH_MILLIS && it.limit >= wanted }
    }

    suspend fun refresh(force: Boolean = false, now: Long = System.currentTimeMillis(),limit:Int=8) =
        lock.withLock {
            if (paused()) return@withLock
            val state = locations.state.first()
            val key = boardConfigurationKey(state)
            val previous = state.departureBoard
            val wanted=maxOf(limit,previous.requestedRows).coerceIn(8,30)
            var chosen: Location? = null
            if (
                !force &&
                    previous.configurationKey == key &&
                    previous.error == null && previous.requestedRows>=wanted &&
                    (previous.presenceAt == (state.presence?.capturedAt ?: 0L) ||
                        previous.choice.isNotEmpty() && previous.choice == boardChoiceSignature(state, now)) &&
                    now - previous.fetchedAt in 0..59_999
            )
                return@withLock
            try {
                val candidates = boardCandidates(state)
                require(candidates.isNotEmpty()) { tr("In der Haltestellen-Liste einen Ort hinzufügen oder aktivieren.") }
                val presence = state.routingPresence(now)
                val fixedStop = activeBoardSelection(state)
                val directionPosition=fixedStop ?: boardPosition(state, now)
                val effectiveFixed=fixedStop
                require(
                    fixedStop != null ||
                        (presence != null &&
                            presence.location.hasCoordinates &&
                            presence.accuracyMeters.isFinite())
                ) {
                    tr("Für die nächstgelegene Haltestelle bitte den Standort aktualisieren.")
                }
                // Android only permits a fresh fix while the app or the explicit refresh activity
                // is visible.
                // With an older fix, we retain the selected board and label its position as
                // outdated.
                val provider = providerFor(state.settings)
                // Resolving saved addresses/foreign IDs is independent of the visible rotation slot.
                val stops = resolvedStops(state, provider, now, candidates)
                val nearest =
                    (effectiveFixed?.let { selected -> stopFor(selected, stops) }
                        ?: directionPosition?.let { nearestBoardStop(it, stops) })
                        ?: throw TransitException(
                            tr("Keine der gespeicherten Haltestellen konnte aufgelöst werden.")
                        )
                chosen = nearest
                // Build 159: another stop than the one shown – its remembered rows appear at once (with their own
                // stand in the caption) while the live answer is on its way.
                val shownHere = previous.configurationKey == key && previous.stop?.let(::boardLocationKey) == boardLocationKey(nearest)
                // Build 171: the rotation loaded this stop a moment ago – its answer is used as it is, in one step.
                val preloaded = if (force) null else aheadAnswer(nearest, wanted, now)
                val remembered = if (shownHere || preloaded != null) null else memory?.recall(nearest)
                if (remembered != null) {
                    val latest = locations.state.first()
                    if (key == boardConfigurationKey(latest) && boardChoiceSignature(latest, now) == boardChoiceSignature(state, now))
                        locations.saveDepartureBoard(DepartureBoardState(nearest, filterBoardRows(remembered.departures, state.settings, now),
                            remembered.fetchedAt, state.presence?.capturedAt ?: 0L, key, requestedRows = 8, choice = boardChoiceSignature(state, now)))
                }
                // Departures only: no connections, no favourite pairs and no network plan nodes.
                val loaded = preloaded?.rows ?: provider.departures(nearest,wanted)
                val loadedAt = preloaded?.fetchedAt ?: now
                if (preloaded == null) {
                    // Build 131: remembered exactly as loaded – every row, before this board's own filters.
                    if (state.settings.learnTimetable) learned?.observeDepartures(nearest, loaded)
                    memory?.remember(nearest, loaded, now)
                }
                val shownRows = if (shownHere) previous.departures else remembered?.departures.orEmpty()
                val rows = settleDepartures(shownRows, filterBoardRows(loaded, state.settings, now))
                // Do not publish a response to a list/provider that was changed during the request.
                val latest = locations.state.first()
                if (key == boardConfigurationKey(latest) && boardChoiceSignature(latest, now) == boardChoiceSignature(state, now))
                    locations.saveDepartureBoard(
                        DepartureBoardState(nearest, rows, loadedAt, state.presence?.capturedAt ?: 0L, key,requestedRows=wanted,choice=boardChoiceSignature(state, now))
                    )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val latest = locations.state.first()
                if (key == boardConfigurationKey(latest)) {
                    val retained =
                        if (previous.configurationKey == key) previous
                        else DepartureBoardState(configurationKey = key)
                    // Build 129: the last live rows that are still ahead, then the local timetable.
                    val stop = chosen ?: retained.stop ?: activeBoardSelection(state)
                    // The shipped regional timetable where it knows the station, else what the person's own earlier boards
                    // and searches taught (Build 131).
                    var remembered = false
                    val planned = stop?.let { place ->
                        try {
                            timetable?.departures(place, now - 60_000, wanted, state.settings.board.products).orEmpty().ifEmpty {
                                if (!state.settings.learnTimetable) emptyList()
                                else learned?.departures(place, now - 60_000, wanted, state.settings.board.products).orEmpty().also { remembered = it.isNotEmpty() }
                            }
                        }
                        catch (c: CancellationException) { throw c } catch (_: Exception) { null }
                    }.orEmpty().filter { state.settings.includeLongDistance || !isLongDistance(it.lineType, it.lineName) }
                    // Build 159: rows of this stop remembered from an earlier answer count like the retained ones.
                    val same = retained.stop?.let(::boardLocationKey) == stop?.let(::boardLocationKey)
                    val recalled = if (same && retained.departures.isNotEmpty()) null
                        else stop?.let { place -> try { memory?.recall(place) } catch (c: CancellationException) { throw c } catch (_: Exception) { null } }
                    val live = recalled?.departures?.let { filterBoardRows(it, state.settings, now) }
                        ?: retained.departures.takeIf { same }.orEmpty()
                    locations.saveDepartureBoard(
                        retained.copy(
                            stop = stop ?: retained.stop,
                            departures = if (planned.isEmpty()) live.ifEmpty { retained.departures } else mergeScheduledDepartures(live, planned, now),
                            fetchedAt = recalled?.fetchedAt ?: retained.fetchedAt,
                            scheduled = planned.isNotEmpty(),
                            learned = planned.isNotEmpty() && remembered,
                            error = e.message ?: tr("Abfahrten konnten nicht geladen werden."),
                            errorKind = transitFailure(e).kind.name,
                        )
                    )
                }
            }
        }
}
