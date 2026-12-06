// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Fewest translucent copies; six give a soft edge on the small favourite shapes. */
internal const val SHAPE_SHADOW_STEPS = 6
/** Opacity in the core of the shadow, shared evenly by the copies. */
internal const val SHAPE_SHADOW_ALPHA = .26f

/** Build 162 · one copy of a [shapeShadow]: how much it is stretched on each axis and how opaque it is. */
internal data class ShadowCopy(val scaleX: Float, val scaleY: Float, val alpha: Float)

/**
 * Build 162 · the copies of a shadow under a shape of [width] × [height] px lifted by [lift] px (pure, unit-tested).
 * Every copy reaches equally far beyond all four edges – a wide, flat display no longer throws a shadow far to its
 * sides – and there is about one copy per 1.5 px of reach, so a large shadow shows no rings.
 */
internal fun shadowCopies(width: Float, height: Float, lift: Float): List<ShadowCopy> {
    val reach = lift * 1.1f
    val steps = (reach / 1.5f).roundToInt().coerceIn(SHAPE_SHADOW_STEPS, 24)
    return (steps downTo 1).map { step ->
        val spread = reach * step / steps
        ShadowCopy(1f + 2f * spread / width.coerceAtLeast(1f), 1f + 2f * spread / height.coerceAtLeast(1f), SHAPE_SHADOW_ALPHA / steps)
    }
}

/**
 * Drop shadow for the favourite shapes, drawn by the app itself (build 67).
 *
 * The platform elevation shadow (Modifier.shadow) hands the shape's outline to the system renderer.
 * That renderer is made for convex outlines: with the indented favourite shapes "Cookie" and
 * "Kleeblatt" the app crashed on real devices as soon as such a favourite was shown in the network
 * plan, and it kept crashing because the favourite was saved. The 120-corner "Squircle" made the
 * system shadow flicker while a node moved. Software rendering (unit tests, screenshots) never
 * takes that path, which is why it stayed unnoticed.
 *
 * This shadow is a few translucent copies of the same path, slightly below the shape and growing
 * outwards (see [shadowCopies]). It needs no outline, no blur and no bitmap, looks the same on every
 * device and cannot flicker. The path and the copies are built once per size.
 */
fun Modifier.shapeShadow(shape: Shape, elevation: Dp, ink: Color = Color.Black): Modifier =
    if (elevation <= 0.dp) this else drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val lift = elevation.toPx()
        val copies = shadowCopies(size.width, size.height, lift)
        onDrawBehind {
            copies.forEach { copy ->
                withTransform({ translate(0f, lift * .45f); scale(copy.scaleX, copy.scaleY, center) }) {
                    drawPath(path, ink.copy(alpha = copy.alpha))
                }
            }
        }
    }
