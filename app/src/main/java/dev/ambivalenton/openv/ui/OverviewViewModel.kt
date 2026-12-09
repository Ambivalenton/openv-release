// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
// Modified for the Öpen-V 1.0 FOSS release (2026-10-27).

package dev.ambivalenton.openv.ui

import dev.ambivalenton.openv.localization.tr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.*
import dev.ambivalenton.openv.location.CurrentPositionSource
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Network plan row (anchored mode): from the anchor to a target, possibly over transfer points.
 * [anchorIcon] lets the overview sentence fit the pair (work → home: "Feierabend …"). */
data class OverviewNetworkRow(val anchorId: String, val targetId: String, val firstEdgeIds: Set<String>,
    val candidates: List<RouteCandidate> = emptyList(), val shownKey: String? = null, val anchorIcon: FavoriteIcon? = null,
    /** The line itself when anchor and target are directly connected: its journeys tell the plan's vehicles. */
    val directEdgeId: String? = null)

data class OverviewEntry(
    val favorite: Favorite,
    val variant: Int,
    val query: JourneyQuery? = null,
    val trip: Trip? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val weather: ArrivalWeather? = null,
    val network: OverviewNetworkRow? = null,
    /**
     * Build 158: false while the row shows a connection from an earlier answer (saved on the device or
     * older than a few minutes) that no live answer has confirmed yet. The row is then shown dimmed.
     */
    val confirmed: Boolean = true,
)

/** Build 158: a saved overview is shown again at the start only if the device is still this close to it. */
const val OVERVIEW_RESTORE_METERS = 300.0
/** ... and its last known position is at most this old (build 164: an hour; the rows stay dimmed until confirmed). */
const val OVERVIEW_RESTORE_FIX_MILLIS = 60 * 60_000L

/**
 * Build 165 · the rows of the last overview that still have a place while it asks again (pure, unit-tested): a plain
 * favourite while it is visible, a row of the network plan while its start and destination still exist. Before, only
 * plain favourites were kept, so with the network plan the overview emptied on every start and tab switch.
 */
internal fun keptOverviewRows(rows: List<OverviewEntry>, visible: List<Favorite>, all: List<Favorite>): List<OverviewEntry> {
    val shown = visible.map { it.id }.toSet()
    val known = all.map { it.id }.toSet()
    return rows.filter { row ->
        val way = row.network
        if (way != null && row.favorite.id == "${way.anchorId}>${way.targetId}") way.anchorId in known && way.targetId in known
        else row.favorite.id in shown
    }
}

/** Build 165 · the favourite of a saved network-plan row, as [NetworkRoute.routingFavorite] made it (pure, unit-tested). */
internal fun savedRouteFavorite(id: String, anchor: Favorite?, target: Favorite?): Favorite? {
    if (anchor == null || target == null) return null
    val route = NetworkRoute(anchor, target, emptyList(), directEdge = false)
    return route.routingFavorite().takeIf { route.rowKey == id }
}
/** A stand-in from a live answer of this process counts as confirmed while it is this young. */
const val OVERVIEW_CONFIRMED_MILLIS = 5 * 60_000L

/** Identity of the settings an overview was made with; null when they cannot be written. */
internal fun overviewRoutingIdentity(settings: AppSettings): String? = try {
    java.security.MessageDigest.getInstance("SHA-256")
        .digest(overviewIdentityJson.encodeToString(AppSettings.serializer(), settings).toByteArray())
        .joinToString("") { "%02x".format(it) }
} catch (e: CancellationException) { throw e } catch (_: Exception) { null }
private val overviewIdentityJson = kotlinx.serialization.json.Json { encodeDefaults = true }

private fun OverviewNetworkRow.saved() = OverviewSavedNetwork(anchorId, targetId, firstEdgeIds,
    candidates.map { OverviewSavedCandidate(it.viaNodeIds, it.query) }, shownKey, anchorIcon, directEdgeId)
private fun OverviewSavedNetwork.row() = OverviewNetworkRow(anchorId, targetId, firstEdgeIds,
    candidates.map { RouteCandidate(it.viaNodeIds, it.query) }, shownKey, anchorIcon, directEdgeId)

/** Next departure per outgoing line of the node nearest to the person (network plan chips). */
data class NetworkCountdownChip(val edgeId: String, val targetLabel: String, val trip: Trip?, val loading: Boolean = false)
data class NetworkCountdown(val nodeId: String? = null, val anchored: Boolean = false, val chips: List<NetworkCountdownChip> = emptyList())

/**
 * Build 161 · the chips of the network plan while new times load: the last found time of each line, as long as it
 * still lies ahead; a line without one shows nothing until its time is found (no placeholder). One chip per line
 * (pure, unit-tested).
 */
internal fun loadingNetworkChips(previous: List<NetworkCountdownChip>, wanted: List<Pair<String, String>>, now: Long): List<NetworkCountdownChip> =
    wanted.mapNotNull { (edge, label) ->
        previous.firstOrNull { it.edgeId == edge && it.targetLabel == label && (it.trip?.startTime ?: Long.MIN_VALUE) >= now }?.copy(loading = true)
    }.distinctBy { it.edgeId }

/**
 * Build 161 · the chips once the times are in: the found time of each line; where a request failed, the last found time
 * stays while it lies ahead. A line that serves several targets keeps the first found time (pure, unit-tested).
 */
internal fun loadedNetworkChips(previous: List<NetworkCountdownChip>, found: List<Triple<String, String, Trip?>>, now: Long): List<NetworkCountdownChip> =
    found.mapNotNull { (edge, label, trip) ->
        if (trip != null) NetworkCountdownChip(edge, label, trip)
        else previous.firstOrNull { it.edgeId == edge && it.targetLabel == label && (it.trip?.startTime ?: Long.MIN_VALUE) >= now }?.copy(loading = false)
    }.distinctBy { it.edgeId }

data class OverviewUiState(
    val entries: List<OverviewEntry> = emptyList(),
    val loading: Boolean = false,
    val ready: Boolean = false,
    val error: String? = null,
    val hiddenNearby: Int = 0,
    val updatedAt: Long = 0,
    /** Favourite within 500 m that the rows start from (null: rows start at the position). */
    val anchorId: String? = null,
    /** [error] means "no start": the overview offers the own location and a start choice instead of a retry. */
    val missingStart: Boolean = false,
)

/** The overview has no start (no manual start, no position). */
internal class MissingStartException(message: String) : Exception(message)

private val OverviewEntry.weatherDestination: Location get() = query?.destination ?: favorite.location

private fun OverviewEntry.weatherFor(destination: Location, arrival: Long?): ArrivalWeather? =
    weather?.takeIf { arrival != null && weatherDestination == destination && it.covers(arrival) }

/** Foreground-scoped routing fan-out, with optional weather enrichment on a separate data flow. */
@OptIn(ExperimentalCoroutinesApi::class)
class OverviewViewModel(
    private val locations: LocationRepository,
    private val connections: OverviewRepository,
    private val positions: CurrentPositionSource,
    private val now: () -> Long = System::currentTimeMillis,
    private val random: Random = Random.Default,
    private val weather: ArrivalWeatherSource? = null,
) : ViewModel() {
    private data class WeatherInput(val id: String, val destination: Location, val arrival: Long)
    private data class WeatherBatch(val enabled: Boolean, val rows: List<WeatherInput>, val serial: Long = 0)
    /** [source] carries favourites, the routing part of the network (no grid coordinates: moving a
     * node must not reload) and a location override. [anchorId] reloads when the anchor changes. */
    private data class Input(val favorites: List<Favorite>, val routing: AppSettings,val hiddenCount:Int=0,val anchorId:String?=null,val source:StoredState=StoredState())

    private data class Trigger(val serial: Long = 0, val force: Boolean = false)

    private val active = MutableStateFlow(false)
    private val trigger = MutableStateFlow(Trigger())
    private val mutable = MutableStateFlow(OverviewUiState())
    val state = mutable.asStateFlow()
    private val variants = mutableMapOf<String, Int>()
    private var lastVariant = -1
    private var previousInput: Input? = null
    private var lastForcedSerial = -1L

    init {
        // A separate collector enriches already-visible journeys; toggling weather never reloads transit.
        viewModelScope.launch {
            combine(
                locations.state.map { it.settings.overview.showWeather && !it.settings.powerSaving }.distinctUntilChanged(),
                active,
                state.map { ui -> ui.entries.mapNotNull { row ->
                    row.trip?.let { WeatherInput(row.favorite.id, row.weatherDestination, it.endTime) }
                } }.distinctUntilChanged(),
                trigger,
            ) { enabled, foreground, rows, refresh ->
                // A hidden page cancels lookups. Its last matching forecast stays in the row.
                WeatherBatch(enabled, if (enabled && foreground) rows else emptyList(),
                    if (enabled && foreground) refresh.serial else 0)
            }
                .distinctUntilChanged()
                .catch { }
                .collectLatest { batch ->
                    if (!batch.enabled) mutable.update { ui ->
                        ui.copy(entries = ui.entries.map { it.copy(weather = null) })
                    }
                    coroutineScope {
                        batch.rows.forEach { row -> launch {
                            val forecast = try {
                                withTimeoutOrNull(6_000) { weather?.atArrival(row.destination, row.arrival) }
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { null }
                            currentCoroutineContext().ensureActive()
                            mutable.update { ui -> ui.copy(entries = ui.entries.map { entry ->
                                if (entry.favorite.id == row.id && entry.weatherDestination == row.destination && entry.trip?.endTime == row.arrival)
                                    entry.copy(weather = forecast?.takeIf { it.covers(row.arrival) } ?: entry.weatherFor(row.destination, row.arrival))
                                else entry
                            }) }
                        } }
                    }
                }
        }
        viewModelScope.launch {
            val input=combine(locations.state,active) {saved,foreground->saved to foreground}
                .transformLatest { (saved,foreground) ->
                    do {
                        val s=saved.settings;val clock=Instant.ofEpochMilli(now()).atZone(ZoneId.systemDefault())
                        val shown=visibleFavorites(saved.favorites,clock,saved.routingPresence(now()))
                        val routing=TimetableProfile.withTimetable(AppSettings(
                            originMode=s.originMode,manualOrigin=s.manualOrigin,manualOriginChangedAt=s.manualOriginChangedAt,favoriteRadiusMeters=s.favoriteRadiusMeters,products=s.products,walkingSpeed=s.walkingSpeed,ignoreWalking=s.ignoreWalking,
                            powerSaving=s.powerSaving,overview=OverviewSettings(bufferMinutes=s.overview.bufferMinutes,routingPreferences=s.overview.routingPreferences),
                            networkHoldAction=s.networkHoldAction), s)
                        emit(Input(shown,routing,saved.favorites.size-shown.size,saved.currentAnchor(now())?.nodeId,routingSource(saved,routing)))
                        if(!foreground)break
                        val edge=nextFavoriteChange(saved,clock)?.toEpochMilli()
                        delay((edge?.minus(now())?:60_000L).coerceIn(1,60_000L))
                    }while(currentCoroutineContext().isActive)
                }.distinctUntilChanged()
            combine(input, active, trigger) { config, foreground, refresh ->
                    Triple(config, foreground, refresh)
                }
                .catch { e ->
                    mutable.update { it.copy(ready = true, loading = false, error = errorText(e), missingStart = e is MissingStartException) }
                }
                .collectLatest { (config, foreground, refresh) ->
                    if (!foreground) {
                        mutable.update {
                            it.copy(
                                loading = false,
                                entries = it.entries.map { row -> row.copy(loading = false) },
                            )
                        }
                    } else {
                        val force = refresh.force && refresh.serial != lastForcedSerial
                        if (force) lastForcedSerial = refresh.serial
                        load(config, force)
                    }
                }
        }
    }

    fun setForeground(foreground: Boolean) {
        active.value = foreground
    }

    fun refresh(force: Boolean = true) {
        trigger.update { Trigger(it.serial + 1, force) }
    }

    private suspend fun load(input: Input, force: Boolean) {
        if(input.routing.originMode==OriginMode.AUTOMATIC && (!positions.hasPermission() || !positions.locationEnabled())) {
            // A failed write must not end the collector (and with it the app): the next input retries.
            try {locations.activateManualOrigin()}
            catch(e:CancellationException){throw e}
            catch(e:Exception){mutable.update {it.copy(loading=false,ready=true,error=errorText(e),missingStart=false)}}
            return
        }
        val firstLoad = previousInput == null
        val keptRows =
            mutable.value.entries
                .takeIf { previousInput?.routing == input.routing }
                .orEmpty()
        previousInput = input
        // Build 158: the first load after a start shows the last overview at once (dimmed) while it asks again.
        val restored = if (firstLoad && keptRows.isEmpty()) restoredRows(input) else null
        // Build 163: a row whose connection has left is followed at once by the next one of an earlier answer, before
        // the position is measured or anything is asked; the overview never empties while it checks again.
        val carriedFloor = overviewDepartureTime(now(), input.routing.overview.bufferMinutes)
        val previous = carriedOverviewRows(restored?.second ?: keptRows, input.routing, carriedFloor).associateBy { it.favorite.id }
        variants.keys.retainAll(input.favorites.map { it.id }.toSet())
        if (input.favorites.isEmpty()) {
            if(force && (input.routing.originMode!=OriginMode.MANUAL || input.routing.manualOrigin?.isDevicePosition==true) && positions.hasPermission())try {
                val measured=positions.currentFresh()
                positions.lastPresence?.takeIf {it.location==measured&&it.isFresh(now())}?.let {locations.recordPresence(it)}
            }catch(e:CancellationException){throw e}catch(_:Exception){}
            mutable.value=OverviewUiState(ready=true,hiddenNearby=input.hiddenCount,updatedAt=now())
            return
        }
        mutable.value =
            OverviewUiState(
                // Build 165: rows of the network plan ("start>destination") are kept as well, not only plain favourites.
                entries = keptOverviewRows(previous.values.toList(), input.favorites, input.source.favorites).map { it.copy(loading = true, error = null) },
                ready = true,
                loading = true,
                hiddenNearby = mutable.value.hiddenNearby.takeIf { restored == null } ?: 0,
                anchorId = restored?.first ?: mutable.value.anchorId,
            )
        try {
            // One measurement for the entire batch. The shared provider reuses a fix for 60 s.
            val manual=input.routing.originMode==OriginMode.MANUAL && input.routing.manualOrigin?.isDevicePosition!=true
            // Time-dependent location: fallback behind GPS and a currently chosen manual start.
            val scheduledManual=if(manual) input.source.scheduledStart(now()) else null
            var positionError: Exception? = null
            val measured =
                if (!manual && positions.hasPermission())
                    try {
                        if (force) positions.currentFresh() else positions.current()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        positionError = e
                        null
                    }
                else null
            val timestamp = now()
            val presence =
                positions.lastPresence?.takeIf { it.location == measured && it.isFresh(timestamp) }
            if (presence != null) {
                try {
                    locations.recordPresence(presence)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    /* A valid route must not depend on widget presence persistence. */
                }
            }
            val scheduled=scheduledManual ?: if(!manual && measured==null) input.source.scheduledFavorite(timestamp) else null
            val visibilityPresence=if(scheduled!=null)scheduled.location.takeIf {it.hasCoordinates}?.let {DevicePresence(it,timestamp,0f)}
                else if(manual)input.routing.manualOrigin?.takeIf {it.hasCoordinates}?.let {DevicePresence(it,timestamp,0f)} else presence
            val visible =
                visibleFavorites(input.favorites,Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()),visibilityPresence)
            val hidden = input.hiddenCount + input.favorites.size - visible.size
            if (visible.isEmpty()) {
                mutable.value =
                    OverviewUiState(ready = true, hiddenNearby = hidden, updatedAt = timestamp)
                return
            }
            val s = input.routing
            val origin =
                if (manual) {
                    scheduled?.location ?: s.manualOrigin
                        ?: throw MissingStartException(
                            tr("Wähle einen Start oder nutze deinen Standort, dann zeigt die Übersicht deine Verbindungen.")
                        )
                } else measured ?: locations.state.first().presence?.takeIf {it.isFresh(timestamp)}?.location
                    ?: scheduled?.location ?: throw positionError.orMissingLocation()
            val departure = overviewDepartureTime(timestamp, s.overview.bufferMinutes)
            val clock = zonedNow(timestamp)
            // Within 500 m of a favourite the rows start there (D8); "Genauer Standort" suppresses it.
            val anchor = (if (scheduled != null && scheduled.location == origin) ProximityAnchor(scheduled.id, 0.0, timestamp).also { ProximityMemory.anchor = it }
                else input.source.currentAnchor(timestamp, origin, presence))
                ?.takeIf { it.nodeId != ProximityMemory.suppressedNodeId }
            // While a time rule highlights something, only the highlighted rows are shown (build 67).
            val activeEdges = input.source.network.activeEdges(clock)
            fun routeHighlighted(route: NetworkRoute) = route.target.rule?.matches(clock) == true ||
                route.paths.any { p -> p.edgeIds.any { e -> activeEdges.firstOrNull { it.id == e }?.rule?.matches(clock) == true } }
            // Highlighted rows and the pinned favourite; with neither,
            // all destinations. A hidden favourite stays hidden, also when it is pinned.
            val focus = s.networkHoldAction == NetworkHoldAction.OVERVIEW
            // Up to five pinned favourites (in pinning order).
            val pinnedIds = if (focus) input.source.overviewPins else emptyList()
            val pinned = pinnedIds.mapNotNull { id -> visible.firstOrNull { it.id == id } }
            val roles = if (focus) input.source.network.effectiveRoles(input.source.favorites.associateBy { it.id }) else emptyMap()
            val allRoutes = anchor?.let { input.source.networkRoutes(it.nodeId, clock) }.orEmpty()
            val routes = when {
                !focus -> onlyHighlighted(allRoutes, ::routeHighlighted)
                pinned.isNotEmpty() -> allRoutes.filter { route -> routeHighlighted(route) || pinned.any { it.id == route.target.id } }
                else -> allRoutes.filter(::routeHighlighted).ifEmpty { allRoutes }
            }
            // Reachability is judged from the real device fix, never from an override or a manual start.
            val devicePresence = presence?.takeIf { input.source.originSource() == OriginSource.DEVICE }
            // Outside every radius (or at an unconnected node): all favourites from the start. Only a
            // GPS start snaps to the nearby favourite; a manual start or an override is its own position.
            val snapped = anchor?.takeIf { input.source.originSource() == OriginSource.DEVICE || scheduled != null }
            val start = snapped?.let { a -> input.source.favorites.firstOrNull { it.id == a.nodeId }?.location } ?: origin
            fun reachable(query: JourneyQuery): (Trip) -> Boolean = { trip ->
                devicePresence == null || anchor == null || reachableAlternative(trip, query, now(), devicePresence, s.walkingSpeed) != null
            }
            fun confirmedStandIn(standIn: OverviewStandIn) = !standIn.restored && timestamp - standIn.capturedAt in 0 until OVERVIEW_CONFIRMED_MILLIS
            // Build 158: the row keeps its connection while it asks again, also when a measured start moved a
            // little; a departed one is followed by the next connection of an earlier answer (no request).
            suspend fun directEntry(savedFavorite: Favorite): OverviewEntry {
                val query = savedFavorite.journeyQuery(start, s, departure)
                val earlier = previous[savedFavorite.id]
                val kept = earlier?.takeIf { row -> row.query?.let { sameOverviewRequest(it, query) } == true }?.trip?.takeIf { it.startTime >= departure }
                val standIn = if (kept == null) connections.standIn(query, s, reachable(query)) else null
                val cached = kept ?: standIn?.trip
                return OverviewEntry(savedFavorite, variant(savedFavorite.id), query, trip = cached,
                    confirmed = if (kept != null) earlier?.confirmed ?: true else standIn?.let(::confirmedStandIn) ?: true)
            }
            // The pinned favourite is not reachable over the plan's lines: it gets its own direct row.
            val pinnedDirect = pinned.filter { p -> routes.isNotEmpty() && routes.none { it.target.id == p.id } && p.id != anchor?.nodeId }
            val entries =
                if (routes.isNotEmpty()) routes.mapIndexed { index, route ->
                    val favorite = route.routingFavorite()
                    val candidates = input.source.routeCandidates(route, departure, allowVia = index < OVERVIEW_MAX_VIA_TARGETS)
                    val earlier = previous[favorite.id]
                    val sameCandidates = earlier?.network?.candidates?.let { old ->
                        old.size == candidates.size && old.zip(candidates).all { (a, b) -> a.key == b.key && sameOverviewRequest(a.query, b.query) }
                    } == true
                    val kept = earlier?.trip?.takeIf { it.startTime >= departure && sameCandidates }
                    val standIns = if (kept == null) candidates.mapNotNull { c -> connections.standIn(c.query, s, reachable(c.query))?.let { c to it } } else emptyList()
                    val standIn = pickFastest(standIns.map { it.first to it.second.trip }, earlier?.network?.shownKey)
                        ?.let { (c, _) -> standIns.first { it.first == c } }
                    val shownKey = standIn?.first?.key ?: earlier?.network?.shownKey
                    val cached = kept ?: standIn?.second?.trip
                    val query = (candidates.firstOrNull { it.key == shownKey } ?: candidates.first()).query
                    OverviewEntry(favorite, variant(favorite.id), query,
                        trip = cached,
                        network = OverviewNetworkRow(route.anchor.id, route.target.id, route.firstEdgeIds, candidates, shownKey, route.anchor.icon,
                            route.paths.firstOrNull { it.via.isEmpty() }?.edgeIds?.singleOrNull()),
                        confirmed = if (kept != null) earlier?.confirmed ?: true else standIn?.second?.let(::confirmedStandIn) ?: true)
                } + pinnedDirect.map { directEntry(it) }
                else {
                    val candidates = visible.filterNot { snapped != null && it.id == snapped.nodeId }
                    (if (focus) overviewFocusRows(candidates, { it.rule?.matches(clock) == true }, { row -> pinned.any { it.id == row.id } },
                        { roles[it.id] != NodeRole.TRANSFER })
                    else onlyHighlighted(candidates) { it.rule?.matches(clock) == true }).map { directEntry(it) }
                }
            mutable.update { old ->
                val latest = old.entries.associateBy { it.favorite.id }
                OverviewUiState(entries.map { entry ->
                    entry.copy(weather = latest[entry.favorite.id]?.weatherFor(entry.weatherDestination, entry.trip?.endTime))
                }, loading = true, ready = true, hiddenNearby = hidden, anchorId = anchor?.nodeId.takeIf { routes.isNotEmpty() })
            }
            fun publish(ids: Set<String>, change: (OverviewEntry) -> OverviewEntry) =
                mutable.update { state -> state.copy(entries = state.entries.map { if (it.favorite.id in ids) change(it) else it }) }
            // Share the request budget across visible favourites and alternate routes.
            val requestBudget=transitRequestBudget(24)
            // Identical saved destinations share a request, even if their labels differ.
            coroutineScope {
                entries
                    .groupBy { it.network?.candidates?.map { c -> c.query } ?: listOf(it.query) }
                    .values
                    .forEach { group ->
                        launch {
                            val ids = group.map { it.favorite.id }.toSet()
                            val row = group.first()
                            try {
                                val options = row.network?.candidates ?: listOf(RouteCandidate(emptyList(), requireNotNull(row.query)))
                                // Failures stay values: a failing async would cancel its sibling rows otherwise.
                                val outcomes = options.map { option -> async(requestBudget) {
                                    try {
                                        val trip = connections.next(option.query, s, force, reachable(option.query))
                                        // Build 158: an empty row shows the first answer at once; the faster way follows if there is one.
                                        if (trip != null && options.size > 1) publish(ids) { entry ->
                                    if (entry.trip != null) entry
                                    else entry.copy(trip = trip, query = option.query, weather = null,
                                        network = entry.network?.copy(shownKey = option.key))
                                        }
                                        Result.success(trip?.let { option to it })
                                    }
                                    catch (e: CancellationException) { throw e }
                                    catch (e: Exception) { Result.failure(e) }
                                } }.awaitAll()
                                val results = outcomes.mapNotNull { it.getOrNull() }
                                if (results.isEmpty()) outcomes.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it }
                                // The way already on screen stays unless another arrives at least a minute earlier.
                                val shown = mutable.value.entries.firstOrNull { it.favorite.id in ids }?.network?.shownKey ?: row.network?.shownKey
                                val chosen = pickFastest(results, shown)
                                currentCoroutineContext().ensureActive()
                                // A journey found over the direct line tells which vehicles run there (plan decoration).
                                if (chosen != null && chosen.first.viaNodeIds.isEmpty())
                                    row.network?.directEdgeId?.let { dev.ambivalenton.openv.ui.network.NetworkVehicleMemory.record(it, chosen.second) }
                                publish(ids) { entry ->
                                    val query = chosen?.first?.query ?: entry.query
                                    entry.copy(trip = chosen?.second, query = query, loading = false, confirmed = true,
                                        weather = entry.weatherFor(query?.destination ?: entry.favorite.location, chosen?.second?.endTime),
                                        network = entry.network?.copy(shownKey = chosen?.first?.key ?: entry.network.shownKey),
                                        error = if (chosen == null) tr("Zurzeit keine passende Verbindung gefunden.") else null)
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: AlreadyAtDestinationException) {
                                publish(ids) { it.copy(trip = null, weather = null, loading = false, confirmed = true, error = tr("Dieses Ziel liegt bereits am gewählten Startpunkt.")) }
                            } catch (e: Exception) {
                                publish(ids) { it.copy(loading = false, error = errorText(e)) }
                            }
                        }
                    }
            }
            mutable.update { it.copy(loading = false, updatedAt = now()) }
            // Build 158: kept for the next start of the app (only confirmed rows; a time-dependent start is not kept).
            saveOverview(input, if (scheduled != null) null else origin, !manual)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            mutable.update { it.copy(loading = false, ready = true, error = errorText(e), missingStart = e is MissingStartException) }
        }
    }

    /**
     * Build 163 · the rows still on screen when a load begins: a connection that has not left stays; one that has left
     * is replaced by the next connection of an earlier answer for the same request (network rows: the fastest of their
     * ways), without a request. A row with nothing left keeps its place without a connection until its answer arrives.
     */
    private suspend fun carriedOverviewRows(rows: List<OverviewEntry>, routing: AppSettings, floor: Long): List<OverviewEntry> = rows.map { row ->
        val trip = row.trip
        if (trip != null && trip.startTime >= floor) return@map row
        val ways = row.network?.candidates?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(row.query?.let { RouteCandidate(emptyList(), it) })
        val found = ways.mapNotNull { way ->
            val query = way.query.copy(time = floor)
            connections.standIn(query, routing)?.let { standIn -> way.copy(query = query) to standIn }
        }
        val chosen = pickFastest(found.map { it.first to it.second.trip }, row.network?.shownKey)
            ?.let { (way, _) -> found.first { it.first == way } }
        if (chosen == null) row.copy(trip = null, weather = null)
        else {
            val (way, standIn) = chosen
            row.copy(trip = standIn.trip, query = way.query, weather = row.weatherFor(way.query.destination, standIn.trip.endTime),
                confirmed = !standIn.restored && now() - standIn.capturedAt in 0 until OVERVIEW_CONFIRMED_MILLIS,
                network = row.network?.copy(shownKey = way.key))
        }
    }

    /** Departure chips of the network plan (search tab). Inside 500 m they reuse the overview's
     * requests through the shared 60-second cache; outside they ask at most three lines of the
     * nearest node, only while the plan is visible and never in power saving mode. */
    private val planVisible = MutableStateFlow(false)
    private val countdownState = MutableStateFlow(NetworkCountdown())
    val countdown = countdownState.asStateFlow()
    fun setPlanVisible(visible: Boolean) { planVisible.value = visible }

    init {
        viewModelScope.launch {
            combine(planVisible, locations.state.map { saved -> Triple(routingSource(saved, saved.settings), saved.routingPosition(now()), saved.presence) }.distinctUntilChanged(), trigger) { visible, source, _ -> visible to source }
                // An unreadable store is reported by AppViewModel (storageError); it must not crash here.
                .catch { countdownState.value = NetworkCountdown() }
                .collectLatest { (visible, input) ->
                    if (!visible) return@collectLatest
                    val (routing, position, presence) = input
                    val source = routing.copy(presence = presence)
                    while (currentCoroutineContext().isActive) {
                        // The chips are decoration: a failure empties them, it never ends the app.
                        try { loadCountdown(source, position) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { countdownState.value = NetworkCountdown() }
                        delay(if (source.settings.powerSaving) 5 * 60_000L else 60_000L)
                    }
                }
        }
    }

    private suspend fun loadCountdown(source: StoredState, position: Location?) {
        val timestamp = now()
        val clock = zonedNow(timestamp)
        val anchor = source.currentAnchor(timestamp, position, source.presence)?.takeIf { it.nodeId != ProximityMemory.suppressedNodeId }
        val nodeId = anchor?.nodeId ?: position?.let { p ->
            source.favorites.filter { f -> source.network.activeEdges(clock).any { it.touches(f.id) } }
                .minByOrNull { distanceMeters(p, it.location) ?: Double.MAX_VALUE }?.id
        }
        if (nodeId == null || (anchor == null && source.settings.powerSaving)) { countdownState.value = NetworkCountdown(); return }
        val routes = source.networkRoutes(nodeId, clock).take(3)
        val departure = overviewDepartureTime(timestamp, source.settings.overview.bufferMinutes)
        val rows = routes.map { route -> route to source.routeCandidates(route, departure, allowVia = false).first().query }
        val previousChips = countdownState.value.takeIf { it.nodeId == nodeId }?.chips.orEmpty()
        val wanted = rows.flatMap { (route, _) -> route.firstEdgeIds.map { it to route.target.label } }
        countdownState.value = NetworkCountdown(nodeId, anchor != null, loadingNetworkChips(previousChips, wanted, timestamp))
        val results = coroutineScope { rows.map { (route, query) -> async {
            route to try { connections.next(query, source.settings) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        } }.awaitAll() }
        currentCoroutineContext().ensureActive()
        countdownState.value = NetworkCountdown(nodeId, anchor != null, loadedNetworkChips(previousChips,
            results.flatMap { (route, trip) -> route.firstEdgeIds.map { Triple(it, route.target.label, trip) } }, now()))
    }

    private fun Exception?.orMissingLocation(): Exception =
        MissingStartException(this?.message?.takeIf { it.isNotBlank() }
            ?: tr("Wähle einen Start oder nutze deinen Standort, dann zeigt die Übersicht deine Verbindungen."))

    /**
     * Build 158: the last overview, if it was made with the same settings and – for a measured start – the
     * device's last known position (no new measurement) is still within [OVERVIEW_RESTORE_METERS] of it.
     * Rows keep their connection while it is ahead; otherwise the next one of the saved answer follows.
     */
    private suspend fun restoredRows(input: Input): Pair<String?, List<OverviewEntry>>? {
        val saved = try { connections.savedOverview() } catch (e: CancellationException) { throw e } catch (_: Exception) { null } ?: return null
        if (saved.rows.isEmpty() || saved.routing != overviewRoutingIdentity(input.routing)) return null
        if (saved.deviceStart) {
            val start = saved.start ?: return null
            val known = if (positions.hasPermission()) positions.lastKnownPresence() else null
            if (known == null || now() - known.capturedAt !in 0..OVERVIEW_RESTORE_FIX_MILLIS ||
                (distanceMeters(known.location, start) ?: Double.MAX_VALUE) > OVERVIEW_RESTORE_METERS) return null
        }
        val departure = overviewDepartureTime(now(), input.routing.overview.bufferMinutes)
        val favorites = input.favorites.associateBy { it.id }
        val all = input.source.favorites.associateBy { it.id }
        val rows = saved.rows.mapNotNull { row ->
            // Build 165: a row of the network plan is named "start>destination"; it is rebuilt from both favourites.
            val favorite = favorites[row.favoriteId] ?: row.network?.let { n -> savedRouteFavorite(row.favoriteId, all[n.anchorId], all[n.targetId]) }
                ?: return@mapNotNull null
            val trip = row.trip.takeIf { it.startTime >= departure }
                ?: connections.standIn(row.query.copy(time = departure), input.routing)?.trip ?: return@mapNotNull null
            OverviewEntry(favorite, variant(favorite.id), row.query, trip, loading = true, network = row.network?.row(), confirmed = false)
        }
        return if (rows.isEmpty()) null else saved.anchorId to rows
    }

    private suspend fun saveOverview(input: Input, start: Location?, device: Boolean) {
        try {
            val routing = overviewRoutingIdentity(input.routing)
            val ui = mutable.value
            val rows = ui.entries.mapNotNull { entry ->
                val trip = entry.trip ?: return@mapNotNull null
                val query = entry.query ?: return@mapNotNull null
                if (!entry.confirmed || entry.error != null) null else OverviewSavedRow(entry.favorite.id, query, trip, entry.network?.saved())
            }
            connections.saveOverview(if (routing == null || start == null || rows.isEmpty()) null
                else OverviewSnapshot(routing, now(), start, device, ui.anchorId, rows))
        } catch (e: CancellationException) { throw e } catch (_: Exception) { /* Saving is a convenience only. */ }
    }

    private fun routingSource(saved: StoredState, routing: AppSettings) = StoredState(favorites = saved.favorites,
        network = saved.network.copy(nodes = saved.network.nodes.map { it.copy(point = it.point?.let { GridPoint(0, 0) }) }, revision = 0),
        locationOverride = saved.locationOverride, settings = routing,
        // Only while "In Übersicht anzeigen" is chosen; otherwise a pin must not reload anything.
        overviewFavoriteIds = saved.overviewPins.takeIf { routing.networkHoldAction == NetworkHoldAction.OVERVIEW }.orEmpty())

    private fun variant(id: String): Int =
        variants.getOrPut(id) {
            val options =
                (0 until OverviewSentenceGenerator.variantCount).filter { it != lastVariant }
            options[random.nextInt(options.size)].also { lastVariant = it }
        }
}
