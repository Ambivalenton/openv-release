// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.compose.ui.geometry.Offset
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.englishStrings
import dev.ambivalenton.openv.ui.network.*
import dev.ambivalenton.openv.ui.screens.*
import kotlin.math.abs
import kotlin.math.tan
import org.junit.Assert.*
import org.junit.Test

/** Build 166: bends of one radius, ten German network maps and the back key after a design change. */
class Build166Test {
    private fun near(expected: Float, actual: Float, tolerance: Float = 1e-3f) = assertEquals(expected, actual, tolerance)

    @Test fun everyBendIsAnArcOfTheSameRadius() {
        val r = 20f
        // A right angle and a 45° bend with long legs: both arcs have the radius asked for.
        val right = cornerArc(Offset(0f, 0f), Offset(100f, 0f), Offset(100f, 100f), r)!!
        val diagonal = cornerArc(Offset(0f, 0f), Offset(100f, 0f), Offset(200f, 100f), r)!!
        near(r, right.radius); near(r, diagonal.radius)
        // The arc leaves the leg at r·tan(θ/2): a 45° bend takes far less of the straight run than before (it took r).
        near(r, 100f - right.start.x)
        near(r * tan(Math.PI.toFloat() / 8f), 100f - diagonal.start.x)
        // Start and end lie on the legs; the handles point along them, so the line runs straight into the arc.
        near(0f, diagonal.start.y); near(0f, diagonal.control1.y)
        val out = diagonal.end - Offset(100f, 0f); near(out.x, out.y)
        val handle = diagonal.end - diagonal.control2; near(handle.x, handle.y)
        // A short leg limits the arc to half of it, so two bends never overlap.
        val tight = cornerArc(Offset(0f, 0f), Offset(10f, 0f), Offset(10f, 100f), r)!!
        near(5f, 10f - tight.start.x); near(5f, tight.radius)
        // Straight on or no radius: no arc at all.
        assertNull(cornerArc(Offset(0f, 0f), Offset(50f, 0f), Offset(100f, 0f), r))
        assertNull(cornerArc(Offset(0f, 0f), Offset(100f, 0f), Offset(100f, 100f), 0f))
    }

    @Test fun sweepingDesignsBendWideInsteadOfASplineThroughTheCorners() {
        assertTrue(NetworkPlanDesign.MOSCOW.look.bendRadius >= 1.25f)
        assertTrue(NetworkPlanDesign.LISBON.look.bendRadius >= 1.25f)
        assertEquals(NetworkPlanDesign.LONDON.look.corner, NetworkPlanDesign.LONDON.look.bendRadius)
        // The arc's middle lies exactly on the circle: a true arc, no swaying curve.
        val arc = cornerArc(Offset(0f, 0f), Offset(100f, 0f), Offset(200f, 100f), 30f)!!
        fun bezier(t: Float): Offset {
            val u = 1 - t
            return arc.start * (u * u * u) + arc.control1 * (3 * u * u * t) + arc.control2 * (3 * u * t * t) + arc.end * (t * t * t)
        }
        val centre = arc.start + Offset(0f, arc.radius)
        listOf(.25f, .5f, .75f).forEach { t -> assertTrue(abs((bezier(t) - centre).getDistance() - arc.radius) < .05f) }
    }

    @Test fun tenGermanMapsInTheirOwnGroup() {
        val germany = NetworkPlanDesign.entries.filter { it.group == NetworkPlanGroup.GERMANY }
        assertEquals(listOf("HAMBURG", "MUNICH", "FRANKFURT", "COLOGNE", "STUTTGART", "RHINE_RUHR", "HANOVER", "NUREMBERG", "LEIPZIG", "KARLSRUHE"),
            germany.map { it.name })
        germany.forEach { d ->
            assertNotNull(d.name, englishStrings[d.titleKey]); assertNotNull(d.name, englishStrings[d.descriptionKey])
            assertTrue(d.name, d.look.palette!!.size >= 6)
            assertEquals(d.name, d.look.palette!!.size, d.look.palette!!.distinct().size)
        }
        // City names only; every group has a heading in both languages, the own designs stand on top without one.
        assertEquals(listOf(NetworkPlanGroup.OWN, NetworkPlanGroup.CLASSIC, NetworkPlanGroup.UNUSUAL, NetworkPlanGroup.GERMANY),
            NetworkPlanDesign.entries.map { it.group }.distinct())
        assertEquals(NetworkPlanGroup.OWN, NetworkPlanDesign.OPENV.group); assertEquals(NetworkPlanGroup.CLASSIC, NetworkPlanDesign.BERLIN.group)
        assertNull(NetworkPlanGroup.OWN.title)
        NetworkPlanGroup.entries.mapNotNull { it.titleKey }.forEach { assertNotNull(it, englishStrings[it]) }
        assertEquals(NetworkPlanDesign.entries.size, NetworkPlanDesign.entries.map { it.look }.distinct().size)
    }

    @Test fun backLeadsToThePartThatChangedOnlyAfterARealChange() {
        val start = AppSettings()
        val jumps = mutableListOf<DesignArea>()
        val back = DesignBackState().apply { onJump = { jumps += it } }
        back.observe(start, onDesignPage = true)
        // Nothing changed: back goes up through the settings as before.
        assertNull(back.target); assertFalse(back.consume())
        // The board changed: back opens "Abfahrten".
        back.observe(start.copy(board = start.board.copy(design = BoardDesign.entries.last())), true)
        assertEquals(DesignArea.BOARD, back.target)
        // Undone again: no jump.
        back.observe(start, true)
        assertNull(back.target)
        // The latest change decides: plan, then overview.
        back.observe(start.copy(networkPlanDesign = NetworkPlanDesign.HAMBURG), true)
        assertEquals(DesignArea.NETWORK, back.target)
        back.observe(start.copy(networkPlanDesign = NetworkPlanDesign.HAMBURG, overview = start.overview.copy(showDuration = !start.overview.showDuration)), true)
        assertEquals(DesignArea.OVERVIEW, back.target)
        assertTrue(back.consume()); assertEquals(listOf(DesignArea.OVERVIEW), jumps)
        // After the jump the next back is an ordinary one.
        assertNull(back.target)
        // An app design leads to the app's first page; leaving the design pages forgets everything.
        back.observe(start, true); back.observe(start.copy(appTheme = AppTheme.entries.first()), true)
        assertEquals(DesignArea.APP, back.target)
        back.observe(start.copy(appTheme = AppTheme.entries.first()), false)
        assertNull(back.target)
        assertEquals(DesignArea.TIMELINE, changedDesignArea(start, start.copy(timelineTheme = TimelineTheme.entries.last())))
        assertNull(changedDesignArea(start, start.copy(autoRefresh = !start.autoRefresh)))
        assertTrue(SettingsPage.NETWORK_PLAN.isDesign); assertTrue(SettingsPage.DESIGN.isDesign); assertFalse(SettingsPage.SEARCH.isDesign)
    }
}
