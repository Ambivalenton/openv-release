// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import kotlin.math.abs
import kotlin.math.sign

/** Build 158: a tap from page [from] to a page at least two places away (the outer pages of three). */
internal data class SkipJump(val from: Int, val to: Int)

/**
 * Where a page is drawn during a [SkipJump]: [shift] in page widths added to its place in the pager,
 * [distance] from the middle of the screen (0 = in view, 1 = one page away) and [hidden] for the
 * pages in between. Start and target page move as neighbours, so the pager's whole way is shown
 * as one page change; the pages in between stay invisible.
 */
internal data class SkipPlacement(val shift: Float, val distance: Float, val hidden: Boolean)

/**
 * [position] is the pager's position (current page plus offset). Null without a jump: every page
 * keeps its place. The progress is not clamped above 1, so the spring's small overshoot remains.
 */
internal fun skipJumpPlacement(jump: SkipJump?, page: Int, position: Float): SkipPlacement? {
    if (jump == null || jump.from == jump.to) return null
    val direction = (jump.to - jump.from).toFloat().sign
    val progress = (position - jump.from) / (jump.to - jump.from)
    return when (page) {
        jump.from -> SkipPlacement(-direction * progress - (jump.from - position), abs(progress).coerceIn(0f, 1f), false)
        jump.to -> SkipPlacement(direction * (1f - progress) - (jump.to - position), abs(1f - progress).coerceIn(0f, 1f), false)
        else -> SkipPlacement(0f, 1f, true)
    }
}
