// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.repository

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import java.io.File
import java.security.MessageDigest
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/*
 * Build 131 · "Gemerkter Fahrplan": a timetable that grows on the device out of what the person has loaded anyway –
 * departure boards they looked at and connections they searched. Independent of the timetable service: places are
 * keyed by the nationwide stop ID (DHID) that VRR, DELFI and GTFS share, so it keeps working with another service.
 *
 * What it is allowed to be, by construction:
 * - It never asks for anything. It only reads answers that were requested for a visible view or a person's action
 *   (no systematic or bulk retrieval); every write comes from such an answer.
 * - It keeps only the timetable part (line, direction, planned time, planned platform), never delays, forecasts,
 *   cancellations or positions; it stays on this device (no backup, no export) and can be deleted at any time.
 * - It shows a departure or connection only after it was seen on two different days of the same kind
 *   (workday, Saturday, Sunday/holiday) within the current timetable period, marks it as remembered and without
 *   live data, and lets every live answer replace it.
 * - It forgets: what is not seen again for six weeks is no longer shown, after four months it is deleted; the annual
 *   timetable change (second Sunday of December) asks for a new confirmation; a departure that is missing twice from
 *   a live board covering its time is no longer shown.
 */

/** Trips rebuilt from the remembered timetable carry this source (never live, never pinned). */
const val LEARNED_TRIP_SOURCE = "Gemerkt"
/** Planned direct trips of the shipped regional timetable carry this source. */
const val REGIONAL_TRIP_SOURCE = "VRR GTFS"

/** Seen on this many different days of the same kind before it is shown. */
internal const val LEARNED_CONFIRM_DAYS = 2
/** Not seen again for this long: no longer shown. */
internal const val LEARNED_STALE_MILLIS = 42L * 86_400_000
/** Not seen again for this long: deleted. */
internal const val LEARNED_PURGE_MILLIS = 120L * 86_400_000
/** A departure missing this many times from a live board that covered it is no longer shown. */
internal const val LEARNED_MAX_MISSES = 2
internal const val LEARNED_MAX_EVENTS = 20_000
internal const val LEARNED_MAX_JOURNEYS = 400
/** A remembered connection belongs to a search whose start or destination lies this close. */
internal const val LEARNED_MATCH_METERS = 300.0
/** How far ahead remembered connections are offered for a search. */
internal const val LEARNED_JOURNEY_WINDOW_MILLIS = 3 * 3_600_000L
/** A start or destination that is a position: matched up to the remembered walk to its stop (with margin), at most this far. */
internal const val LEARNED_MAX_REACH_METERS = 1_500.0

/** The kind of day a timetable distinguishes. Holidays count as Sunday. */
enum class ServiceDay { WORKDAY, SATURDAY, SUNDAY }

/** Nationwide public holidays and those of North Rhine-Westphalia, the region the app serves today. */
internal fun isPublicHoliday(date: LocalDate): Boolean {
    val fixed = setOf(1 to 1, 5 to 1, 10 to 3, 11 to 1, 12 to 25, 12 to 26)
    if ((date.monthValue to date.dayOfMonth) in fixed) return true
    val easter = easterSunday(date.year)
    // Good Friday, Easter Monday, Ascension, Whit Monday, Corpus Christi.
    return listOf(-2L, 1L, 39L, 50L, 60L).any { easter.plusDays(it) == date }
}

/** Easter Sunday of the Gregorian calendar (anonymous Gregorian algorithm). */
internal fun easterSunday(year: Int): LocalDate {
    val a = year % 19; val b = year / 100; val c = year % 100; val d = b / 4; val e = b % 4
    val f = (b + 8) / 25; val g = (b - f + 1) / 3; val h = (19 * a + b - d - g + 15) % 30
    val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7; val m = (a + 11 * h + 22 * l) / 451
    val month = (h + l - 7 * m + 114) / 31; val day = (h + l - 7 * m + 114) % 31 + 1
    return LocalDate.of(year, month, day)
}

internal fun serviceDay(date: LocalDate): ServiceDay = when {
    date.dayOfWeek == DayOfWeek.SUNDAY || isPublicHoliday(date) -> ServiceDay.SUNDAY
    date.dayOfWeek == DayOfWeek.SATURDAY -> ServiceDay.SATURDAY
    else -> ServiceDay.WORKDAY
}

/** The timetable period a date belongs to: from the annual change on the second Sunday of December (epoch day). */
internal fun timetablePeriod(date: LocalDate): Long {
    fun change(year: Int) = LocalDate.of(year, 12, 1).with(TemporalAdjusters.firstInMonth(DayOfWeek.SUNDAY)).plusWeeks(1)
    val change = change(date.year)
    return (if (!date.isBefore(change)) change else change(date.year - 1)).toEpochDay()
}

/** The station of a stop across services (nationwide DHID), else the service's own stop ID. */
internal fun learnedStationKey(location: Location): String? =
    if (location.kind != LocationKind.STOP || location.isDevicePosition) null
    else efaGlobalStopId(location) ?: location.id?.takeIf { it.isNotBlank() }?.let { "${location.provider}:$it" }

private fun minuteOfDay(time: Long): Int = Instant.ofEpochMilli(time).atZone(transitZone).let { it.hour * 60 + it.minute }
private fun localDate(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(transitZone).toLocalDate()
private fun at(date: LocalDate, minute: Int): Long = date.atTime(minute / 60, minute % 60).atZone(transitZone).toInstant().toEpochMilli()
private fun sha(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(Locale.ROOT, it) }

/** A measured or picked position (GPS, map point) rather than a stop or an address: never kept as such. */
internal fun Location.isPosition(): Boolean = isDevicePosition || kind == LocationKind.COORDINATE

/** Walking metres of [legs]: as reported, else estimated from their duration (80 m per minute). */
private fun walkMeters(legs: List<TripSegment>): Int = legs.sumOf { leg ->
    leg.distanceMeters?.takeIf { it > 0 } ?: (((leg.plannedEndTime - leg.plannedStartTime) / 60_000L).coerceAtLeast(0) * 80).toInt()
}

/**
 * The trip without a position at its ends: the walk from (to) a GPS fix or map point keeps its duration and its stop,
 * but not the place, its name or its coordinates. On reading, the current position of the new search takes its place.
 */
internal fun Trip.withoutPositions(start: Boolean, end: Boolean, startName: String = tr("Aktueller Standort"), endName: String = tr("Ziel")): Trip {
    if (!start && !end) return this
    val firstRide = segments.indexOfFirst { !it.isWalk }; val lastRide = segments.indexOfLast { !it.isWalk }
    if (firstRide < 0) return this
    return copy(segments = segments.mapIndexed { i, leg ->
        when {
            start && i < firstRide -> leg.copy(id = "walk-in-$i", stops = emptyList(), origin = if (i == 0) Location(startName) else leg.origin.takeUnless { it.isPosition() } ?: Location(startName))
            end && i > lastRide -> leg.copy(id = "walk-out-$i", stops = emptyList(), destination = if (i == segments.lastIndex) Location(endName) else leg.destination.takeUnless { it.isPosition() } ?: Location(endName))
            else -> leg
        }
    })
}

/** A remembered trip for a new search from (to) a position: its walk now starts (ends) where the person is. */
internal fun Trip.atPositions(start: Location?, end: Location?): Trip {
    val firstRide = segments.indexOfFirst { !it.isWalk }; val lastRide = segments.indexOfLast { !it.isWalk }
    if (firstRide < 0) return this
    return copy(segments = segments.mapIndexed { i, leg ->
        when {
            start != null && i == 0 && i < firstRide -> leg.copy(origin = start)
            end != null && i == segments.lastIndex && i > lastRide -> leg.copy(destination = end)
            else -> leg
        }
    })
}

/** Only the timetable part of a trip: planned times and platforms; no forecast, notice, cancellation or route shape. */
internal fun Trip.plannedOnly(): Trip = copy(refreshToken = null, notices = emptyList(), segments = segments.map { leg ->
    leg.copy(startTime = leg.plannedStartTime, endTime = leg.plannedEndTime, delay = DelayInfo(),
        departurePlatform = leg.plannedDeparturePlatform ?: leg.departurePlatform, plannedDeparturePlatform = null,
        arrivalPlatform = leg.plannedArrivalPlatform ?: leg.arrivalPlatform, plannedArrivalPlatform = null,
        notices = emptyList(), routeShape = emptyList(), realtimeDeparture = false, serviceId = null,
        departureSource = TimeSource.PLANNED, arrivalSource = TimeSource.PLANNED,
        realtimeReceivedAt = null, realtimeGeneratedAt = null, forecastChangedAt = null,
        stops = leg.stops.map { s -> s.copy(arrivalTime = s.plannedArrivalTime ?: s.arrivalTime, departureTime = s.plannedDepartureTime ?: s.departureTime,
            cancelled = false, realtime = false) })
})

/** The same trip [days] later in local clock time (a timetable keeps its clock times across a DST change). */
internal fun Trip.shiftedByDays(days: Long): Trip {
    if (days == 0L) return this
    fun shift(t: Long) = Instant.ofEpochMilli(t).atZone(transitZone).toLocalDateTime().plusDays(days).atZone(transitZone).toInstant().toEpochMilli()
    fun shift(t: Long?) = t?.let { shift(it) }
    return copy(segments = segments.map { leg ->
        leg.copy(startTime = shift(leg.startTime), endTime = shift(leg.endTime), plannedStartTime = shift(leg.plannedStartTime),
            plannedEndTime = shift(leg.plannedEndTime), stops = leg.stops.map { s ->
                s.copy(arrivalTime = shift(s.arrivalTime), departureTime = shift(s.departureTime),
                    plannedArrivalTime = shift(s.plannedArrivalTime), plannedDepartureTime = shift(s.plannedDepartureTime)) })
    })
}

/**
 * The plan a search shows before (or without) a live answer: the shipped regional timetable first, then remembered
 * connections; a remembered one that is the same ride as a regional one is left out.
 */
internal fun mergePlannedJourneys(official: List<Trip>, remembered: List<Trip>): List<Trip> {
    fun signature(trip: Trip) = trip.segments.filter { !it.isWalk }
        .joinToString("|") { "${boardLine(it.lineName)}/${it.plannedStartTime / 60_000}/${it.plannedEndTime / 60_000}" }
    val known = official.map(::signature).toSet()
    return (official + remembered.filter { signature(it) !in known }).sortedBy { it.startTime }
}

class LearnedTimetable(context: Context, private val now: () -> Long = System::currentTimeMillis) {
    private val helper = object : SQLiteOpenHelper(context.applicationContext,
        File(context.applicationContext.noBackupFilesDir, "learned-timetable.db").path, null, 2) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("""CREATE TABLE event(station TEXT NOT NULL, line TEXT NOT NULL, direction TEXT NOT NULL,
                day_type INTEGER NOT NULL, minute INTEGER NOT NULL, label TEXT NOT NULL, product TEXT NOT NULL, heading TEXT NOT NULL,
                platform TEXT, platform_state INTEGER NOT NULL, period INTEGER NOT NULL, seen_days INTEGER NOT NULL,
                last_date INTEGER NOT NULL, misses INTEGER NOT NULL, miss_date INTEGER NOT NULL, first_seen INTEGER NOT NULL,
                last_seen INTEGER NOT NULL, PRIMARY KEY(station, line, direction, day_type, minute)) WITHOUT ROWID""")
            db.execSQL("CREATE INDEX event_seen ON event(last_seen)")
            // A start (destination) that was a position is kept as its stop: origin_reach is the remembered walk to it.
            db.execSQL("""CREATE TABLE journey(key TEXT PRIMARY KEY, origin TEXT, origin_lat REAL, origin_lon REAL, origin_reach INTEGER,
                destination TEXT NOT NULL, dest_lat REAL, dest_lon REAL, dest_reach INTEGER, day_type INTEGER NOT NULL, trip TEXT NOT NULL,
                service_date INTEGER NOT NULL, period INTEGER NOT NULL, seen_days INTEGER NOT NULL, last_date INTEGER NOT NULL,
                first_seen INTEGER NOT NULL, last_seen INTEGER NOT NULL)""")
            db.execSQL("CREATE INDEX journey_seen ON journey(last_seen)")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS event"); db.execSQL("DROP TABLE IF EXISTS journey"); onCreate(db)
        }
    }
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    // A broken or full disk never blocks the live timetable: writes are skipped, reads come back empty.
    private suspend fun <T> access(fallback: T, write: Boolean, action: (SQLiteDatabase) -> T): T = withContext(Dispatchers.IO) {
        try {
            if (!write) action(helper.readableDatabase)
            else lock.withLock {
                val db = helper.writableDatabase
                db.beginTransaction()
                try { action(db).also { db.setTransactionSuccessful() } } finally { db.endTransaction() }
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { fallback }
    }

    /** A live departure board that was loaded for [stop] (all rows, before any filter of the view). */
    suspend fun observeDepartures(stop: Location, rows: List<Departure>) {
        val station = learnedStationKey(stop) ?: return
        val usable = rows.filter { it.plannedTime > 0 && it.lineName.isNotBlank() && it.lineType != LineType.WALK }
        if (usable.isEmpty()) return
        val seenAt = now()
        access(Unit, write = true) { db ->
            usable.forEach { row -> remember(db, station, row.lineName, row.lineType, row.destination, row.plannedTime, row.platform, seenAt) }
            // A board covers the time between its first and its last row; a service delayed beyond the last row could be
            // missing, so the last twenty minutes do not count.
            val start = usable.minOf { it.time }; val end = usable.maxOf { it.time } - 20 * 60_000L
            if (end > start) countMisses(db, station, usable, start, end)
            prune(db, seenAt)
        }
    }

    /** The connections shown for a search the person made (live answers only). */
    suspend fun observeJourneys(query: JourneyQuery, trips: List<Trip>) {
        if (query.waypoints.isNotEmpty()) return
        if (!query.destination.isPosition() && placeKey(query.destination) == null) return
        val live = trips.filter { trip -> trip.source != LEARNED_TRIP_SOURCE && trip.source != REGIONAL_TRIP_SOURCE && trip.waypoints.isEmpty() &&
            trip.segments.isNotEmpty() && trip.segments.any { !it.isWalk } && trip.segments.all { it.plannedStartTime > 0 && it.plannedEndTime >= it.plannedStartTime } }
        if (live.isEmpty()) return
        val seenAt = now()
        access(Unit, write = true) { db ->
            for (trip in live) {
                val rides = trip.segments.filter { !it.isWalk }
                // Each boarding is also a departure at its station (only where the person actually boards).
                rides.forEach { ride ->
                    val station = learnedStationKey(ride.origin) ?: return@forEach
                    val heading = ride.direction?.takeIf { it.isNotBlank() } ?: return@forEach
                    remember(db, station, ride.lineName, ride.lineType, heading, ride.plannedStartTime,
                        ride.plannedDeparturePlatform ?: ride.departurePlatform, seenAt)
                }
                rememberJourney(db, query, trip, rides, seenAt)
            }
            prune(db, seenAt)
        }
    }

    /** Remembered departures at [stop] from [from] on (only confirmed ones, without live data). */
    suspend fun departures(stop: Location, from: Long, limit: Int, products: Set<LineType>? = null): List<Departure> {
        val station = learnedStationKey(stop) ?: return emptyList()
        val until = from + 6 * 3_600_000L
        val fresh = now() - LEARNED_STALE_MILLIS
        return access(emptyList(), write = false) { db ->
            val rows = mutableListOf<Departure>()
            var date = localDate(from)
            while (!date.isAfter(localDate(until))) {
                val first = if (date == localDate(from)) minuteOfDay(from) else 0
                val last = if (date == localDate(until)) minuteOfDay(until) else 1439
                db.rawQuery("""SELECT label,product,heading,minute,platform,platform_state,line,direction FROM event
                    WHERE station=? AND day_type=? AND period=? AND seen_days>=? AND misses<? AND last_seen>=? AND minute BETWEEN ? AND ?
                    ORDER BY minute LIMIT ?""", arrayOf(station, serviceDay(date).ordinal.toString(), timetablePeriod(date).toString(),
                    LEARNED_CONFIRM_DAYS.toString(), LEARNED_MAX_MISSES.toString(), fresh.toString(), first.toString(), last.toString(),
                    (limit * 2).toString())).use { c ->
                    while (c.moveToNext()) {
                        val type = runCatching { LineType.valueOf(c.getString(1)) }.getOrNull() ?: continue
                        if (products != null && type !in products) continue
                        val time = at(date, c.getInt(3))
                        if (time < from || time > until) continue
                        rows += Departure("learned-$station-${date.toEpochDay()}-${c.getInt(3)}-${c.getString(6)}-${c.getString(7)}", stop,
                            c.getString(0), type, c.getString(2), time, time, DelayInfo(), c.getString(4)?.takeIf { c.getInt(5) == 1 })
                    }
                }
                date = date.plusDays(1)
            }
            rows.sortedBy { it.plannedTime }.distinctBy { Triple(boardLine(it.lineName), it.plannedTime, boardDirection(it.destination)) }.take(limit)
        }
    }

    /**
     * Remembered connections for [query]: the same start (station, or within 300 m) and destination, on a day of the
     * same kind, departing (arriving) within three hours after (before) the requested time; rebuilt on that date.
     */
    suspend fun journeys(query: JourneyQuery, limit: Int = 6): List<Trip> {
        if (query.waypoints.isNotEmpty() || query.products.isEmpty()) return emptyList()
        val departure = query.timeMode == TimeMode.DEPARTURE
        val from = if (departure) query.time else query.time - LEARNED_JOURNEY_WINDOW_MILLIS
        val until = if (departure) query.time + LEARNED_JOURNEY_WINDOW_MILLIS else query.time
        val fresh = now() - LEARNED_STALE_MILLIS
        return access(emptyList(), write = false) { db ->
            val found = mutableListOf<Trip>()
            // A trip of the previous evening may still run after midnight.
            var date = localDate(from).minusDays(1)
            while (!date.isAfter(localDate(until))) {
                db.rawQuery("""SELECT key,origin,origin_lat,origin_lon,destination,dest_lat,dest_lon,trip,service_date,last_seen,origin_reach,dest_reach FROM journey
                    WHERE day_type=? AND period=? AND seen_days>=? AND last_seen>=?""", arrayOf(serviceDay(date).ordinal.toString(),
                    timetablePeriod(date).toString(), LEARNED_CONFIRM_DAYS.toString(), fresh.toString())).use { c ->
                    while (c.moveToNext()) {
                        val startReach = c.intOrNull(10); val endReach = c.intOrNull(11)
                        if (!samePlace(query.origin, c.getString(1), c.doubleOrNull(2), c.doubleOrNull(3), startReach)) continue
                        if (!samePlace(query.destination, c.getString(4), c.doubleOrNull(5), c.doubleOrNull(6), endReach)) continue
                        val stored = runCatching { json.decodeFromString<Trip>(c.getString(7)) }.getOrNull() ?: continue
                        val trip = stored.atPositions(query.origin.takeIf { startReach != null }, query.destination.takeIf { endReach != null })
                            .shiftedByDays(date.toEpochDay() - c.getLong(8))
                            .copy(id = "learned-${c.getString(0).take(16)}-${date.toEpochDay()}", source = LEARNED_TRIP_SOURCE, fetchedAt = c.getLong(9))
                        val time = if (departure) trip.startTime else trip.endTime
                        if (time < from || time > until) continue
                        if (trip.segments.any { !it.isWalk && it.lineType !in query.products } || !trip.matchesTransportFilter(query.transportFilter)) continue
                        found += trip
                    }
                }
                date = date.plusDays(1)
            }
            val ordered = if (departure) found.sortedBy { it.startTime } else found.sortedByDescending { it.endTime }
            ordered.distinctBy { it.id }.take(limit).sortedBy { it.startTime }
        }
    }

    /** Confirmed departures and connections, for the settings. */
    suspend fun counts(): Pair<Int, Int> {
        val fresh = (now() - LEARNED_STALE_MILLIS).toString()
        return access(0 to 0, write = false) { db ->
            fun count(table: String) = db.rawQuery("SELECT COUNT(*) FROM $table WHERE seen_days>=? AND last_seen>=?",
                arrayOf(LEARNED_CONFIRM_DAYS.toString(), fresh)).use { if (it.moveToFirst()) it.getInt(0) else 0 }
            count("event") to count("journey")
        }
    }

    suspend fun clear() = access(Unit, write = true) { db -> db.delete("event", null, null); db.delete("journey", null, null); Unit }

    /** Everything stored, confirmed or not (departures, connections); for tests and diagnostics. */
    internal suspend fun stored(): Pair<Int, Int> = access(0 to 0, write = false) { db ->
        fun count(table: String) = db.rawQuery("SELECT COUNT(*) FROM $table", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        count("event") to count("journey")
    }

    private fun android.database.Cursor.doubleOrNull(index: Int) = if (isNull(index)) null else getDouble(index)
    private fun android.database.Cursor.intOrNull(index: Int) = if (isNull(index)) null else getInt(index)

    /** A place as the destination key: its station, else its coordinates (about 10 m). */
    private fun placeKey(place: Location): String? = learnedStationKey(place)
        ?: place.takeIf { it.hasCoordinates && !it.isDevicePosition }?.let { "geo:%.4f,%.4f".format(Locale.ROOT, it.latitude, it.longitude) }
        ?: place.takeIf { it.hasCoordinates }?.let { "here" }

    /**
     * Whether [place] of a new search is a remembered end. A remembered position ([reach] set, kept as its stop) only
     * matches a position again, within the remembered walk to that stop plus a margin; anything else by station or 300 m.
     */
    private fun samePlace(place: Location, key: String?, latitude: Double?, longitude: Double?, reach: Int? = null): Boolean {
        if (reach != null) {
            if (!place.isPosition() || !place.hasCoordinates || latitude == null || longitude == null) return false
            val limit = (reach * 1.25 + 150).coerceIn(LEARNED_MATCH_METERS, LEARNED_MAX_REACH_METERS)
            return (distanceMeters(place, Location("", latitude = latitude, longitude = longitude)) ?: Double.MAX_VALUE) <= limit
        }
        val station = learnedStationKey(place)
        if (station != null && key != null && station == key) return true
        if (!place.hasCoordinates || latitude == null || longitude == null) return false
        return (distanceMeters(place, Location("", latitude = latitude, longitude = longitude)) ?: Double.MAX_VALUE) <= LEARNED_MATCH_METERS
    }

    private fun remember(db: SQLiteDatabase, station: String, label: String, type: LineType, heading: String, planned: Long,
        platform: String?, seenAt: Long) {
        val line = boardLine(label); val direction = boardDirection(heading)
        if (line.isBlank() || direction.isBlank()) return
        val date = localDate(planned); val minute = minuteOfDay(planned)
        val day = date.toEpochDay(); val kind = serviceDay(date).ordinal; val period = timetablePeriod(date)
        val track = platform?.trim()?.takeIf { it.isNotEmpty() }
        val key = arrayOf(station, line, direction, kind.toString(), minute.toString())
        val known = db.rawQuery("SELECT period,seen_days,last_date,platform,platform_state FROM event WHERE station=? AND line=? AND direction=? AND day_type=? AND minute=?",
            key).use { c -> if (c.moveToFirst()) arrayOf(c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3), c.getLong(4)) else null }
        val values = ContentValues().apply {
            put("label", label); put("product", type.name); put("heading", heading); put("last_seen", seenAt); put("misses", 0)
        }
        if (known == null) {
            values.apply {
                put("station", station); put("line", line); put("direction", direction); put("day_type", kind); put("minute", minute)
                put("platform", track); put("platform_state", if (track != null) 1 else 0); put("period", period); put("seen_days", 1)
                put("last_date", day); put("miss_date", 0); put("first_seen", seenAt)
            }
            db.insertWithOnConflict("event", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            return
        }
        val samePeriod = known[0] as Long == period
        val lastDate = known[2] as Long
        values.put("period", period)
        values.put("seen_days", if (!samePeriod) 1 else if (day != lastDate) ((known[1] as Long) + 1).coerceAtMost(1000) else known[1] as Long)
        values.put("last_date", if (!samePeriod) day else maxOf(day, lastDate))
        // A platform is shown only while every observation agreed on it.
        val storedTrack = known[3] as String?; val state = known[4] as Long
        when {
            track == null -> Unit
            state == 0L -> { values.put("platform", track); values.put("platform_state", 1) }
            state == 1L && storedTrack != track -> { values.putNull("platform"); values.put("platform_state", 2) }
        }
        db.update("event", values, "station=? AND line=? AND direction=? AND day_type=? AND minute=?", key)
    }

    /** Remembered departures in the span a live board covered but that it did not list: one miss per day. */
    private fun countMisses(db: SQLiteDatabase, station: String, rows: List<Departure>, start: Long, end: Long) {
        var date = localDate(start)
        while (!date.isAfter(localDate(end))) {
            val day = date.toEpochDay()
            val first = if (date == localDate(start)) minuteOfDay(start) else 0
            val last = if (date == localDate(end)) minuteOfDay(end) else 1439
            val absent = mutableListOf<Array<String>>()
            db.rawQuery("SELECT line,direction,minute,miss_date FROM event WHERE station=? AND day_type=? AND period=? AND minute BETWEEN ? AND ?",
                arrayOf(station, serviceDay(date).ordinal.toString(), timetablePeriod(date).toString(), first.toString(), last.toString())).use { c ->
                while (c.moveToNext()) {
                    if (c.getLong(3) == day) continue
                    val planned = at(date, c.getInt(2))
                    if (planned < start || planned > end) continue
                    val listed = rows.any { abs(it.plannedTime - planned) <= 90_000 && boardLine(it.lineName) == c.getString(0) &&
                        boardDirection(it.destination) == c.getString(1) }
                    if (!listed) absent += arrayOf(station, c.getString(0), c.getString(1), serviceDay(date).ordinal.toString(), c.getInt(2).toString())
                }
            }
            absent.forEach { key ->
                db.execSQL("UPDATE event SET misses=misses+1, miss_date=? WHERE station=? AND line=? AND direction=? AND day_type=? AND minute=?",
                    arrayOf<Any>(day, *key))
            }
            date = date.plusDays(1)
        }
    }

    private fun rememberJourney(db: SQLiteDatabase, query: JourneyQuery, trip: Trip, rides: List<TripSegment>, seenAt: Long) {
        val first = trip.segments.first(); val last = trip.segments.last()
        // A GPS fix or map point at either end is kept only as the stop where the ride begins (ends) and the walk to it.
        val startHere = query.origin.isPosition(); val endHere = query.destination.isPosition()
        val boarding = rides.first().origin; val alighting = rides.last().destination
        if (startHere && !boarding.hasCoordinates || endHere && !alighting.hasCoordinates) return
        val destination = (if (endHere) learnedStationKey(alighting) ?: "geo:%.4f,%.4f".format(Locale.ROOT, alighting.latitude, alighting.longitude)
            else placeKey(query.destination)) ?: return
        val firstRide = trip.segments.indexOfFirst { !it.isWalk }; val lastRide = trip.segments.indexOfLast { !it.isWalk }
        val startReach = if (startHere) walkMeters(trip.segments.take(firstRide)) else null
        val endReach = if (endHere) walkMeters(trip.segments.drop(lastRide + 1)) else null
        val begins = if (startHere) rides.first().plannedStartTime else first.plannedStartTime
        val ends = if (endHere) rides.last().plannedEndTime else last.plannedEndTime
        val date = localDate(begins); val day = date.toEpochDay()
        val kind = serviceDay(date).ordinal; val period = timetablePeriod(date)
        val pattern = rides.joinToString("|") { "${boardLine(it.lineName)}/${learnedStationKey(it.origin) ?: it.origin.name}/" +
            "${learnedStationKey(it.destination) ?: it.destination.name}/${minuteOfDay(it.plannedStartTime)}/${minuteOfDay(it.plannedEndTime)}" }
        // The same connection from the same start: a position counts by its stop, as its walk differs from fix to fix.
        val from = if (startHere) "here" else learnedStationKey(query.origin) ?: placeKey(query.origin) ?: ""
        val key = sha("$from|$destination|$kind|${minuteOfDay(begins)}|${minuteOfDay(ends)}|$pattern")
        val origin = if (startHere) boarding else query.origin.takeIf { it.hasCoordinates } ?: first.origin.takeIf { it.hasCoordinates }
        val target = if (endHere) alighting else query.destination.takeIf { it.hasCoordinates } ?: last.destination.takeIf { it.hasCoordinates }
        val known = db.rawQuery("SELECT period,seen_days,last_date FROM journey WHERE key=?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) Triple(c.getLong(0), c.getLong(1), c.getLong(2)) else null }
        val samePeriod = known?.first == period
        val values = ContentValues().apply {
            put("key", key); put("origin", if (startHere) learnedStationKey(boarding) else learnedStationKey(query.origin))
            put("destination", destination); put("day_type", kind)
            startReach?.let { put("origin_reach", it) } ?: putNull("origin_reach")
            endReach?.let { put("dest_reach", it) } ?: putNull("dest_reach")
            origin?.let { put("origin_lat", it.latitude); put("origin_lon", it.longitude) } ?: run { putNull("origin_lat"); putNull("origin_lon") }
            target?.let { put("dest_lat", it.latitude); put("dest_lon", it.longitude) } ?: run { putNull("dest_lat"); putNull("dest_lon") }
            put("trip", json.encodeToString(trip.plannedOnly().withoutPositions(startHere, endHere)))
            put("service_date", day); put("period", period)
            put("seen_days", if (known == null || !samePeriod) 1 else if (day != known.third) (known.second + 1).coerceAtMost(1000) else known.second)
            put("last_date", if (known == null || !samePeriod) day else maxOf(day, known.third))
            put("last_seen", seenAt)
        }
        if (known == null) { values.put("first_seen", seenAt); db.insertWithOnConflict("journey", null, values, SQLiteDatabase.CONFLICT_REPLACE) }
        else db.update("journey", values, "key=?", arrayOf(key))
    }

    /** Old entries go, and both tables stay within their size. */
    private fun prune(db: SQLiteDatabase, at: Long) {
        val old = (at - LEARNED_PURGE_MILLIS).toString()
        db.delete("event", "last_seen<?", arrayOf(old))
        db.delete("journey", "last_seen<?", arrayOf(old))
        for ((table, cap) in listOf("event" to LEARNED_MAX_EVENTS, "journey" to LEARNED_MAX_JOURNEYS)) {
            val threshold = db.rawQuery("SELECT last_seen FROM $table ORDER BY last_seen DESC LIMIT 1 OFFSET $cap", null)
                .use { if (it.moveToFirst()) it.getLong(0) else null } ?: continue
            db.delete(table, "last_seen<=?", arrayOf(threshold.toString()))
        }
    }
}
