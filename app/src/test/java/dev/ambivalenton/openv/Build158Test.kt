// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.*
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

/** Build 158: connections and weather at once from the device, a request that outlives a restart, the tab jump. */
class Build158Test {
    private val now = 1_800_000_000_000L
    private val here = Location("Aktueller Standort", latitude = 51.5, longitude = 7.2)
    private val target = Location("Zuhause", latitude = 51.53, longitude = 7.25)

    private fun query(time: Long, origin: Location = here) = JourneyQuery(origin, target, time)

    private fun trip(id: String, start: Long, origin: Location = here) = Trip(id,
        listOf(TripSegment("leg-$id", origin, target, start, start + 1_200_000, LineType.BUS, "SB20")), "Test", start)

    private fun tempFile(): File = Files.createTempDirectory("openv158").toFile().resolve("overview-v1.json")

    private suspend fun until(timeout: Long = 5_000, condition: suspend () -> Boolean) {
        val end = System.currentTimeMillis() + timeout
        while (!condition()) {
            check(System.currentTimeMillis() < end) { "condition not reached" }
            withContext(Dispatchers.IO) { Thread.sleep(20) }
        }
    }

    // --- Tab jump --------------------------------------------------------------------------------

    @Test fun anOuterTabJumpShowsStartAndTargetAsNeighboursAndHidesTheMiddle() {
        val jump = SkipJump(0, 2)
        // Visible offset of a page in widths = (page - position) + shift.
        fun visible(page: Int, position: Float) = (page - position) + skipJumpPlacement(jump, page, position)!!.shift
        for (position in listOf(0f, .5f, 1f, 1.5f, 2f)) {
            val progress = position / 2f
            assertEquals(-progress, visible(0, position), 1e-4f)
            assertEquals(1f - progress, visible(2, position), 1e-4f)
            assertTrue(skipJumpPlacement(jump, 1, position)!!.hidden)
        }
        assertEquals(0f, skipJumpPlacement(jump, 2, 2f)!!.distance, 1e-4f)
        assertEquals(1f, skipJumpPlacement(jump, 2, 0f)!!.distance, 1e-4f)
        // Backwards: the left page arrives from the left.
        val back = SkipJump(2, 0)
        assertEquals(-1f, (0 - 2f) + skipJumpPlacement(back, 0, 2f)!!.shift, 1e-4f)
        assertEquals(0f, (0 - 0f) + skipJumpPlacement(back, 0, 0f)!!.shift, 1e-4f)
        assertNull(skipJumpPlacement(null, 1, 1f))
        assertNull(skipJumpPlacement(SkipJump(1, 1), 1, 1f))
    }

    // --- Overview cache --------------------------------------------------------------------------

    @Test fun anEarlierAnswerStandsInWithTheNextConnectionsWithoutAnotherRequest() = runBlocking {
        var clock = now
        val provider = OverviewTestProvider().apply {
            response = { q, _ -> JourneyPage(listOf(trip("a", q.time + 120_000), trip("b", q.time + 720_000), trip("c", q.time + 1_320_000))) }
        }
        val repo = OverviewRepository({ provider }) { clock }
        val settings = AppSettings()
        assertEquals("a", repo.next(query(now), settings)?.id)
        clock = now + 5 * 60_000
        // "a" has left: the stand-in is the next connection of the same answer, and nothing is requested.
        assertEquals("b", repo.standIn(query(clock), settings)?.trip?.id)
        assertEquals(1, provider.queries.size)
        // A measured start that moved 100 m is the same request; 1 km is not; a stop is never mixed with a point.
        val moved = here.copy(latitude = 51.5009)
        assertEquals("b", repo.standIn(query(clock, moved), settings)?.trip?.id)
        assertNull(repo.standIn(query(clock, here.copy(latitude = 51.51)), settings))
        assertNull(repo.standIn(query(clock, here.copy(id = "de:05913:1", kind = LocationKind.STOP)), settings))
        // Build 163: an answer stands in up to three hours (while its connections are ahead); older: no stand-in.
        clock = now + OVERVIEW_AHEAD_MILLIS
        assertNull(repo.standIn(query(clock), settings))
    }

    @Test fun savedAnswersComeBackAfterARestartButNeverReplaceTheNextRequest() = runBlocking {
        val file = tempFile()
        val provider = OverviewTestProvider().apply {
            response = { q, _ -> JourneyPage(listOf(trip("old", q.time + 120_000), trip("later", q.time + 900_000))) }
        }
        val settings = AppSettings()
        val first = OverviewRepository({ provider }, file) { now }
        first.next(query(now), settings)
        val snapshot = OverviewSnapshot("routing", now, here, false, null,
            listOf(OverviewSavedRow("home", query(now), trip("old", now + 120_000))))
        first.saveOverview(snapshot)
        first.flush()
        assertTrue(file.isFile)
        delay(1_300) // the debounced write of the first process is done before the "restart"

        val after = OverviewTestProvider().apply { response = { q, _ -> JourneyPage(listOf(trip("live", q.time + 300_000))) } }
        val second = OverviewRepository({ after }, file) { now + 30_000 }
        val saved = requireNotNull(second.savedOverview())
        assertEquals(now, saved.savedAt)
        assertEquals(listOf("home" to "old"), saved.rows.map { it.favoriteId to it.trip.id })
        val standIn = requireNotNull(second.standIn(query(now + 30_000), settings))
        assertEquals("old", standIn.trip.id)
        assertTrue(standIn.restored)
        // Thirty seconds old, but read from the device: the overview still asks.
        assertEquals("live", second.next(query(now + 30_000), settings)?.id)
        assertEquals(1, after.queries.size)

        second.clear()
        assertFalse(file.exists())
        assertNull(second.savedOverview())
    }

    @Test fun departedTripsAndOldAnswersAreNotWrittenToTheDevice() = runBlocking {
        val file = tempFile()
        var clock = now
        val provider = OverviewTestProvider().apply {
            response = { q, _ -> JourneyPage(listOf(trip("soon", q.time + 60_000), trip("next", q.time + 3_000_000))) }
        }
        val repo = OverviewRepository({ provider }, file) { clock }
        repo.next(query(now), AppSettings())
        delay(1_300)
        clock = now + 25 * 60_000
        repo.flush()
        val text = file.readText()
        assertFalse(text.contains("\"soon\""))
        assertTrue(text.contains("\"next\""))
        // Build 163: an answer is kept up to three hours while its connections are ahead.
        clock = now + 31 * 60_000
        repo.flush()
        assertTrue(file.readText().contains("\"next\""))
        clock = now + OVERVIEW_AHEAD_MILLIS
        repo.flush()
        assertFalse(file.readText().contains("\"next\""))
        // A broken file is ignored, not a crash.
        file.writeText("{kaputt")
        assertNull(OverviewRepository({ provider }, file) { now }.standIn(query(now), AppSettings()))
    }

    @Test fun sameOverviewRequestIgnoresTimeAndSmallMovesOnly() {
        assertTrue(sameOverviewRequest(query(now), query(now + 600_000)))
        assertTrue(sameOverviewRequest(query(now), query(now, here.copy(longitude = 7.2014))))
        assertFalse(sameOverviewRequest(query(now), query(now).copy(products = setOf(LineType.BUS))))
        assertFalse(sameOverviewRequest(query(now), query(now).copy(destination = target.copy(latitude = 51.6))))
        val manual = Location("Bochum Hbf", id = "de:05911:5000")
        assertTrue(sameOverviewStart(manual, manual))
        assertFalse(sameOverviewStart(manual, manual.copy(id = "de:05911:5001")))
    }

    // --- Weather ---------------------------------------------------------------------------------

    private fun forecast(fromSeconds: Long, hours: Int, temperature: Double): String {
        val times = (0 until hours).map { fromSeconds + it * 3_600L }
        return buildJsonObject {
            put("timezone", "Europe/Berlin")
            putJsonObject("hourly") {
                putJsonArray("time") { times.forEach { add(it) } }
                putJsonArray("temperature_2m") { times.forEach { _ -> add(temperature) } }
                putJsonArray("weather_code") { times.forEach { _ -> add(3) } }
                putJsonArray("is_day") { times.forEach { _ -> add(1) } }
            }
        }.toString()
    }

    @Test fun aSavedForecastIsShownAtOnceAndRenewedInTheBackground() = runBlocking {
        val server = MockWebServer(); server.start()
        try {
            val hour = now / 3_600_000 * 3_600
            server.enqueue(MockResponse().setBody(forecast(hour - 3_600, 80, 11.0)))
            server.enqueue(MockResponse().setBody(forecast(hour - 3_600, 80, 14.0)))
            val file = tempFile().resolveSibling("weather-v1.json")
            var clock = now
            val repo = WeatherRepository(NetworkClient(OkHttpClient()), server.url("/v1/forecast"), { clock }, file)
            val arrival = now + 2 * 3_600_000
            assertEquals(11.0, repo.atArrival(target, arrival)!!.temperatureC, 0.0)
            clock = now + 10 * 60_000
            assertEquals(11.0, repo.atArrival(target, arrival)!!.temperatureC, 0.0)
            assertEquals(1, server.requestCount)
            // Forty minutes later: the saved forecast at once, a new one in the background.
            clock = now + 40 * 60_000
            assertEquals(11.0, repo.atArrival(target, arrival)!!.temperatureC, 0.0)
            until { server.requestCount == 2 }
            until { repo.atArrival(target, arrival)?.temperatureC == 14.0 }
            assertEquals(2, server.requestCount)
            // After a restart the forecast comes from the device without a request.
            until { file.isFile && file.readText().contains("14.0") }
            val restarted = WeatherRepository(NetworkClient(OkHttpClient()), server.url("/v1/forecast"), { clock + 60_000 }, file)
            assertEquals(14.0, restarted.atArrival(target, arrival)!!.temperatureC, 0.0)
            assertEquals(2, server.requestCount)
        } finally { server.shutdown() }
    }

    @Test fun aFailedRenewalKeepsTheOlderForecastAndPauses() = runBlocking {
        val server = MockWebServer(); server.start()
        try {
            val hour = now / 3_600_000 * 3_600
            server.enqueue(MockResponse().setBody(forecast(hour - 3_600, 80, 9.0)))
            server.enqueue(MockResponse().setResponseCode(500))
            var clock = now
            val repo = WeatherRepository(NetworkClient(OkHttpClient()), server.url("/v1/forecast"), { clock })
            val arrival = now + 3_600_000
            assertEquals(9.0, repo.atArrival(target, arrival)!!.temperatureC, 0.0)
            clock = now + 45 * 60_000
            assertEquals(9.0, repo.atArrival(target, arrival)!!.temperatureC, 0.0)
            until { server.requestCount == 2 }
            Thread.sleep(200)
            assertEquals(9.0, repo.atArrival(target, arrival)!!.temperatureC, 0.0)
            Thread.sleep(200)
            assertEquals(2, server.requestCount)
            // Older than three hours: never shown as current weather.
            clock = now + WEATHER_STALE_MILLIS + 60_000
            server.enqueue(MockResponse().setResponseCode(500))
            assertNull(repo.atArrival(target, arrival + WEATHER_STALE_MILLIS))
        } finally { server.shutdown() }
    }

    @Test fun savedForecastsKeepOnlyTheComingHours() {
        val root = Json.parseToJsonElement(forecast(1_000_000, 10, 5.0))
        val trimmed = trimmedForecast(root, 1_000_000 + 2 * 3_600, 1_000_000 + 4 * 3_600)
        val hourly = trimmed.jsonObject["hourly"]!!.jsonObject
        assertEquals(listOf(1_007_200L, 1_010_800L, 1_014_400L), hourly["time"]!!.jsonArray.map { it.jsonPrimitive.long })
        assertEquals(3, hourly["temperature_2m"]!!.jsonArray.size)
        assertEquals("Europe/Berlin", trimmed.jsonObject["timezone"]!!.jsonPrimitive.content)
        assertSame(root, trimmedForecast(root, 0, Long.MAX_VALUE))
    }

    // --- Network ---------------------------------------------------------------------------------

    @Test fun aRestartedLoadJoinsTheRequestThatIsStillRunning() = runBlocking {
        val server = MockWebServer(); server.start()
        try {
            server.enqueue(MockResponse().setBody("{\"value\":1}").setBodyDelay(400, TimeUnit.MILLISECONDS))
            val network = NetworkClient(OkHttpClient())
            val first = async(Dispatchers.IO) { network.get(server.url("/same")) }
            until { server.requestCount == 1 }
            first.cancelAndJoin()
            // The same screen asks again a moment later (new position, tab back and forth).
            assertEquals("{\"value\":1}", network.get(server.url("/same")).toString())
            assertEquals(1, server.requestCount)
        } finally { server.shutdown() }
    }

    @Test fun anAbandonedRequestIsDroppedAfterTheShortLinger() = runBlocking {
        val server = MockWebServer(); server.start()
        try {
            server.enqueue(MockResponse().setBody("{\"value\":1}").setBodyDelay(3, TimeUnit.SECONDS))
            server.enqueue(MockResponse().setBody("{\"value\":2}"))
            val network = NetworkClient(OkHttpClient())
            val first = async(Dispatchers.IO) { network.get(server.url("/slow")) }
            until { server.requestCount == 1 }
            first.cancelAndJoin()
            delay(REQUEST_LINGER_MILLIS + 500)
            assertEquals("{\"value\":2}", withTimeout(5_000) { network.get(server.url("/slow")) }.toString())
            assertEquals(2, server.requestCount)
        } finally { server.shutdown() }
    }
}
