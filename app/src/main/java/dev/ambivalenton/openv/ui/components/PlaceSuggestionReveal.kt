// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How many suggestions stay in view above the keyboard while a place is typed. */
internal const val VISIBLE_SUGGESTIONS = 3

/** The keyboard and the layout settle this long before the field is checked (one keyboard frame restarts the wait). */
private const val REVEAL_SETTLE_MILLIS = 120L

/**
 * Build 137 · keeps a place field with its first [VISIBLE_SUGGESTIONS] suggestions above the keyboard.
 *
 * Before, the first suggestion was brought into view once; when the keyboard finished sliding in afterwards, or the
 * hint "Wähle einen Ort …" pushed the list down, the suggestions ended up under the keyboard. Now the field checks
 * again whenever the keyboard settles or its suggestions change, and only then: scrolling the page by hand is left
 * alone. If field and three suggestions do not fit, the suggestions win (the field may move up out of view).
 */
@Stable internal class PlaceSuggestionReveal {
    val requester = BringIntoViewRequester()
    private var columnTop by mutableFloatStateOf(0f)
    private var columnWidth by mutableIntStateOf(0)
    private var columnHeight by mutableIntStateOf(0)
    /** The lowest point of the field that is not cut off by a list, a sheet or the window. */
    private var visibleBottom by mutableFloatStateOf(Float.MAX_VALUE)
    private var boxTop by mutableFloatStateOf(Float.NaN)
    private var boxHeight by mutableIntStateOf(0)
    /** Bottom edges of the first suggestions inside the list (not moved by scrolling the list). */
    private val rowBottoms = mutableStateListOf(0f, 0f, 0f)

    fun column(coordinates: LayoutCoordinates) {
        columnTop = coordinates.positionInWindow().y
        columnWidth = coordinates.size.width
        columnHeight = coordinates.size.height
        visibleBottom = coordinates.boundsInWindow().bottom
    }

    fun box(coordinates: LayoutCoordinates?) {
        boxTop = coordinates?.positionInWindow()?.y ?: Float.NaN
        boxHeight = coordinates?.size?.height ?: 0
    }

    fun row(index: Int, coordinates: LayoutCoordinates) {
        if (index in rowBottoms.indices) rowBottoms[index] = coordinates.positionInParent().y + coordinates.size.height
    }

    /** The height of the first [count] suggestions; the list is never cut shorter than that. */
    fun rowsHeight(count: Int): Float = if (count <= 0) 0f else rowBottoms[min(count, VISIBLE_SUGGESTIONS) - 1]

    /** The bottom of what has to be seen, measured from the top of the field: the third suggestion, or the whole field. */
    fun wantedBottom(count: Int): Float {
        if (count <= 0 || boxTop.isNaN()) return columnHeight.toFloat()
        val inBox = min(boxHeight.toFloat(), rowsHeight(count)).takeIf { it > 0f } ?: boxHeight.toFloat()
        return (boxTop - columnTop + inBox).coerceIn(0f, columnHeight.toFloat())
    }

    /** True while the wanted part reaches below the visible area or the keyboard's top edge. */
    fun hidden(count: Int, keyboardTop: Float): Boolean = columnTop + wantedBottom(count) > min(visibleBottom, keyboardTop) + 1f

    suspend fun reveal(count: Int, keyboardTop: Float) {
        if (!hidden(count, keyboardTop) || columnWidth == 0) return
        val wanted = wantedBottom(count)
        // A host that does not shrink above the keyboard (its list runs on underneath) is asked for that much more.
        val under = max(0f, visibleBottom - keyboardTop)
        val width = columnWidth.toFloat()
        requester.bringIntoView(Rect(0f, 0f, width, wanted + under))
        // Too little room for field and suggestions: the suggestions come first.
        if (hidden(count, keyboardTop)) requester.bringIntoView(Rect(0f, wanted + under - 1f, width, wanted + under))
    }
}

/** The field column's part: where to bring into view and where the field stands. */
internal fun Modifier.placeSuggestionReveal(reveal: PlaceSuggestionReveal): Modifier =
    bringIntoViewRequester(reveal.requester).onGloballyPositioned(reveal::column)

/**
 * Watches the keyboard and the suggestions of one field. [active] is read inside a snapshot (focused and something to
 * show); [count] is the number of suggestions shown.
 */
@Composable internal fun PlaceSuggestionRevealEffect(reveal: PlaceSuggestionReveal, active: () -> Boolean, count: () -> Int) {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val view = LocalView.current
    LaunchedEffect(reveal, ime, density, view) {
        snapshotFlow {
            if (!active()) null
            else Triple(ime.getBottom(density), min(count(), VISIBLE_SUGGESTIONS), reveal.wantedBottom(count()).roundToInt())
        }.distinctUntilChanged().collectLatest { key ->
            if (key == null) return@collectLatest
            delay(REVEAL_SETTLE_MILLIS)
            val keyboardTop = (view.rootView.height - ime.getBottom(density)).toFloat()
            reveal.reveal(key.second, keyboardTop)
        }
    }
}
