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

/** Build 159: "In der Nähe" shows this board for at most five minutes, independent of the stop list. */
const val NEAREST_BOARD_MILLIS = 5L * 60_000

/**
 * Build 159 · the board of the stop nearest to the person, shown instead of the list's board until
 * [until] or until "Zur Liste" is tapped. Held by the screen's view model only: the widget and the
 * stop list stay as they are.
 */
data class NearestBoard(
    val until: Long,
    val startedAt: Long = until - NEAREST_BOARD_MILLIS,
    val board: DepartureBoardState = DepartureBoardState(),
    val loading: Boolean = true,
)
