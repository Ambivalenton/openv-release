// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.*
import dev.ambivalenton.openv.rendering.*
import dev.ambivalenton.openv.ui.AppViewModel
import dev.ambivalenton.openv.ui.components.DeparturesFooter
import dev.ambivalenton.openv.ui.components.nearestFractionLeft
import dev.ambivalenton.openv.ui.components.nearestMinutesLeft
import dev.ambivalenton.openv.ui.components.segmentLevels
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import java.io.File
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val T = 1_800_000_000_000L
private val herne = Location("Herne Bf", "de:05916:7501", 51.5432, 7.2193, "VRR", LocationKind.STOP)
private val wanne = Location("Wanne-Eickel Hbf", "de:05916:7590", 51.5317, 7.1659, "VRR", LocationKind.STOP)

private fun row(id: String, line: String, destination: String, planned: Long, time: Long = planned, delay: DelayInfo = DelayInfo(),
    stop: Location = herne, type: LineType = LineType.SUBWAY) =
    Departure(id, stop, line, type, destination, planned, time, delay, "1")

/** Build 159 · pure rules of the departure memory, the board transition and the nearest-stop footer. */
class Build159RulesTest {
    @Test fun rememberedRowsKeepAFreshPrognosisAndForgetAnOldOne() {
        val delayed = row("a", "U35", "Bochum Hbf", T + 40 * 60_000, T + 45 * 60_000, DelayInfo(300, 300))
        val cancelled = row("b", "RE 3", "Hamm (Westf) Hbf", T + 30 * 60_000, delay = DelayInfo(cancelled = true), type = LineType.REGIONAL)
        val past = row("c", "SB 20", "Wanne", T - 5 * 60_000, type = LineType.BUS)
        val entry = RememberedDepartures(herne, listOf(delayed, cancelled, past), T)

        // Five minutes later: the prognosis still counts, a departed row is gone.
        val fresh = rememberedRows(entry, T + 5 * 60_000)!!
        assertEquals(listOf("b", "a"), fresh.departures.map { it.id })
        assertEquals(T + 45 * 60_000, fresh.departures.last().time)
        assertEquals(300, fresh.departures.last().delay.departureSeconds)

        // 25 minutes later: an old delay is no current information – back to the timetable, delay unknown.
        val aged = rememberedRows(entry, T + 25 * 60_000)!!
        val a = aged.departures.single { it.id == "a" }
        assertEquals(T + 40 * 60_000, a.time)
        assertEquals(DelayInfo(), a.delay)
        assertNull("unknown, not punctual", a.delay.departureSeconds)
        // A cancellation stays visible (the safer mistake).
        assertTrue(aged.departures.single { it.id == "b" }.delay.cancelled)
        assertEquals("the stand stays the time of the answer", T, aged.fetchedAt)

        // A day later, before the answer or with nothing ahead: nothing.
        assertNull(rememberedRows(entry, T + DEPARTURE_MEMORY_MILLIS))
        assertNull(rememberedRows(entry, T - 1))
        assertNull(rememberedRows(entry, T + 2 * 60 * 60_000))
    }

    @Test fun aNewAnswerKeepsTheIdentityOfTheSameService() {
        val shown = listOf(row("x1", "U35", "Herne Schloß Strünkede", T + 600_000), row("x2", "SB 20", "Wanne", T + 900_000, type = LineType.BUS))
        // The service answers with other ids, a new delay and slightly different spelling.
        val live = listOf(
            row("y1", "U35", "Herne Schloss Strünkede", T + 620_000, T + 780_000, DelayInfo(160, 160)),
            row("x2", "SB 20", "Wanne", T + 900_000),
            row("y3", "362", "Recklinghausen", T + 1_000_000, type = LineType.BUS),
        )
        val settled = settleDepartures(shown, live)
        assertEquals(listOf("x1", "x2", "y3"), settled.map { it.id })
        assertEquals("the new time is taken over", T + 780_000, settled[0].time)
        assertEquals(160, settled[0].delay.departureSeconds)
        // Nothing shown yet: the answer as it is.
        assertSame(live, settleDepartures(emptyList(), live))
        // Two live rows of the same service never share one identity.
        val twice = settleDepartures(shown.take(1), listOf(row("p", "U35", "Herne Schloß Strünkede", T + 600_000),
            row("q", "U35", "Herne Schloß Strünkede", T + 610_000)))
        assertEquals(2, twice.map { it.id }.distinct().size)
    }

    @Test fun theMemoryIsBoundedAndForgetsJourneys() = runBlocking {
        var clock = T
        val memory = DepartureMemory(now = { clock })
        repeat(20) { i ->
            val stop = Location("Halt $i", "s$i", 51.0 + i / 100.0, 7.0, "VRR", LocationKind.STOP)
            memory.remember(stop, listOf(row("r$i", "U$i", "Ziel", T + 600_000, stop = stop)))
        }
        assertEquals(DEPARTURE_MEMORY_STOPS, memory.count())
        assertNull("the oldest stop went first", memory.recall(Location("Halt 0", "s0", 51.0, 7.0, "VRR", LocationKind.STOP)))
        assertNotNull(memory.recall(Location("Halt 19", "s19", 51.19, 7.0, "VRR", LocationKind.STOP)))

        val many = (0 until 60).map { row("m$it", "U35", "Bochum", T + it * 60_000L) } +
            row("old", "U35", "Bochum", T - 10 * 60_000) +
            row("j", "U35", "Bochum", T + 70 * 60_000).copy(journeyQuery = JourneyQuery(herne, wanne, T))
        memory.remember(herne, many)
        val kept = memory.recall(herne)!!
        assertEquals(DEPARTURE_MEMORY_ROWS, kept.departures.size)
        assertFalse("a departed row is not kept", kept.departures.any { it.id == "old" })
        assertTrue(kept.departures.all { it.journey == null && it.journeyQuery == null })

        // A day later the stop is forgotten; an empty answer forgets it at once.
        clock = T + DEPARTURE_MEMORY_MILLIS
        assertNull(memory.recall(herne))
        clock = T
        memory.remember(herne, emptyList())
        assertNull(memory.recall(herne))
    }

    @Test fun theMemorySurvivesARestartAndIsCleared() = runBlocking {
        val file = File.createTempFile("departures", ".json").apply { delete() }
        try {
            val rows = listOf(row("a", "U35", "Bochum Hbf", T + 600_000, T + 720_000, DelayInfo(120, 120)), row("b", "SB 20", "Wanne", T + 900_000, type = LineType.BUS))
            val first = DepartureMemory(file) { T }
            first.remember(herne, rows)
            first.flush()
            assertTrue(file.isFile)
            val restarted = DepartureMemory(file) { T + 60_000 }
            val back = restarted.recall(herne)!!
            assertEquals(rows, back.departures)
            assertEquals(T, back.fetchedAt)
            restarted.clear()
            assertNull(restarted.recall(herne))
            assertFalse(file.exists())
            // A damaged file is no memory, not a crash.
            file.writeText("{kaputt")
            assertNull(DepartureMemory(file) { T }.recall(herne))
        } finally { file.delete(); File(file.parentFile, file.name + ".tmp").delete() }
    }

    @Test fun aRememberedStopStandsForTheNearestPlaceOnlyWhenItIsTheSame() = runBlocking {
        val memory = DepartureMemory { T }
        memory.remember(herne, listOf(row("a", "U35", "Bochum Hbf", T + 600_000)))
        // About 100 m away: the same name (a platform of it) is the same stop, another name is not.
        val platform = Location("Herne Bf (Bussteig 3)", null, 51.5441, 7.2193, "CATALOG", LocationKind.STOP)
        assertEquals(herne, memory.near(platform, platform.name)?.stop)
        assertNull(memory.near(platform, "Herne Kreuzkirche"))
        // Within 40 m any name.
        val beside = Location("Herne Bahnhofsvorplatz", null, 51.5434, 7.2193, "CATALOG", LocationKind.STOP)
        assertEquals(herne, memory.near(beside, beside.name)?.stop)
        // Far away: nothing.
        assertNull(memory.near(wanne, "Herne Bf"))
    }

    @Test fun aFlapPassesTheCharactersOfItsDrum() {
        fun cell(left: Float, glyph: Char, height: Float = 16f) = BoardCell(BoardCellKind.FLAP, left, 0f, left + 10f, height, glyph = glyph)
        val donors = listOf(1 to cell(100f, '2'), 0 to cell(120f, '3'), 1 to cell(140f, '3', height = 30f))
        assertEquals(listOf(FlapFace(0, 0, 0), FlapFace(1, 100, 0), FlapFace(0, 120, 0), FlapFace(1, 0, 0)),
            flapFaces('1', '4', 0, 0, 10, 16, donors))
        // Without a face of that size the module goes straight on.
        assertEquals(listOf(FlapFace(0, 0, 0), FlapFace(1, 0, 0)), flapFaces('1', '4', 0, 0, 10, 16, emptyList()))
        assertEquals(2, flapFaces('A', 'A', 0, 0, 10, 16, donors).size)
        assertEquals("neighbours on the drum", 2, flapFaces(' ', 'A', 0, 0, 10, 16, donors).size)
        assertEquals("unknown characters", 2, flapFaces('#', 'A', 0, 0, 10, 16, donors).size)
        // A long way never shows more than five faces in between.
        val all = FLAP_DRUM.mapIndexed { i, c -> 1 to cell(200f + i * 12f, c) }
        assertEquals(7, flapFaces('A', 'Z', 0, 0, 10, 16, all).size)
        // The drum turns forward: "9" to "0" goes the long way round, still at most five.
        assertTrue(flapFaces('9', '0', 0, 0, 10, 16, all).size <= 7)
    }

    @Test fun changedBlocksOutsideTheCellsBecomeBands() {
        val cols = 10; val rows = 12
        val grid = BooleanArray(cols * rows)
        fun set(x: Int, y: Int) { grid[y * cols + x] = true }
        set(4, 2); set(5, 3); set(5, 4) // one band (rows 2–4)
        set(1, 9) // another
        val bands = changedBands(grid, BooleanArray(grid.size), cols, rows)
        assertEquals(2, bands.size)
        assertArrayEquals("with one block of margin", intArrayOf(3, 1, 6, 5), bands[0])
        assertArrayEquals(intArrayOf(0, 8, 2, 10), bands[1])
        // Rows one block apart belong together.
        val gap = BooleanArray(cols * rows).also { it[2 * cols + 3] = true; it[4 * cols + 3] = true }
        assertEquals(1, changedBands(gap, BooleanArray(gap.size), cols, rows).size)
        // What the cells already move is not moved twice.
        val covered = BooleanArray(grid.size).also { it[9 * cols + 1] = true }
        assertEquals(1, changedBands(grid, covered, cols, rows).size)
        // A board that changes everywhere moves in at most 40 bands.
        val busy = BooleanArray(10 * 300).also { g -> for (y in 0 until 300 step 3) g[y * 10 + 5] = true }
        assertTrue(changedBands(busy, BooleanArray(busy.size), 10, 300).size <= 40)
    }

    @Test fun litDisplaysGoOutAndLightUpCompletely() {
        for (motion in listOf(BoardMotion.SEGMENT, BoardMotion.VFD, BoardMotion.LCD, BoardMotion.NIXIE)) {
            val (oldStart, newStart, glowStart) = segmentLevels(motion, 0f)
            val (oldEnd, newEnd, glowEnd) = segmentLevels(motion, 1f)
            assertEquals(motion.name, 1f, oldStart, .001f); assertEquals(motion.name, 0f, newStart, .001f); assertEquals(0f, glowStart, .001f)
            assertEquals(motion.name, 0f, oldEnd, .001f); assertEquals(motion.name, 1f, newEnd, .001f); assertEquals(0f, glowEnd, .001f)
            for (i in 0..20) segmentLevels(motion, i / 20f).toList().forEach { assertTrue("$motion $i $it", it in 0f..1.01f) }
        }
        // The LCD ghosts: both digits are partly visible in the middle.
        val (old, new, _) = segmentLevels(BoardMotion.LCD, .5f)
        assertTrue(old > .1f && new > .1f)
    }

    @Test fun theFooterCountsTheMinutesLeft() {
        val until = T + NEAREST_BOARD_MILLIS
        assertEquals(5, nearestMinutesLeft(until, T))
        assertEquals(5, nearestMinutesLeft(until, T + 1_000))
        assertEquals(1, nearestMinutesLeft(until, until - 59_000))
        assertEquals(0, nearestMinutesLeft(until, until))
        assertEquals(0, nearestMinutesLeft(until, until + 10_000))
        assertEquals(1f, nearestFractionLeft(until, T), .0001f)
        assertEquals(.5f, nearestFractionLeft(until, T + NEAREST_BOARD_MILLIS / 2), .0001f)
        assertEquals(0f, nearestFractionLeft(until, until + 1), .0001f)
        assertEquals(T, NearestBoard(until).startedAt)
    }
}

/** Build 159 · the transition is planned on real pictures of the board: only what changed moves, like its hardware. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build159BoardPictureTest {
    private val rows = listOf(
        row("1", "RE 1", "Aachen Hbf", T + 240_000, type = LineType.REGIONAL),
        row("2", "U35", "Herne Schloß Strünkede", T + 420_000, T + 540_000, DelayInfo(120, 120)),
        row("3", "SB 20", "Wanne-Eickel Hbf", T + 600_000, type = LineType.BUS),
    )

    private fun model(design: BoardDesign, shown: List<Departure> = rows, title: String = "Bochum Hbf") =
        boardPresentation(StoredState(settings = AppSettings(board = BoardSettings(design = design))), lightColorScheme(), inApp = true, now = T)
            .copy(title = title, rows = shown, caption = "Stand 14:28", emptyMessage = "–")

    private fun frame(model: BoardPresentation, width: Float = 340f): BoardFrame {
        val (picture, cells) = BoardCellRecorder.capture { BoardRenderer.render(model, width, 240f, 1f) }
        return BoardFrame(picture, cells, boardMotion(model), listOf(model.design, width), model.colors.foreground.toInt(), model.colors.background.toInt())
    }

    @Test fun onlyTheChangedFlapsTurn() {
        val before = frame(model(BoardDesign.SPLIT_FLAP))
        val flaps = before.cells.filter { it.kind == BoardCellKind.FLAP }
        assertTrue("the rows are made of flaps: ${before.cells.size}", flaps.size > 20)
        assertTrue("each flap knows its character", flaps.any { it.glyph == 'A' })
        // The same board again: nothing to move.
        assertNull(planBoardTransition(before, frame(model(BoardDesign.SPLIT_FLAP))))
        // Another design or size is swapped, not animated.
        assertNull(planBoardTransition(before, frame(model(BoardDesign.SPLIT_FLAP), width = 360f)))

        val changed = rows.toMutableList().also { it[2] = it[2].copy(destination = "Wanne-Eickel Hbf", time = T + 780_000, delay = DelayInfo(180, 180)) }
        val after = frame(model(BoardDesign.SPLIT_FLAP, changed))
        val plan = planBoardTransition(before, after)!!
        val turning = plan.units.filter { it.motion == BoardMotion.FLAP }
        assertTrue("the delayed row turns", turning.isNotEmpty())
        assertTrue("only some flaps turn (${turning.size} of ${flaps.size})", turning.size < flaps.size / 2)
        // Every flap starts with the old face and ends with the new one; nothing lasts longer than the limit.
        assertTrue(turning.all { it.faces.first().image == 0 && it.faces.last().image == 1 && it.faces.size in 2..7 })
        assertTrue(plan.total <= BOARD_TRANSITION_MAX_MILLIS + 1f)
        // The first row did not change: no unit touches it.
        val firstRowBottom = flaps.filter { it.glyph == 'A' }.minOf { it.bottom }
        assertTrue(plan.units.none { it.bottom <= firstRowBottom && it.top >= firstRowBottom - 30 && it.motion == BoardMotion.FLAP })
    }

    @Test fun segmentDigitsChangeTheirSegments() {
        val before = frame(model(BoardDesign.SEVEN_SEGMENT))
        assertTrue(before.cells.any { it.kind == BoardCellKind.SEGMENT })
        val changed = rows.toMutableList().also { it[0] = it[0].copy(time = T + 1_440_000, delay = DelayInfo(1200, 1200)) }
        val plan = planBoardTransition(before, frame(model(BoardDesign.SEVEN_SEGMENT, changed)))!!
        assertTrue(plan.units.any { it.motion == BoardMotion.SEGMENT })
        assertNotNull("segments lit in both pictures stay lit", plan.common)
    }

    @Test fun flipDotsTurnOnlyTheChangedDiscs() {
        val before = frame(model(BoardDesign.FLIP_DOT))
        assertTrue(before.cells.any { it.kind == BoardCellKind.DOTS && it.pitch > 0f })
        val after = frame(model(BoardDesign.FLIP_DOT, title = "Herne Bf"))
        val plan = planBoardTransition(before, after)!!
        val discs = plan.units.filter { it.motion == BoardMotion.FLIP_DOT }
        assertTrue(discs.isNotEmpty())
        assertTrue(discs.all { it.dots.isNotEmpty() })
        // A wide field sends its wave faster: the whole board still turns within the limit.
        assertTrue("${plan.total}", plan.total <= BOARD_TRANSITION_MAX_MILLIS + 1f)
    }

    @Test fun nothingIsRecordedOutsideTheAppBoard() {
        // Widgets render without a recording.
        BoardRenderer.render(model(BoardDesign.SPLIT_FLAP), 340f, 240f, 1f).recycle()
        val (_, cells) = BoardCellRecorder.capture { 1 }
        assertTrue(cells.isEmpty())
    }

    @Test fun theNearestBoardNamesItself() {
        val state = StoredState()
        val near = DepartureBoardState(stop = herne, departures = rows, fetchedAt = T - 120_000)
        val shown = boardPresentation(state, lightColorScheme(), inApp = true, now = T, nearest = near)
        assertTrue(shown.title, shown.title.contains("Herne"))
        assertTrue(shown.caption, shown.caption.startsWith("In der Nähe · "))
        assertEquals(rows.map { it.id }, shown.rows.map { it.id })
        // Still searching: its own words, not "add stops" (the list is empty here).
        val searching = boardPresentation(state, lightColorScheme(), inApp = true, now = T, nearest = DepartureBoardState())
        assertEquals("In der Nähe", searching.title)
        assertEquals("Nächste Haltestelle wird gesucht", searching.emptyMessage)
        val loading = boardPresentation(state, lightColorScheme(), inApp = true, now = T, nearest = DepartureBoardState(stop = herne))
        assertTrue(loading.caption, loading.caption.contains("Abfahrten werden geladen"))
    }
}

/** Build 159 · the remembered rows in the running board and the nearest-stop mode of the view model. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE")
class Build159BoardTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Before @After fun reset(): Unit = runBlocking {
        val locations = (app as OpenVApp).locations
        val old = locations.state.first()
        old.boardStops.forEach { locations.removeBoardStop(it) }
        locations.selectBoardStop(null)
        locations.saveDepartureBoard(DepartureBoardState())
        locations.updateSettings { AppSettings() }
    }

    private fun provider(answer: suspend (Location) -> List<Departure>) = object : TransitRepository {
        var asked = 0
        override val name = "VRR / EFA · NRW"
        override suspend fun locations(query: String) = listOf(herne)
        override suspend fun nearby(latitude: Double, longitude: Double, radiusMeters: Int) = listOf(herne)
        override suspend fun departures(stop: Location): List<Departure> { asked++; return answer(stop) }
        override suspend fun journeyPage(query: JourneyQuery, cursor: String?) = error("Unused")
        override suspend fun refresh(trip: Trip) = trip
    }

    @Test fun withoutAnAnswerTheBoardShowsTheRememberedRowsWithTheirStand() = runBlocking {
        val now = System.currentTimeMillis()
        val locations = (app as OpenVApp).locations
        locations.addBoardStop(herne); locations.selectBoardStop(herne)
        val memory = DepartureMemory { now }
        memory.remember(herne, listOf(row("a", "U35", "Bochum Hbf", now + 30 * 60_000, now + 34 * 60_000, DelayInfo(240, 240))), now - 25 * 60_000)
        val offline = provider { throw TransitException("Keine Verbindung") }
        DepartureBoardRepository(locations, { offline }, { false }, memory = memory).refresh(force = true, now = now)
        val board = locations.state.first().departureBoard
        assertNotNull(board.error)
        assertEquals(herne, board.stop)
        assertEquals("the stand of the remembered answer, not now", now - 25 * 60_000, board.fetchedAt)
        val a = board.departures.single()
        // Older than 20 minutes: the planned time, delay unknown.
        assertEquals(now + 30 * 60_000, a.time)
        assertNull(a.delay.departureSeconds)
    }

    @Test fun aLiveAnswerOnlyChangesWhatChanged() = runBlocking {
        val now = System.currentTimeMillis()
        val locations = (app as OpenVApp).locations
        locations.addBoardStop(herne); locations.selectBoardStop(herne)
        val memory = DepartureMemory { now }
        memory.remember(herne, listOf(row("first", "U35", "Bochum Hbf", now + 600_000), row("second", "SB 20", "Wanne", now + 900_000, type = LineType.BUS)), now - 5 * 60_000)
        val live = provider { listOf(row("efa-1", "U35", "Bochum Hbf", now + 600_000, now + 840_000, DelayInfo(240, 240)),
            row("efa-2", "SB 20", "Wanne", now + 900_000, type = LineType.BUS)) }
        DepartureBoardRepository(locations, { live }, { false }, memory = memory).refresh(force = true, now = now)
        val board = locations.state.first().departureBoard
        assertNull(board.error)
        assertEquals(now, board.fetchedAt)
        assertEquals("the shown rows keep their identity", listOf("first", "second"), board.departures.map { it.id })
        assertEquals(now + 840_000, board.departures.first().time)
        assertEquals(1, live.asked)
        // The new answer is what the memory knows now.
        assertEquals(now, memory.recall(herne)!!.fetchedAt)
    }

    @Test fun theNearestStopIsShownFromTheMemoryWithoutARequestAndClosesAgain() {
        val locations = (app as OpenVApp).locations
        // No device position here: the manual start in Herne stands for the person.
        val start = Location("Herne, Bahnhofstraße", null, 51.5435, 7.2197, "OSM", LocationKind.ADDRESS)
        runBlocking { locations.updateSettings { it.copy(originMode = OriginMode.MANUAL, manualOrigin = start) } }
        val catalog = StaticStopCatalog(app)
        val physical = runBlocking { catalog.nearby(51.5435, 7.2197, 1_000, 60) }
            .filter { it.hasCoordinates }.minBy { distanceMeters(start, it) ?: Double.MAX_VALUE }
        val now = System.currentTimeMillis()
        val memory = DepartureMemory()
        runBlocking { memory.remember(physical, listOf(row("m1", "U35", "Bochum Hbf", now + 600_000, stop = physical)), now) }
        var requests = 0
        val client = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            requests++
            okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1).code(500).message("Unused")
                .body(okhttp3.ResponseBody.create("application/json".toMediaTypeOrNull(), "{}")).build()
        }.build()
        val holder = androidx.lifecycle.ViewModelStore()
        val vm = AppViewModel(locations, (app as OpenVApp).deviceLocation, TransitProviderFactory(NetworkClient(client) { true }),
            (app as OpenVApp).koin.get(), (app as OpenVApp).koin.get(), dev.ambivalenton.openv.data.preferences.UserPreferencesRepository(locations),
            stopCatalog = catalog, departureMemory = memory)
        holder.put("vm", vm)
        try {
            vm.toggleNearestBoard()
            val deadline = System.currentTimeMillis() + 20_000
            while (vm.state.value.nearestBoard?.loading != false) {
                shadowOf(Looper.getMainLooper()).idle()
                assertTrue("nearest board loaded", System.currentTimeMillis() < deadline)
                Thread.sleep(20)
            }
            val shown = vm.state.value.nearestBoard!!
            assertEquals(physical, shown.board.stop)
            assertEquals(listOf("m1"), shown.board.departures.map { it.id })
            assertNull(shown.board.error)
            assertEquals("a minute-fresh memory asks nothing", 0, requests)
            // The stop list stays as it was.
            assertTrue(vm.state.value.store.boardStops.isEmpty())
            vm.toggleNearestBoard()
            assertNull(vm.state.value.nearestBoard)
            // At most five minutes.
            vm.openNearestBoard()
            assertNotNull(vm.state.value.nearestBoard)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(NEAREST_BOARD_MILLIS + 1_000))
            assertNull(vm.state.value.nearestBoard)
        } finally { holder.clear() }
    }
}

/** Build 159 · the footer: "In der Nähe" becomes "Zur Liste" and the list button the countdown. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h900dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build159FooterUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun theNearestButtonTurnsIntoTheWayBack() {
        var nearest by mutableStateOf<NearestBoard?>(null)
        var taps = 0; var lists = 0
        compose.setContent {
            OpenVTheme(AppSettings()) { Surface { DeparturesFooter({ lists++ }, nearest) { taps++ } } }
        }
        compose.onNodeWithText("Haltestellen-Liste").assertIsDisplayed()
        compose.onNodeWithTag("footer-nearest").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, taps) }
        compose.onNodeWithTag("footer-stops").performClick()
        compose.runOnIdle { assertEquals(1, lists) }

        val now = System.currentTimeMillis()
        nearest = NearestBoard(until = now + NEAREST_BOARD_MILLIS, startedAt = now)
        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithText("Zur Liste").assertExists()
        compose.onNodeWithTag("footer-nearest-status").assertExists()
        compose.onNodeWithText("noch 5 Min.").assertExists()
        compose.onNodeWithTag("footer-stops").assertDoesNotExist()
        compose.onNodeWithTag("footer-nearest").performClick()
        compose.runOnIdle { assertEquals(2, taps) }

        nearest = null
        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithTag("footer-stops").assertExists()
        compose.onNodeWithTag("footer-nearest-status").assertDoesNotExist()
    }
}
