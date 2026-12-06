// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.rendering.*
import dev.ambivalenton.openv.ui.OverviewEntry
import dev.ambivalenton.openv.ui.OverviewUiState
import dev.ambivalenton.openv.ui.components.overviewScreenTitle
import dev.ambivalenton.openv.ui.components.overviewSearching
import dev.ambivalenton.openv.ui.network.vehicleSpeedName
import java.nio.file.Files
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

/** Build 164: a calm overview (no loading line during a check, a display without empty room), slower plan vehicles. */
class Build164Test {
    private val now = 1_800_000_000_000L
    private val here = Location("Aktueller Standort", latitude = 51.5, longitude = 7.2)
    private val home = Location("Zuhause", latitude = 51.53, longitude = 7.25)
    private val favorite = Favorite("home", "Zuhause", home)
    private val query = JourneyQuery(here, home, now)

    @Test fun aCheckInTheBackgroundIsNotSearchingWhileConnectionsAreShown() {
        val trip = overviewTestTrip(query)
        val shown = OverviewEntry(favorite, 0, query, trip, loading = true)
        val empty = OverviewEntry(favorite, 0, query, null, loading = true)
        assertFalse(overviewSearching(OverviewUiState(listOf(shown), loading = true, ready = true)))
        assertFalse(overviewSearching(OverviewUiState(listOf(shown, empty.copy(favorite = favorite.copy(id = "b"))), loading = true, ready = true)))
        assertTrue(overviewSearching(OverviewUiState(listOf(empty), loading = true, ready = true)))
        assertTrue(overviewSearching(OverviewUiState(emptyList(), loading = true, ready = true)))
        assertFalse(overviewSearching(OverviewUiState(listOf(empty.copy(loading = false)), loading = false, ready = true)))
    }

    @Test fun theDisplayHeadingLeavesOutWhatIsKnownAnyway() {
        assertEquals("Stadtmitte (Recklinghausen)",
            overviewScreenTitle(Location("Stadtmitte (Recklinghausen), Kunibertistraße 3", city = "Recklinghausen")))
        assertEquals("Stadtmitte", overviewScreenTitle(Location("Recklinghausen, Stadtmitte", city = "Recklinghausen")))
        assertEquals("Recklinghausen Hbf", overviewScreenTitle(Location("Recklinghausen Hbf", city = "Recklinghausen")))
        // Nothing but the place: the name stays.
        assertEquals("Recklinghausen", overviewScreenTitle(Location("Recklinghausen", city = "Recklinghausen")))
    }

    @Test fun aDisplayWithFewRowsEndsWithItsLastRow() {
        val t = now
        val rows = listOf(Departure("1", here, "SB20", LineType.BUS, "Zuhause", t, t, DelayInfo(), null))
        val notes = listOf(listOf(BoardNoteLine(listOf(BoardNote.Words("Recklinghausen Hbf"))), BoardNoteLine(listOf(BoardNote.Words("36 min")))))
        val model = BoardPresentation("Stadtmitte", rows, BoardDesign.DOT_MATRIX, BoardColors(0xffffaa00, 0xff000000, 0xffffaa00), "", "",
            fitRows = true, notes = notes, noteLines = 2)
        for (width in listOf(180f, 260f, 340f)) {
            val height = model.fittedHeight(width, 1f)
            // It was raised to 220 dp before; one row with two detail lines now needs far less.
            assertTrue("$width: $height", height < 180f)
            val layout = model.layout(width, height, 1f)
            assertTrue(layout.rows >= 1)
            val left = height - layout.padding * 2 - layout.header - layout.footer - layout.rowHeight
            assertTrue("$width: $left", left in 0f..2f)
        }
    }

    @Test fun theSavedOverviewOutlastsHalfAnHourWhileItsAnswersAreKept() = runBlocking {
        val file = Files.createTempDirectory("openv164").toFile().resolve("overview-v1.json")
        val repo = OverviewRepository({ OverviewTestProvider() }, file) { now }
        repo.saveOverview(OverviewSnapshot("routing", now, here, true, null, listOf(OverviewSavedRow("home", query, overviewTestTrip(query)))))
        repo.flush()
        assertNotNull(OverviewRepository({ OverviewTestProvider() }, file) { now + 2 * 60 * 60_000L }.savedOverview())
        assertNull(OverviewRepository({ OverviewTestProvider() }, file) { now + OVERVIEW_AHEAD_MILLIS }.savedOverview())
    }

    @Test fun planVehiclesMoveSlowerAtBothEnds() {
        assertEquals(.12f, NETWORK_VEHICLE_SPEEDS.start, 1e-6f)
        assertEquals(1.6f, NETWORK_VEHICLE_SPEEDS.endInclusive, 1e-6f)
        // A speed stored by an older version is brought into the new range; the default stays "Normal".
        assertEquals(1.6f, AppSettings(networkVehicleSpeed = 2.5f).shownVehicleSpeed, 1e-6f)
        assertEquals(.12f, AppSettings(networkVehicleSpeed = 0f).shownVehicleSpeed, 1e-6f)
        assertEquals(tr("Normal"), vehicleSpeedName(1f))
        assertEquals(tr("Gemächlich"), vehicleSpeedName(.12f))
        assertEquals(tr("Schnell"), vehicleSpeedName(1.6f))
    }

    @Test fun boardDesignsStandInGroupsByKindAndTheScreensFollowThatOrder() {
        val grouped = boardDesignGroups.flatMap { it.designs }
        assertEquals(grouped.size, grouped.toSet().size)
        assertEquals(grouped, supportedBoardDesigns)
        assertTrue(boardDesignGroups.all { it.designs.isNotEmpty() })
        assertEquals(listOf(BoardDesign.APP_INTEGRATED, BoardDesign.APP_THEME, BoardDesign.MATERIAL), boardDesignGroups.first().designs)
        // The overview's screens and the quiet choice keep the same order, with nothing added or lost.
        for (list in listOf(OVERVIEW_SCREENS, quietBoardDesigns)) {
            assertEquals(list.sortedBy { supportedBoardDesigns.indexOf(it) }, list)
            assertTrue(list.all { it in supportedBoardDesigns })
        }
        assertEquals(11, OVERVIEW_SCREENS.size)
        assertEquals(BoardDesign.MATERIAL, OVERVIEW_SCREENS.first())
    }

    @Test fun thePreviewIsThePageShrunkWholeInItsProportions() {
        // A 392 × 700 dp page on a 330 dp tall stage: shrunk by height, its proportions kept.
        val scale = dev.ambivalenton.openv.ui.screens.overviewMiniatureScale(392f, 700f, 350f, 330f)
        assertEquals(330f / 700f, scale, 1e-5f)
        assertEquals(392f / 700f, (392f * scale) / (700f * scale), 1e-5f)
        // A wide page on a narrow stage is limited by the width; a small page is never enlarged.
        assertEquals(.5f, dev.ambivalenton.openv.ui.screens.overviewMiniatureScale(800f, 400f, 400f, 330f), 1e-5f)
        assertEquals(1f, dev.ambivalenton.openv.ui.screens.overviewMiniatureScale(100f, 100f, 400f, 330f), 0f)
        assertEquals(1f, dev.ambivalenton.openv.ui.screens.overviewMiniatureScale(0f, 100f, 400f, 330f), 0f)
    }
}
