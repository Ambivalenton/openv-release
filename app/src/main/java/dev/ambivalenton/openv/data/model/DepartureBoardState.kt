// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
// Modified for the Öpen-V 1.0 FOSS release (2026-10-27).

package dev.ambivalenton.openv.data.model

import kotlinx.serialization.Serializable

/** Persisted with the settings so process death never loses the last successful board. */
@Serializable
data class DepartureBoardState(
    val stop: Location? = null,
    val departures: List<Departure> = emptyList(),
    val fetchedAt: Long = 0,
    val presenceAt: Long = 0,
    val configurationKey: String = "",
    val error: String? = null,
    /** H05: the classified cause of [error] (FailureKind name), so the board can say what helps. */
    val errorKind: String? = null,
    /** Board choice (nearest place) this result belongs to; see boardChoiceSignature. */
    val choice: String = "",
    val requestedRows:Int=8,
    /** Build 129: without a live answer the rows continue from the person's local timetable. */
    val scheduled:Boolean=false,
    /** Build 131: those rows come from the remembered timetable (the person's own earlier boards and searches). */
    val learned:Boolean=false,
)

/**
 * Build 170: after this long the nearest stop is looked up again on the next refresh (the person may have
 * moved on). Until then a later position does not move the board, so it never jumps while being read.
 */
const val NEAREST_BOARD_MILLIS = 5L * 60_000

/**
 * Build 159 · the board of the stop nearest to the person, shown instead of the list's board. Build 170: it
 * stays until "Zur Liste" is tapped – the chosen source is remembered in [BoardSettings.nearbySource] – and
 * [startedAt] is when its stop was determined. The widget and the stop list stay as they are.
 */
data class NearestBoard(
    val startedAt: Long,
    val board: DepartureBoardState = DepartureBoardState(),
    val loading: Boolean = true,
)
