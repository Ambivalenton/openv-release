// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.app.Application
import android.os.Looper
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.AppViewModel
import dev.ambivalenton.openv.ui.screens.SettingsPage
import dev.ambivalenton.openv.ui.screens.searchSettings
import dev.ambivalenton.openv.ui.screens.settingsPath
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Build 170 · one honest time in the notification, a readable backup that refuses what it cannot restore. */
class Build170TimesTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun at(h: Int, m: Int) = LocalDateTime.of(2026, 11, 9, h, m).atZone(zone).toInstant().toEpochMilli()
    private val a = Location("Essen Hbf", "a", 51.451, 7.014, "TEST")
    private val c = Location("Dortmund Hbf", "c", 51.518, 7.459, "TEST")
    private val home = Location("Ziel", latitude = 51.52, longitude = 7.47, kind = LocationKind.ADDRESS)
    private fun session(trip: Trip) = PinnedJourneySession(favorite = Favorite(label = "Ziel", location = home),
        query = JourneyQuery(a, home, trip.startTime), initialTrip = trip, routing = AppSettings())
    private fun ride(depDelay: Int?, arrDelay: Int?, received: Long?, arrivalSource: TimeSource) = TripSegment("1", a, c,
        at(12, 0) + (depDelay ?: 0) * 60_000L, at(12, 30) + (arrDelay ?: depDelay ?: 0) * 60_000L, LineType.REGIONAL, "RE 1",
        at(12, 0), at(12, 30), DelayInfo(depDelay?.times(60), arrDelay?.times(60)),
        departureSource = if (depDelay != null) TimeSource.PROGNOSIS else TimeSource.PLANNED, arrivalSource = arrivalSource,
        realtimeReceivedAt = received)

    @Test fun aCarriedArrivalIsMarkedApproximateInTheNotificationAndTheBubble() {
        // Five minutes late at the start, no forecast for the arrival: the 12:35 is carried over, not reported.
        val carried = session(Trip("t", listOf(ride(5, null, at(12, 4), TimeSource.UNKNOWN)), "TEST", at(12, 4)))
        val now = at(12, 10)
        val focus = assistantDisplayFocus(PinnedJourneyState(session = carried), now)!!
        assertEquals(at(12, 35), focus.nextTime)
        assertTrue(focusTimeApproximate(carried, focus, now))
        assertTrue(compactPinnedNotification(carried, now, null, focus).text.contains(tr("ca.") + " " + clockTime(at(12, 35))))
        // Reported by the operator: the same time without "ca.".
        val reported = session(Trip("t", listOf(ride(5, 5, at(12, 4), TimeSource.PROGNOSIS)), "TEST", at(12, 4)))
        val exact = assistantDisplayFocus(PinnedJourneyState(session = reported), now)!!
        assertFalse(focusTimeApproximate(reported, exact, now))
        assertFalse(compactPinnedNotification(reported, now, null, exact).text.contains(tr("ca.") + " "))
    }

    @Test fun anOldLiveAnswerIsNamedWithItsTime() {
        val trip = Trip("t", listOf(ride(0, 0, at(11, 30), TimeSource.PROGNOSIS)), "TEST", at(11, 30))
        val old = compactPinnedNotification(session(trip), at(11, 55))
        assertTrue(old.text, old.text.contains(tr("Live-Stand %1\$s", clockTime(at(11, 30)))))
        val fresh = Trip("t", listOf(ride(0, 0, at(11, 50), TimeSource.PROGNOSIS)), "TEST", at(11, 50))
        assertFalse(compactPinnedNotification(session(fresh), at(11, 55)).text.contains(tr("Live-Stand %1\$s", "").trim()))
    }

    @Test fun theSearchPageAndItsRouteAlwaysStay() {
        val stored = AppLayout(hiddenTabs = setOf(HomeTab.SEARCH, HomeTab.DEPARTURES), hiddenBlocks = setOf(PageBlock.SEARCH_ROUTE, PageBlock.SEARCH_TIME))
        val normalized = stored.normalized()
        assertEquals(setOf(HomeTab.DEPARTURES), normalized.hiddenTabs)
        assertEquals(setOf(PageBlock.SEARCH_TIME), normalized.hiddenBlocks)
        assertTrue(HomeTab.SEARCH in AppLayout().withTab(HomeTab.SEARCH, false).visibleTabs)
        assertTrue(AppLayout().withBlock(PageBlock.SEARCH_ROUTE, false).shows(PageBlock.SEARCH_ROUTE))
    }
}

/** Build 170 · eight areas in two groups; search hits lead to the frame that holds the setting. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE")
class Build170SettingsTest {
    @Test fun theRootHoldsEightAreasInTwoGroups() {
        val root = SettingsPage.ROOT.children
        // Build 171: three groups – the app (modes, then design) on top, the journeys, then data and help.
        assertEquals(listOf(SettingsPage.MODES, SettingsPage.DESIGN, SettingsPage.FAVORITES, SettingsPage.TRAVEL, SettingsPage.JOURNEY,
            SettingsPage.DEPARTURES, SettingsPage.SERVICES, SettingsPage.INFO), root)
        assertEquals(listOf("Deine App", "Deine Wege", "Deine Daten & Hilfe"), root.mapNotNull { it.groupKey })
        assertEquals(listOf(SettingsPage.BUILDER, SettingsPage.MODES_MORE), SettingsPage.MODES.children)
        assertEquals(listOf(SettingsPage.SEARCH, SettingsPage.SEARCH_PRIORITY, SettingsPage.WALKING), SettingsPage.TRAVEL.children)
        // Every page is reachable from the root, none sits deeper than two levels.
        SettingsPage.entries.forEach { page -> assertTrue("$page", generateSequence(page) { it.parent }.count() <= 3) }
    }

    @Test fun searchHitsPointToTheirNewHomeAndFrame() {
        val backup = searchSettings("Sicherung").first()
        assertEquals(SettingsPage.SERVICES, backup.page)
        assertEquals("backup", backup.anchor)
        val icons = searchSettings("Größe der Favoriten").first { it.page == SettingsPage.NETWORK_PLAN }
        assertEquals("favorite-icon-size", icons.anchor)
        val bubble = searchSettings("schwebende").first()
        assertEquals(SettingsPage.JOURNEY, bubble.page)
        assertEquals("pinned-bubble", bubble.anchor)
        assertEquals(SettingsPage.DEPARTURES, searchSettings("Umkreis").first().page)
        assertEquals(SettingsPage.JOURNEY, searchSettings("Fahrplanhinweise").first().page)
        assertEquals("Einstellungen › Bedienung & Modi › Gesten & Schnellaktion", settingsPath(SettingsPage.MODES_MORE))
    }
}

/** Build 170 · backup format 2 and what each delete button really removes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE")
class Build170DataTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun reference() = javaClass.getResource("/backup/openv-backup-168.json")!!.readBytes()
    private fun inspect(bytes: ByteArray) = runBlocking { AppBackupCodec.inspect(bytes) }

    @Test fun aBackupFromVersion1246IsRestoredCompletely() {
        val preview = inspect(reference())
        assertEquals(emptyList<String>(), preview.notes)
        val state = preview.document.state
        assertEquals(listOf("home", "work"), state.favorites.map { it.id })
        assertEquals(listOf("Zuhause", "Arbeit"), state.favorites.map { it.label })
        assertEquals(1, state.network.edges.size)
        assertEquals(listOf("Abend"), state.personalThemes.map { it.name })
        assertEquals(600, state.settings.departureRadiusMeters)
        assertTrue(state.settings.ignoreWalking)
        assertEquals(BoardDesign.DOT_MATRIX, state.settings.board.design)
        assertFalse(state.settings.layout.shows(HomeTab.DEPARTURES))
        assertEquals(listOf("fact:de:1"), preview.document.textHistory.map { it.key })
        // An old file names no creator; the import does not invent one.
        assertEquals("", preview.document.appVersion)
    }

    @Test fun aNewBackupNamesItsVersionAndCreatorInReadableFields() {
        val old = inspect(reference()).document
        val bytes = AppBackupCodec.encode(old.state, AppLogo.ORIGINAL, old.textHistory, 1_800_000_000_000L)
        val root = Json.parseToJsonElement(bytes.decodeToString()).jsonObject
        assertEquals(listOf("format", "version", "appVersion", "appBuild", "exportedAt", "state"), root.keys.toList().take(6))
        assertEquals(BACKUP_FORMAT_VERSION, root["version"]!!.jsonPrimitive.int)
        assertEquals(2, BACKUP_FORMAT_VERSION)
        assertEquals(BuildConfig.VERSION_NAME, root["appVersion"]!!.jsonPrimitive.content)
        assertEquals(BuildConfig.VERSION_CODE, root["appBuild"]!!.jsonPrimitive.int)
        assertTrue("readable field names", bytes.decodeToString().contains("\"favorites\""))
        val back = inspect(bytes)
        assertEquals(emptyList<String>(), back.notes)
        assertEquals(old.state.favorites, back.document.state.favorites)
        assertEquals(BuildConfig.VERSION_CODE, back.document.appBuild)
    }

    @Test fun unsuitableFilesAreRefusedBeforeAnythingChanges() {
        val state = inspect(reference()).document.state
        val raw = StateSerializer.json.encodeToString(StoredState.serializer(), state).encodeToByteArray()
        val refused = runCatching { inspect(raw) }.exceptionOrNull()
        assertTrue(refused is BackupFormatException)
        assertTrue(refused!!.message!!.contains("keine Sicherung"))
        listOf("", "{}", "[1,2]", "{\"format\":\"other\",\"version\":1,\"state\":{}}").forEach { text ->
            assertTrue(text, runCatching { inspect(text.encodeToByteArray()) }.exceptionOrNull() is BackupFormatException)
        }
    }

    @Test fun favoritePairsOfVeryOldBackupsAreNamedAndLeftOut() {
        val root = Json.parseToJsonElement(reference().decodeToString()).jsonObject
        val stateWithPairs = JsonObject(root["state"]!!.jsonObject.toMutableMap().apply {
            put("favoritePairs", JsonArray(listOf(JsonObject(mapOf("first" to JsonPrimitive("home"), "second" to JsonPrimitive("work"))))))
        })
        val preview = inspect(JsonObject(root.toMutableMap().apply { put("state", stateWithPairs) }).toString().encodeToByteArray())
        assertTrue(preview.notes.single().contains("Favoritenpaare"))
        assertEquals(2, preview.document.state.favorites.size)
    }

    @Test fun deletingTheHistoryKeepsTheRememberedTimetable() = runBlocking {
        val herne = Location("Herne Bf", "de:05916:7501", 51.5432, 7.2193, "VRR", LocationKind.STOP)
        var clock = 0L
        fun t(date: String, time: String) = ZonedDateTime.of(LocalDate.parse(date), java.time.LocalTime.parse(time), transitZone).toInstant().toEpochMilli()
        fun board(date: String) = listOf(Departure("a", herne, "S2", LineType.SUBURBAN, "Dortmund Hbf", t(date, "08:05"), t(date, "08:05"), DelayInfo(), "3"))
        val learned = LearnedTimetable(app) { clock }
        learned.clear()
        clock = t("2026-11-23", "08:00"); learned.observeDepartures(herne, board("2026-11-23"))
        clock = t("2026-11-24", "08:00"); learned.observeDepartures(herne, board("2026-11-24"))
        assertEquals(1 to 0, learned.counts())
        val locations = (app as OpenVApp).locations
        val unreachable = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1).code(500).message("Unused")
                .body(okhttp3.ResponseBody.create("application/json".toMediaTypeOrNull(), "{}")).build()
        }.build()
        val holder = androidx.lifecycle.ViewModelStore()
        val vm = AppViewModel(locations, (app as OpenVApp).deviceLocation, TransitProviderFactory(NetworkClient(unreachable) { false }),
            (app as OpenVApp).koin.get(), (app as OpenVApp).koin.get(), dev.ambivalenton.openv.data.preferences.UserPreferencesRepository(locations),
            learned = learned)
        holder.put("vm", vm)
        fun settle() = repeat(20) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        try {
            vm.clearHistory(alsoCache = true)
            settle()
            assertEquals("history and cache go, the remembered timetable stays", 1 to 0, learned.counts())
            vm.clearCachedJourneys()
            settle()
            assertEquals(1 to 0, learned.counts())
            // Only its own button removes it.
            vm.clearLearnedTimetable()
            val deadline = System.currentTimeMillis() + 10_000
            while (learned.counts() != (0 to 0)) {
                shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20)
                assertTrue("remembered timetable deleted", System.currentTimeMillis() < deadline)
            }
        } finally { holder.clear(); learned.clear() }
    }
}
