// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.runtime.Composable
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.theme.LocalAppSettings

/**
 * Planermodus without motion ("Bewegung reduzieren" or animations off in Android): the route editor and its map
 * snap instead of springing. Build 133 replaced the former field pair and its swap button with [PlannerRouteEditor].
 */
@Composable fun plannerMotionCalm(): Boolean = LocalAppSettings.current.reduceMotion ||
    !android.animation.ValueAnimator.areAnimatorsEnabled()
