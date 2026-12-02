// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.MotionDurationScale
import kotlin.math.roundToInt

/*
 * Build 155 · one calm pace for everything that only decorates: walking prints, the breathing colon of the clock,
 * the settings' pictures, onboarding and hint loops. Android scales every animation by the system's animator speed
 * (a developer option that makers also preset differently), so the same loop ran visibly faster on one phone than on
 * another. Decorative loops now cancel that scale – only "Animationen aus" (scale 0) still switches them off – and run
 * at [CALM_PACE] of their former speed. Functional motion (opening cards, the search, springs on touch) is left alone.
 */

/** Decorative loops run at 80 % of their former speed. */
const val CALM_PACE = .8f

/** The duration to give an infinite transition so it lasts [baseMillis] / [CALM_PACE] of real time on every phone. */
@Composable fun calmDurationMillis(baseMillis: Int): Int {
    val scale by produceState(1f) { value = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f }
    if (scale <= 0f) return baseMillis
    return (baseMillis / CALM_PACE / scale).roundToInt().coerceAtLeast(1)
}
