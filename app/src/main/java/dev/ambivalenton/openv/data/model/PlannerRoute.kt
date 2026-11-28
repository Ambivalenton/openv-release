// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model

import kotlinx.serialization.Serializable

/**
 * Build 133 · the planner's route as one list: the start first, the destination last and the stops in between.
 * [id] is the row's identity on screen (it moves with the place when the rows are reordered); [stayMinutes] is the
 * time spent at a stop (ignored at the start and the destination).
 */
@Serializable data class PlannerPlace(val id: Long, val place: Location? = null, val stayMinutes: Float = 0f)

/** At most four stops between start and destination: every stop adds a timetable request to a search. */
const val PLANNER_MAX_STOPS = 4

/** Where a row stands in the route. */
enum class PlannerRole { START, STOP, DESTINATION }

fun plannerRole(index: Int, size: Int): PlannerRole = when (index) {
    0 -> PlannerRole.START
    size - 1 -> PlannerRole.DESTINATION
    else -> PlannerRole.STOP
}

/** Stops can still be added (the plus buttons are shown). */
fun plannerCanAddStop(route: List<PlannerPlace>): Boolean = route.size - 2 < PLANNER_MAX_STOPS

/** A new empty stop at [index] (between the rows [index] − 1 and [index]); never before the start or after the destination. */
fun plannerInserted(route: List<PlannerPlace>, index: Int, id: Long): List<PlannerPlace> {
    if (!plannerCanAddStop(route) || route.size < 2) return route
    val at = index.coerceIn(1, route.size - 1)
    return route.toMutableList().apply { add(at, PlannerPlace(id)) }
}

/**
 * Without the row [id]. Every row can go while more than two remain (Build 134): without its start, the first stop is
 * the start; without its destination, the last stop is the destination. With only two rows, the place is cleared and
 * the row stays.
 */
fun plannerRemoved(route: List<PlannerPlace>, id: Long): List<PlannerPlace> {
    val index = route.indexOfFirst { it.id == id }
    if (index < 0) return route
    return if (route.size > 2) route.filterIndexed { i, _ -> i != index } else plannerWithPlace(route, id, null)
}

/**
 * The row at [from] moved to [to]. Any row may move, also the start and the destination: whatever ends up first is
 * the start, whatever ends up last the destination. A place that becomes start or destination keeps its stay for
 * the case it becomes a stop again; it is not used there.
 */
fun plannerMoved(route: List<PlannerPlace>, from: Int, to: Int): List<PlannerPlace> {
    if (from !in route.indices || to !in route.indices || from == to) return route
    return route.toMutableList().apply { add(to, removeAt(from)) }
}

/** The way back: the same places in the opposite order. */
fun plannerReversed(route: List<PlannerPlace>): List<PlannerPlace> = route.asReversed().toList()

fun plannerWithPlace(route: List<PlannerPlace>, id: Long, place: Location?): List<PlannerPlace> =
    route.map { if (it.id == id) it.copy(place = place) else it }

fun plannerWithStay(route: List<PlannerPlace>, id: Long, minutes: Float): List<PlannerPlace> =
    route.map { if (it.id == id) it.copy(stayMinutes = normalizedWaypointStay(minutes)) else it }

/** What keeps the route from being searched, with the row to point at. */
sealed interface PlannerProblem {
    val index: Int
    data class MissingStart(override val index: Int = 0) : PlannerProblem
    data class MissingDestination(override val index: Int) : PlannerProblem
    /** A stop field without a chosen place. */
    data class EmptyStop(override val index: Int) : PlannerProblem
    /** The same place twice in a row, or start and destination the same with nothing between them. */
    data class SamePlace(override val index: Int) : PlannerProblem
}

/**
 * The first problem, from the top. A stop that was opened but left empty counts: the person meant to go
 * somewhere and should either pick the place or remove the stop, instead of travelling without it unawares.
 */
fun plannerProblem(route: List<PlannerPlace>, same: (Location, Location) -> Boolean = ::samePlannerPlace): PlannerProblem? {
    if (route.size < 2) return PlannerProblem.MissingDestination(route.size)
    route.forEachIndexed { i, entry ->
        val place = entry.place?.takeIf { it.routable }
        if (place == null) return when (plannerRole(i, route.size)) {
            PlannerRole.START -> PlannerProblem.MissingStart()
            PlannerRole.DESTINATION -> PlannerProblem.MissingDestination(i)
            PlannerRole.STOP -> PlannerProblem.EmptyStop(i)
        }
        val before = route.getOrNull(i - 1)?.place
        if (i > 0 && before != null && same(before, place)) return PlannerProblem.SamePlace(i)
    }
    // A round trip (start = destination) is fine with a stop between them; without one it goes nowhere.
    if (route.size == 2 && same(route[0].place!!, route[1].place!!)) return PlannerProblem.SamePlace(1)
    return null
}

/** Two places that a route cannot go between: the same stop or the same coordinates. */
fun samePlannerPlace(a: Location, b: Location): Boolean =
    waypointIdentity(a) == waypointIdentity(b) || (a.hasCoordinates && b.hasCoordinates &&
        a.latitude == b.latitude && a.longitude == b.longitude)

/**
 * The search for the route: start, destination, the stops in the person's order (never reordered) and their stays.
 * Null while [plannerProblem] finds something to fix.
 */
fun plannerQuery(route: List<PlannerPlace>, time: Long, mode: TimeMode, products: Set<LineType>): JourneyQuery? {
    if (plannerProblem(route) != null) return null
    val stops = route.subList(1, route.size - 1)
    val places = stops.map { it.place!! }
    val stays = stops.mapNotNull { stop -> normalizedWaypointStay(stop.stayMinutes).takeIf { it > 0f }?.let { waypointIdentity(stop.place!!) to it } }.toMap()
    return JourneyQuery(route.first().place!!, route.last().place!!, time, mode, products, waypoints = places,
        waypointDwellMinutes = stays, waypointOrder = WaypointOrder.MANUAL)
}

/** The total stay at all stops, minutes. */
fun plannerStayMinutes(route: List<PlannerPlace>): Float =
    route.drop(1).dropLast(1).sumOf { normalizedWaypointStay(it.stayMinutes).toDouble() }.toFloat()

/** One drawn part of a route: a ride along its real path, or a walk. */
data class PlannerRouteLine(val points: List<Pair<Double, Double>>, val lineType: LineType, val walk: Boolean)

/**
 * The lines of a found connection, in order: the path the vehicle takes where the timetable service sent it,
 * otherwise from stop to stop (each call with coordinates). Nothing is invented between two places.
 */
fun plannerRouteLines(trip: Trip): List<PlannerRouteLine> = trip.segments.mapNotNull { leg ->
    val shape = leg.routeShape.map { it.lat to it.lon }.filter { (lat, lon) -> lat.isFinite() && lon.isFinite() }
    val points = if (shape.size >= 2) shape else (listOf(leg.origin) + leg.stops.map { it.location } + listOf(leg.destination))
        .filter { it.hasCoordinates }.map { it.latitude!! to it.longitude!! }
        .fold(mutableListOf<Pair<Double, Double>>()) { list, p -> if (list.lastOrNull() != p) list += p; list }
    points.takeIf { it.size >= 2 }?.let { PlannerRouteLine(it, leg.lineType, leg.isWalk) }
}

/**
 * The same route request for the map's preview: places, stays, direction, products and the time (a search "now"
 * stays the same request while the minutes pass; a chosen time counts in steps of five minutes).
 */
fun plannerPreviewKey(query: JourneyQuery, now: Boolean): String =
    (listOf(waypointIdentity(query.origin), waypointIdentity(query.destination)) + query.waypoints.map(::waypointIdentity) +
        query.waypointDwellMinutes.toSortedMap().map { "${it.key}=${it.value}" } + query.timeMode.name +
        (if (now) "now" else (query.time / 300_000L).toString()) + query.products.map { it.name }.sorted()).joinToString("|")

/** Build 133 · the next connection of the planner's route, fetched only for its map. [trip] is null when none came. */
data class PlannerPreview(val key: String, val trip: Trip?, val fetchedAt: Long)

/** How long a preview of the same route is reused, and how long the route must rest before one is asked for. */
const val PLANNER_PREVIEW_MAX_AGE_MILLIS = 5 * 60_000L
const val PLANNER_PREVIEW_SETTLE_MILLIS = 1_500L
