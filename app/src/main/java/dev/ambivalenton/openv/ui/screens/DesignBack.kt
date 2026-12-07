// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.screens

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import dev.ambivalenton.openv.data.model.AppSettings

/*
 * Build 166 · the system back key after a change in "Design & Darstellung". Only when the design really differs from the
 * one the person found on entering, back leads straight to the part of the app that changed: the board to "Abfahrten",
 * the plan to "Suchen", the overview to "Übersicht", the bar chart to the results (or "Suchen"), the app design and the
 * typeface to the app's first page. Without a change back keeps going up through the settings as before.
 */

/** The part of the app a design setting belongs to; the first that differs wins (an app design brings its own board). */
enum class DesignArea(val differs: (AppSettings, AppSettings) -> Boolean) {
    APP({ a, b ->
        a.appTheme != b.appTheme || a.appThemeColors != b.appThemeColors || a.themeMode != b.themeMode ||
            a.readability != b.readability || a.fontId != b.fontId || a.accentSeed != b.accentSeed ||
            a.wallpaper != b.wallpaper || a.dayNight != b.dayNight || a.rainbowMode != b.rainbowMode ||
            a.randomThemeOnStart != b.randomThemeOnStart || a.monochrome != b.monochrome
    }),
    BOARD({ a, b -> a.board != b.board }),
    NETWORK({ a, b ->
        a.networkPlanDesign != b.networkPlanDesign || a.networkVehicles != b.networkVehicles ||
            a.networkVehicleSpeed != b.networkVehicleSpeed || a.networkTimeChips != b.networkTimeChips ||
            a.favoriteIconScale != b.favoriteIconScale
    }),
    OVERVIEW({ a, b -> a.overview != b.overview }),
    TIMELINE({ a, b ->
        a.timelineTheme != b.timelineTheme || a.timelineLabelControl != b.timelineLabelControl || a.nowLine != b.nowLine ||
            a.timelineSeed != b.timelineSeed || a.timelinePalettes != b.timelinePalettes ||
            a.timelineLineColors != b.timelineLineColors || a.resultsView != b.resultsView
    });
}

/** The area whose design differs between [before] and [after], or null when nothing of the design changed. */
internal fun changedDesignArea(before: AppSettings, after: AppSettings): DesignArea? =
    DesignArea.entries.firstOrNull { it.differs(before, after) }

/** "Design & Darstellung" and every page below it. */
internal val SettingsPage.isDesign: Boolean get() = this == SettingsPage.DESIGN || parent == SettingsPage.DESIGN

/**
 * One owner for the jump: fed with the settings while a design page is open, asked by the back handlers (the settings
 * page and the design windows over it). The latest change decides where back leads, as long as it still differs from
 * the entry state; a change undone again does not count.
 */
@Stable class DesignBackState {
    private var baseline by mutableStateOf<AppSettings?>(null)
    private var current by mutableStateOf<AppSettings?>(null)
    private var latest by mutableStateOf<DesignArea?>(null)
    /** Set by the app: opens [DesignArea]'s part of the app. */
    var onJump: (DesignArea) -> Unit = {}

    fun observe(settings: AppSettings, onDesignPage: Boolean) {
        if (!onDesignPage) { baseline = null; current = null; latest = null; return }
        val previous = current
        if (baseline == null) baseline = settings
        current = settings
        if (previous != null) changedDesignArea(previous, settings)?.let { latest = it }
    }

    /** Where back leads now, or null for the ordinary way back. */
    val target: DesignArea? get() {
        val start = baseline ?: return null; val now = current ?: return null
        val net = changedDesignArea(start, now) ?: return null
        return latest?.takeIf { it.differs(start, now) } ?: net
    }

    /** Back pressed: jumps when the design changed; false = nothing changed, the caller goes back as usual. */
    fun consume(): Boolean {
        val area = target ?: return false
        baseline = null; current = null; latest = null
        onJump(area)
        return true
    }
}

val LocalDesignBack = staticCompositionLocalOf<DesignBackState?> { null }
