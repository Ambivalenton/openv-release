// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.os.Looper
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.*
import dev.ambivalenton.openv.ui.AppViewModel
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import okhttp3.MediaType.Companion.toMediaTypeOrNull

/**
 * Build 131 · "Gemerkter Fahrplan": departures and connections the person loaded are remembered (timetable part
 * only) and shown without a connection once they were seen on two days of the same kind.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class)
class Build131LearnedTimetableTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val herne = Location("Herne Bf", "de:05916:7501", 51.5432, 7.2193, "VRR", LocationKind.STOP)
    private val wanne = Location("Wanne-Eickel Hbf", "de:05916:7590", 51.5317, 7.1659, "VRR", LocationKind.STOP)
    private val dortmund = Location("Dortmund Hbf", "de:05913:131", 51.5177, 7.4590, "VRR", LocationKind.STOP)
    private val home = Location("Zuhause", latitude = 51.5470, longitude = 7.2150, kind = LocationKind.COORDINATE, isDevicePosition = true)
    private var clock = 0L
    private fun t(date: String, time: String) = ZonedDateTime.of(LocalDate.parse(date), java.time.LocalTime.parse(time), transitZone).toInstant().toEpochMilli()
    private fun timetable() = LearnedTimetable(app) { clock }

    @Before @After fun reset() = runBlocking {
        LearnedTimetable(app).clear()
        val locations = (app as OpenVApp).locations
        locations.updateSettings { AppSettings() }
        locations.saveDepartureBoard(DepartureBoardState())
        locations.state.first().boardStops.forEach { locations.removeBoardStop(it) }
        locations.selectBoardStop(null)
        RegionalTimetable(app).prepare(emptyList())
    }

    private fun row(id: String, line: String, type: LineType, to: String, planned: Long, delayMinutes: Int = 0, platform: String? = null) =
        Departure(id, herne, line, type, to, planned, planned + delayMinutes * 60_000L, DelayInfo(delayMinutes * 60), platform)

    /** A board at Herne on [date] from 08:00 (S2 08:05, RE3 08:12, bus 08:20, S2 08:45). */
    private fun board(date: String, withRe3: Boolean = true, s2Platform: String = "3", s2Delay: Int = 0) = listOfNotNull(
        row("a", "S2", LineType.SUBURBAN, "Dortmund Hbf", t(date, "08:05"), s2Delay, s2Platform),
        row("b", "RE3", LineType.REGIONAL, "Hamm (Westf) Hbf", t(date, "08:12"), platform = "5").takeIf { withRe3 },
        row("c", "311", LineType.BUS, "Bochum Hbf", t(date, "08:20")),
        row("d", "S2", LineType.SUBURBAN, "Dortmund Hbf", t(date, "08:45"), platform = "3"),
    )

    @Test fun dayKindsHolidaysAndTheAnnualChange() {
        assertEquals(ServiceDay.WORKDAY, serviceDay(LocalDate.parse("2026-11-27")))
        assertEquals(ServiceDay.SATURDAY, serviceDay(LocalDate.parse("2026-11-28")))
        assertEquals(ServiceDay.SUNDAY, serviceDay(LocalDate.parse("2026-11-29")))
        assertEquals(ServiceDay.SUNDAY, serviceDay(LocalDate.parse("2026-12-25")))
        assertEquals(LocalDate.parse("2027-03-28"), easterSunday(2027))
        assertEquals(ServiceDay.SUNDAY, serviceDay(LocalDate.parse("2027-03-26"))) // Good Friday
        assertEquals(ServiceDay.SUNDAY, serviceDay(LocalDate.parse("2027-05-27"))) // Corpus Christi (NRW)
        // The timetable changes on the second Sunday of December (13.12.2026).
        assertEquals(LocalDate.parse("2025-12-14").toEpochDay(), timetablePeriod(LocalDate.parse("2026-12-12")))
        assertEquals(LocalDate.parse("2026-12-13").toEpochDay(), timetablePeriod(LocalDate.parse("2026-12-13")))
    }

    @Test fun aDepartureIsShownOnlyAfterTwoDaysOfTheSameKind() = runBlocking {
        val learned = timetable()
        clock = t("2026-11-23", "08:00")
        learned.observeDepartures(herne, board("2026-11-23", s2Delay = 4))
        // Seen once: not yet.
        assertTrue(learned.departures(herne, t("2026-11-25", "07:59"), 10).isEmpty())
        // The same board again the same day does not count twice.
        learned.observeDepartures(herne, board("2026-11-23"))
        assertTrue(learned.departures(herne, t("2026-11-25", "07:59"), 10).isEmpty())
        clock = t("2026-11-24", "08:00")
        learned.observeDepartures(herne, board("2026-11-24"))
        val wednesday = learned.departures(herne, t("2026-11-25", "07:59"), 10)
        assertEquals(listOf("S2", "RE3", "311", "S2"), wednesday.map { it.lineName })
        assertEquals(t("2026-11-25", "08:05"), wednesday.first().time)
        // Only the timetable: no delay was kept (the first S2 was four minutes late on Monday).
        assertTrue(wednesday.all { it.time == it.plannedTime && it.delay == DelayInfo() && it.id.startsWith("learned-") })
        assertEquals("3", wednesday.first().platform)
        // A Saturday is another kind of day; another station knows nothing.
        assertTrue(learned.departures(herne, t("2026-11-28", "07:59"), 10).isEmpty())
        assertTrue(learned.departures(dortmund, t("2026-11-25", "07:59"), 10).isEmpty())
        assertEquals(4 to 0, learned.counts())
    }

    @Test fun twoMissesOnLiveBoardsRetireADepartureAndAChangedPlatformIsNotShown() = runBlocking {
        val learned = timetable()
        clock = t("2026-11-23", "08:00"); learned.observeDepartures(herne, board("2026-11-23"))
        clock = t("2026-11-24", "08:00"); learned.observeDepartures(herne, board("2026-11-24", s2Platform = "4"))
        assertNull(learned.departures(herne, t("2026-11-25", "07:59"), 10).first().platform)
        // The RE3 is missing from two later boards that cover 08:12: it no longer runs.
        clock = t("2026-11-25", "08:00"); learned.observeDepartures(herne, board("2026-11-25", withRe3 = false))
        assertTrue(learned.departures(herne, t("2026-11-26", "07:59"), 10).any { it.lineName == "RE3" })
        clock = t("2026-11-26", "08:00"); learned.observeDepartures(herne, board("2026-11-26", withRe3 = false))
        assertEquals(listOf("S2", "311", "S2"), learned.departures(herne, t("2026-11-27", "07:59"), 10).map { it.lineName })
    }

    @Test fun theAnnualTimetableChangeAsksForANewConfirmationAndOldEntriesFade() = runBlocking {
        val learned = timetable()
        clock = t("2026-12-10", "08:00"); learned.observeDepartures(herne, board("2026-12-10"))
        clock = t("2026-12-11", "08:00"); learned.observeDepartures(herne, board("2026-12-11"))
        assertEquals(4, learned.departures(herne, t("2026-12-11", "07:59"), 10).size)
        // From 13.12. a new timetable applies: what was learned before must be seen again.
        assertTrue(learned.departures(herne, t("2026-12-14", "07:59"), 10).isEmpty())
        clock = t("2026-12-14", "08:00"); learned.observeDepartures(herne, board("2026-12-14"))
        clock = t("2026-12-15", "08:00"); learned.observeDepartures(herne, board("2026-12-15"))
        assertEquals(4, learned.departures(herne, t("2026-12-16", "07:59"), 10).size)
        // Not seen again for six weeks: no longer shown.
        clock = t("2027-01-27", "08:00")
        assertTrue(learned.departures(herne, t("2027-01-27", "07:59"), 10).isEmpty())
        learned.clear()
        assertEquals(0 to 0, learned.counts())
    }

    private fun trip(date: String, origin: Location, delayMinutes: Int = 0, source: String = "VRR"): Trip {
        val walkStart = t(date, "07:48"); val ride = t(date, "07:55"); val arrive = t(date, "08:01")
        return Trip("live-$date", listOf(
            TripSegment("w", origin, herne, walkStart, ride - 60_000, LineType.WALK, "Fußweg", routeShape = listOf(RoutePoint(51.54, 7.21))),
            TripSegment("r", herne, wanne, ride + delayMinutes * 60_000L, arrive + delayMinutes * 60_000L, LineType.SUBURBAN, "S2",
                plannedStartTime = ride, plannedEndTime = arrive, delay = DelayInfo(delayMinutes * 60, delayMinutes * 60),
                departurePlatform = "4", plannedDeparturePlatform = "3", direction = "Recklinghausen Hbf",
                notices = listOf("Bauarbeiten"), realtimeDeparture = true, departureSource = TimeSource.PROGNOSIS,
                stops = listOf(Stopover(herne, null, ride + 60_000, "3", plannedDepartureTime = ride, realtime = true),
                    Stopover(wanne, arrive + 60_000, null, "1", plannedArrivalTime = arrive, realtime = true))),
        ), source, t(date, "07:40"), notices = listOf("Hinweis"))
    }

    @Test fun aSearchedConnectionComesBackOnTheNextWorkdayFromTheSameStart() = runBlocking {
        val learned = timetable()
        val query = JourneyQuery(home, wanne, t("2026-11-23", "07:45"))
        clock = t("2026-11-23", "07:45"); learned.observeJourneys(query, listOf(trip("2026-11-23", home, delayMinutes = 2)))
        // The second day from a GPS fix 60 m away, and a regional plan trip that is never remembered.
        val nearby = home.copy(latitude = 51.5475)
        clock = t("2026-11-24", "07:45"); learned.observeJourneys(query.copy(origin = nearby, time = t("2026-11-24", "07:45")),
            listOf(trip("2026-11-24", nearby), trip("2026-11-24", nearby, source = REGIONAL_TRIP_SOURCE).copy(id = "plan")))
        val wednesday = learned.journeys(query.copy(origin = home.copy(latitude = 51.5460), time = t("2026-11-25", "07:40")))
        assertEquals(1, wednesday.size)
        val ride = wednesday.single().segments.last()
        assertEquals(LEARNED_TRIP_SOURCE, wednesday.single().source)
        assertEquals(t("2026-11-25", "07:55"), ride.startTime)
        assertEquals(ride.plannedStartTime, ride.startTime)
        assertEquals(DelayInfo(), ride.delay)
        assertEquals("3", ride.departurePlatform)
        assertTrue(ride.notices.isEmpty() && wednesday.single().notices.isEmpty() && wednesday.single().segments.all { it.routeShape.isEmpty() })
        assertTrue(ride.stops.all { !it.realtime && it.departureTime == it.plannedDepartureTime })
        // Starting a kilometre away, at another time, or on a Sunday: not offered.
        assertTrue(learned.journeys(query.copy(origin = home.copy(latitude = 51.5560), time = t("2026-11-25", "07:40"))).isEmpty())
        assertTrue(learned.journeys(query.copy(time = t("2026-11-25", "11:00"))).isEmpty())
        assertTrue(learned.journeys(query.copy(time = t("2026-11-29", "07:40"))).isEmpty())
        // The walk now starts where the new search starts; the remembered one kept only its duration.
        val walk = wednesday.single().segments.first()
        assertTrue(walk.isWalk)
        assertEquals(51.5460, walk.origin.latitude!!, 1e-9)
        assertEquals(t("2026-11-25", "07:48"), walk.startTime)
        // The boarding at Herne was remembered as a departure there as well.
        assertEquals(listOf("S2"), learned.departures(herne, t("2026-11-25", "07:50"), 5).map { it.lineName })
        assertEquals(1 to 1, learned.counts())
        // A stop search from Herne Bf itself is another start: the GPS connection is not offered there.
        assertTrue(learned.journeys(query.copy(origin = herne, time = t("2026-11-25", "07:40"))).isEmpty())
    }

    /** A GPS fix or map point is never stored: neither its coordinates, its name nor the leg ID derived from it. */
    @Test fun positionsAtEitherEndAreKeptOnlyAsTheirStop() = runBlocking {
        val learned = timetable()
        val street = Location("Bahnhofstraße 12, Herne", "coord:7.21500:51.54700:WGS84", 51.54700, 7.21500, kind = LocationKind.COORDINATE)
        val point = Location("Standort um 07:41 Uhr", latitude = 51.53321, longitude = 7.16987, kind = LocationKind.COORDINATE)
        fun trip(date: String) = trip(date, street).let { trip -> trip.copy(segments = trip.segments.map { leg ->
            if (leg.isWalk) leg.copy(id = "${street.id}-${herne.id}-1-0", distanceMeters = 520) else leg } + TripSegment("coord:7.16987:51.53321-x", wanne, point,
                t(date, "08:02"), t(date, "08:06"), LineType.WALK, "Fußweg")) }
        val query = JourneyQuery(street, point, t("2026-11-23", "07:45"))
        clock = t("2026-11-23", "07:45"); learned.observeJourneys(query, listOf(trip("2026-11-23")))
        clock = t("2026-11-24", "07:45"); learned.observeJourneys(query.copy(time = t("2026-11-24", "07:45")), listOf(trip("2026-11-24")))
        val db = android.database.sqlite.SQLiteDatabase.openDatabase(java.io.File(app.noBackupFilesDir, "learned-timetable.db").path, null,
            android.database.sqlite.SQLiteDatabase.OPEN_READONLY)
        val stored = db.rawQuery("SELECT origin,origin_lat,origin_lon,origin_reach,destination,dest_lat,dest_lon,dest_reach,trip FROM journey", null).use { c ->
            assertTrue(c.moveToFirst()); (0 until c.columnCount).map { c.getString(it) ?: "" } }
        db.close()
        val text = stored.joinToString("|")
        for (secret in listOf("Bahnhofstraße", "7.215", "51.547", "07:41", "7.1698", "51.5332")) assertFalse("$secret kept: $text", secret in text)
        assertEquals("de:05916:7501", stored[0]); assertEquals("520", stored[3]); assertEquals("320", stored[7])
        // From another fix near the street and to another point near Wanne: offered, with the walks to the new places.
        val near = Location("Aktueller Standort", latitude = 51.5466, longitude = 7.2160, isDevicePosition = true)
        val there = Location("Karte", latitude = 51.5330, longitude = 7.1700, kind = LocationKind.COORDINATE)
        val found = learned.journeys(JourneyQuery(near, there, t("2026-11-25", "07:40"))).single()
        assertEquals(near, found.segments.first().origin)
        assertEquals(there, found.segments.last().destination)
        assertEquals(listOf("S2"), found.segments.filter { !it.isWalk }.map { it.lineName })
    }

    @Test fun clockTimesSurviveTheChangeToWinterTime() = runBlocking {
        val learned = timetable()
        val query = JourneyQuery(home, wanne, t("2026-10-22", "07:45"))
        clock = t("2026-10-22", "07:45"); learned.observeJourneys(query, listOf(trip("2026-10-22", home)))
        clock = t("2026-10-23", "07:45"); learned.observeJourneys(query.copy(time = t("2026-10-23", "07:45")), listOf(trip("2026-10-23", home)))
        // Summer time ends on 25.10.2026; the S2 still leaves at 07:55 on Monday.
        val monday = learned.journeys(query.copy(time = t("2026-10-26", "07:40"))).single()
        assertEquals(t("2026-10-26", "07:55"), monday.segments.last().startTime)
    }

    @Test fun theRegionalPlanComesFirstAndTheSameRideIsNotShownTwice() {
        val plan = Trip("p", listOf(TripSegment("x", herne, wanne, t("2026-11-25", "07:55"), t("2026-11-25", "08:01"), LineType.SUBURBAN, "S2")),
            REGIONAL_TRIP_SOURCE, 0L)
        val same = trip("2026-11-25", home).copy(id = "same", source = LEARNED_TRIP_SOURCE)
        val other = trip("2026-11-25", home).let { t -> t.copy(id = "other", source = LEARNED_TRIP_SOURCE, segments = t.segments.map {
            if (it.isWalk) it else it.copy(lineName = "RE3") }) }
        // Sorted by departure: the remembered connection starts with its walk at 07:48.
        assertEquals(listOf("other", "p"), mergePlannedJourneys(listOf(plan), listOf(same, other)).map { it.id })
    }

    /** The shared board and widget: without a live answer and without a shipped timetable for the station. */
    @Test fun theBoardFallsBackToTheRememberedTimetable() = runBlocking {
        val learned = LearnedTimetable(app)
        val today = LocalDate.now(transitZone)
        val kind = serviceDay(today)
        // Two earlier days of today's kind within this timetable period, seen just now.
        val earlier = generateSequence(today.minusDays(1)) { it.minusDays(1) }
            .filter { serviceDay(it) == kind && timetablePeriod(it) == timetablePeriod(today) }.take(2).toList()
        if (earlier.size < 2) return@runBlocking // just after the annual change there is nothing to learn from yet
        val now = System.currentTimeMillis()
        val minute = java.time.Instant.ofEpochMilli(now).atZone(transitZone).let { it.hour * 60 + it.minute }
        earlier.forEach { day ->
            val planned = day.atStartOfDay(transitZone).plusMinutes(((minute + 10) % 1440).toLong()).toInstant().toEpochMilli()
            learned.observeDepartures(herne, listOf(row("a", "S2", LineType.SUBURBAN, "Dortmund Hbf", planned)))
        }
        val locations = (app as OpenVApp).locations
        locations.addBoardStop(herne); locations.selectBoardStop(herne)
        val offline = object : TransitRepository {
            override val name = "VRR / EFA · NRW"
            override suspend fun locations(query: String) = listOf(herne)
            override suspend fun nearby(latitude: Double, longitude: Double, radiusMeters: Int) = listOf(herne)
            override suspend fun departures(stop: Location): List<Departure> = throw TransitException("Keine Verbindung")
            override suspend fun journeyPage(query: JourneyQuery, cursor: String?) = error("Unused")
            override suspend fun refresh(trip: Trip) = trip
        }
        if (minute + 10 >= 1440) return@runBlocking
        DepartureBoardRepository(locations, { offline }, { false }, RegionalTimetable(app), learned).refresh(force = true, now = now)
        val board = locations.state.first().departureBoard
        assertTrue(board.scheduled && board.learned)
        assertEquals(listOf("S2"), board.departures.map { it.lineName })
    }

    /** Offline search: the remembered connection is shown, together with the failure. */
    @Test fun anOfflineSearchShowsTheRememberedConnection() {
        val learned = LearnedTimetable(app)
        val query = JourneyQuery(herne, wanne, t("2026-11-23", "07:50"))
        runBlocking {
            learned.observeJourneys(query, listOf(trip("2026-11-23", herne)))
            learned.observeJourneys(query.copy(time = t("2026-11-24", "07:50")), listOf(trip("2026-11-24", herne)))
        }
        val unreachable = okhttp3.OkHttpClient.Builder().addInterceptor { throw java.net.UnknownHostException("offline") }.build()
        val locations = (app as OpenVApp).locations
        val holder = androidx.lifecycle.ViewModelStore()
        val vm = AppViewModel(locations, (app as OpenVApp).deviceLocation, TransitProviderFactory(NetworkClient(unreachable) { false }),
            (app as OpenVApp).koin.get(), (app as OpenVApp).koin.get(), dev.ambivalenton.openv.data.preferences.UserPreferencesRepository(locations),
            learned = learned)
        holder.put("vm", vm)
        try {
            // The remembered connection leaves (with its walk) at 07:48: offered for a departure from 07:45.
            vm.search(wanne, t("2026-11-25", "07:45"), TimeMode.DEPARTURE, originOverride = herne)
            val deadline = System.currentTimeMillis() + 20_000
            while (vm.state.value.let { it.trips.loading || it.searchFailure == null }) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
                assertTrue("search answered", System.currentTimeMillis() < deadline)
                Thread.sleep(20)
            }
            val ui = vm.state.value
            assertEquals(FailureKind.OFFLINE, ui.searchFailure?.kind)
            assertTrue(ui.showingRegionalPlan)
            assertEquals(listOf(LEARNED_TRIP_SOURCE), ui.allTrips.map { it.source })
            assertEquals(t("2026-11-25", "07:55"), ui.allTrips.single().segments.last().startTime)
        } finally { holder.clear() }
    }
}

/** Build 131 · in the running app: only answers that were loaded anyway are remembered, and nothing when switched off. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class)
class Build131LearnedFlowTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val herne = Location("Herne Bf", "de:05916:7501", 51.5432, 7.2193, "VRR", LocationKind.STOP)
    private val wanne = Location("Wanne-Eickel Hbf", "de:05916:7590", 51.5317, 7.1659, "VRR", LocationKind.STOP)
    private var requests = 0

    @Before @After fun reset() { runBlocking {
        LearnedTimetable(app).clear()
        (app as OpenVApp).locations.updateSettings { AppSettings() }
    } }

    private fun fixture(name: String) = javaClass.getResource("/$name")!!.readText()
    /** The recorded trip answer is from 25.10.2026 around 13:00. */
    private val recorded = ZonedDateTime.of(2026, 10, 25, 12, 55, 0, 0, transitZone).toInstant().toEpochMilli()

    private fun viewModel(learned: LearnedTimetable): Pair<AppViewModel, androidx.lifecycle.ViewModelStore> {
        // The timetable service answers from recorded EFA responses; every request is counted.
        val client = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            requests++
            val url = chain.request().url.toString()
            val body = when {
                "XML_DM_REQUEST" in url -> fixture("efa-departures.json")
                "XML_TRIP_REQUEST2" in url -> fixture("efa-coordinate-trips.json")
                "XML_STOPFINDER_REQUEST" in url -> fixture("efa-stops.json")
                else -> "{}"
            }
            okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1).code(200).message("Fixture")
                .body(okhttp3.ResponseBody.create("application/json".toMediaTypeOrNull(), body)).build()
        }.build()
        val locations = (app as OpenVApp).locations
        val holder = androidx.lifecycle.ViewModelStore()
        val vm = AppViewModel(locations, (app as OpenVApp).deviceLocation, TransitProviderFactory(NetworkClient(client) { true }),
            (app as OpenVApp).koin.get(), (app as OpenVApp).koin.get(), dev.ambivalenton.openv.data.preferences.UserPreferencesRepository(locations),
            learned = learned)
        holder.put("vm", vm)
        return vm to holder
    }

    private fun await(why: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 20_000
        while (!condition()) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            assertTrue(why, System.currentTimeMillis() < deadline)
            Thread.sleep(20)
        }
    }

    /** Waits until the app has stopped asking (the search keeps loading more connections in the background). */
    private fun quiet() {
        var last = -1; var calm = 0
        val deadline = System.currentTimeMillis() + 30_000
        while (calm < 3) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(700))
            Thread.sleep(30)
            if (requests == last) calm++ else { calm = 0; last = requests }
            assertTrue("requests settle", System.currentTimeMillis() < deadline)
        }
    }

    /** One board and one search; the requests made and what was remembered. */
    private fun session(learn: Boolean): Pair<Int, Pair<Int, Int>> {
        val learned = LearnedTimetable(app)
        runBlocking { learned.clear(); (app as OpenVApp).locations.updateSettings { it.copy(learnTimetable = learn) } }
        requests = 0
        val (vm, holder) = viewModel(learned)
        try {
            await("store ready") { vm.state.value.ready && vm.state.value.store.settings.learnTimetable == learn }
            vm.loadBoard("herne", "Herne Bf", herne)
            await("board loaded") { vm.state.value.boards["herne"]?.rows?.let { !it.loading && it.value != null } == true }
            vm.search(wanne, recorded, TimeMode.DEPARTURE, originOverride = herne)
            await("search shown") { vm.state.value.let { !it.trips.loading && !it.trips.value.isNullOrEmpty() } }
            quiet()
            return requests to runBlocking { learned.stored() }
        } finally { holder.clear() }
    }

    @Test fun onlyLoadedAnswersAreRememberedAndRememberingAsksForNothing() {
        val (withLearning, stored) = session(learn = true)
        val (without, none) = session(learn = false)
        assertTrue("departures and connections remembered: $stored", stored.first > 0 && stored.second > 0)
        assertEquals("switched off nothing is kept", 0 to 0, none)
        // The same number of requests either way: remembering never asks the timetable service.
        assertEquals(without, withLearning)
    }

    @Test fun switchingOffDeletesWhatWasRemembered() {
        val learned = LearnedTimetable(app)
        runBlocking { learned.observeDepartures(herne, listOf(Departure("x", herne, "S2", LineType.SUBURBAN, "Dortmund Hbf",
            System.currentTimeMillis() + 600_000, System.currentTimeMillis() + 600_000, DelayInfo()))) }
        assertEquals(1 to 0, runBlocking { learned.stored() })
        val (vm, holder) = viewModel(learned)
        try {
            await("store ready") { vm.state.value.ready }
            vm.setLearnTimetable(false)
            await("switched off and deleted") { !vm.state.value.store.settings.learnTimetable && runBlocking { learned.stored() } == (0 to 0) }
        } finally { holder.clear() }
    }
}
