// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import dev.ambivalenton.openv.rendering.BoardScreenCorner
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.ThemeShape
import dev.ambivalenton.openv.ui.theme.LocalAppVisuals
import dev.ambivalenton.openv.ui.theme.appCorner

/** Build 160 · colours of the housing around the board (pure, unit-tested). */
@Immutable internal data class BoardBezel(val body: Color, val rim: Color, val light: Color, val shade: Color, val lip: Color)

/**
 * The housing takes the theme's own surface, tinted a little towards its accent (each theme gets its own frame), and
 * stands apart from the page: lighter than a dark page, darker than a light one. The lip around the glass is a shade of
 * the screen itself, so a dark screen looks recessed and a light one (e-paper, reflective LCD) sits in a soft groove.
 */
internal fun boardBezel(page: Color, surface: Color, accent: Color, screen: Color): BoardBezel {
    val darkPage = page.luminance() < .4f
    val tinted = lerp(surface, accent, .10f)
    val body = (if (darkPage) lerp(tinted, Color.White, .07f) else lerp(tinted, Color.Black, .06f)).compositeOver(page)
    val darkScreen = screen.luminance() < .45f
    return BoardBezel(
        body = body,
        rim = lerp(body, if (darkPage) Color.White else Color.Black, if (darkPage) .16f else .12f),
        light = Color.White.copy(alpha = if (darkPage) .10f else .34f),
        shade = Color.Black.copy(alpha = if (darkPage) .30f else .12f),
        lip = if (darkScreen) lerp(screen, Color.Black, .55f) else lerp(screen, Color.Black, .22f),
    )
}

/** Width of the housing around the screen. */
internal val BOARD_BEZEL: Dp = 5.dp

/**
 * Build 162 · the corners of [shape] as the board renderer draws them, in dp of a board drawn [zoom] times smaller than
 * it is shown: rounded, cut, or – for the theme's own curves – a slightly larger rounding that stays inside them.
 */
@Composable internal fun boardScreenCorner(shape: CornerBasedShape, zoom: Float = 1f): BoardScreenCorner {
    val density = LocalDensity.current
    return remember(shape, density, zoom) {
        val dp = shape.topStart.toPx(Size(2_000f, 2_000f), density) / density.density / zoom.coerceAtLeast(.1f)
        when (shape) {
            is CutCornerShape -> BoardScreenCorner(dp, cut = true)
            is RoundedCornerShape -> BoardScreenCorner(dp)
            else -> BoardScreenCorner(dp * 1.25f)
        }
    }
}

/** Build 162 · the corners of the glass inside [BoardDisplayFrame] (see [boardScreenCorner]). */
@Composable internal fun boardFrameCorner(zoom: Float = 1f): BoardScreenCorner = boardScreenCorner(appCorner(24.dp - BOARD_BEZEL), zoom)

/**
 * Build 160 · the display's frame: the theme's corners (round, cut, bevelled), a housing in the theme's colours with
 * light from above, a recessed lip around the glass and a soft drop shadow underneath. [screen] is the board's own
 * background, which also fills the corners the picture leaves open.
 */
@Composable internal fun BoardDisplayFrame(screen: Color, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val visuals = LocalAppVisuals.current
    val outer = appCorner(24.dp)
    val inner = appCorner(24.dp - BOARD_BEZEL)
    val bezel = remember(scheme.background, scheme.surfaceContainerHighest, scheme.primary, screen) {
        boardBezel(scheme.background, scheme.surfaceContainerHighest, scheme.primary, screen)
    }
    // Square and cut themes get a firmer, shorter shadow; round ones a soft, wider one.
    val hard = visuals.theme?.shapeStyle in setOf(ThemeShape.CUT, ThemeShape.BEVEL) || visuals.radiusScale < .3f
    Box(modifier.testTag("board-display-frame")
        .shapeShadow(outer, if (hard) 4.dp else 7.dp)
        .bezel(outer, bezel)
        .padding(BOARD_BEZEL)
        .glassLip(inner, bezel, screen)
        .clip(inner), content = content)
}

/** The housing: body, light falling from above, a shade at the bottom and a fine rim. */
private fun Modifier.bezel(shape: Shape, colors: BoardBezel) = drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val gloss = Brush.verticalGradient(0f to colors.light, .45f to Color.Transparent, 1f to colors.shade)
    val rim = 1.dp.toPx()
    onDrawBehind {
        drawPath(path, colors.body)
        drawPath(path, gloss)
        drawPath(path, colors.rim, style = Stroke(rim))
    }
}

/** The glass sits a little deeper than the housing: a dark lip above and a light edge below. */
private fun Modifier.glassLip(shape: Shape, colors: BoardBezel, screen: Color) = drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val lip = 1.5.dp.toPx()
    onDrawBehind {
        drawPath(path, screen)
        translate(top = .8.dp.toPx()) { drawPath(path, colors.light, style = Stroke(lip)) }
        drawPath(path, colors.lip, style = Stroke(lip))
    }
}
