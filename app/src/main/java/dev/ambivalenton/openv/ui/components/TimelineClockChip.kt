// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.ThemeShape
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.theme.AppVisuals
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.LocalAppVisuals

/**
 * Chip shape: the side touching the bar is almost straight, so the chip reads as part of the bar;
 * the free side is fully rounded. Walking times are free-floating pills. The theme's corner scale
 * and cut-corner styles apply, square themes get square chips.
 * [tucked] (build 74): the contact side lies under a filled bar and is not seen, so all corners are
 * the free kind; where a strongly rounded bar curves away, the chip's sides run on underneath it.
 */
internal fun timelineClockChipShape(visuals: AppVisuals, placement: TimelineClockPlacement, tucked: Boolean = false): CornerBasedShape {
    val scale = visuals.radiusScale
    val outer = (10f * scale).dp
    val contact = if (tucked) outer else (3f * scale).dp
    val (top, bottom) = when (placement) {
        TimelineClockPlacement.ABOVE_BAR -> outer to contact
        TimelineClockPlacement.BELOW_BAR -> contact to outer
        else -> outer to outer
    }
    return if (visuals.theme?.shapeStyle == ThemeShape.CUT) CutCornerShape(top * .55f, top * .55f, bottom * .55f, bottom * .55f)
    else RoundedCornerShape(top, top, bottom, bottom)
}

/** Cut out the live ride silhouettes once for the whole column of time frames. */
internal fun Modifier.excludeTimelineBars(shape: Shape, bounds: () -> List<Rect>): Modifier = drawWithCache {
    val bars = Path()
    for (bar in bounds()) {
        val outline = Path().apply { addOutline(shape.createOutline(bar.size, layoutDirection, this@drawWithCache)) }
        bars.addPath(outline, bar.topLeft)
    }
    onDrawWithContent {
        if (bars.isEmpty) drawContent()
        else clipPath(bars, ClipOp.Difference) { this@onDrawWithContent.drawContent() }
    }
}

/** Surface, contour, ink and border width shared by time chips and walk frames. */
internal data class TimelineChipColors(val container: Color, val contour: Color, val ink: Color, val border: Dp)

/** A stable width based on the original clock and insets, even as the digits change. */
@Composable internal fun rememberTimelineClockWidth(barWidth: Dp, padding: Dp): Dp {
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
    val density = LocalDensity.current
    return remember(measurer, style, density, barWidth, padding) {
        val textWidth = measurer.measure("88:88", style, maxLines = 1, softWrap = false).size.width
        with(density) { (textWidth.toDp() + padding * 2).coerceAtMost(barWidth) * .75f }
    }
}

@Composable internal fun timelineClockStyle(vehicle: Boolean): TextStyle {
    val base = MaterialTheme.typography.labelMedium
    return base.copy(
        fontSize = base.fontSize * .9f,
        fontWeight = if (vehicle) FontWeight.Bold else FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    )
}

/**
 * The contour speaks the app theme's border language: the bar's line colour at the bars' 60 % (as the
 * App-Theme bars draw it) when [accent] names a bar, the theme's ink outline in graphic designs, the
 * theme's border width. Without a bar the contour and ink are the quieter variants.
 */
@Composable internal fun timelineChipColors(accent: Color?): TimelineChipColors {
    val scheme = MaterialTheme.colorScheme
    val visuals = LocalAppVisuals.current
    val opaque = scheme.background.copy(alpha = 1f)
    val raised = if (scheme.background.luminance() > .5f) scheme.surfaceContainerLowest else scheme.surfaceContainerHighest
    val container = raised.compositeOver(opaque)
    val contour = when {
        visuals.theme.chartGraphicBorder() -> scheme.outline
        accent != null -> accent.copy(alpha = .6f)
        else -> scheme.outlineVariant
    }.compositeOver(container)
    return TimelineChipColors(container, contour, if (accent == null) scheme.onSurfaceVariant else scheme.onSurface,
        visuals.theme.chartBorderWidth().coerceAtMost(2.dp))
}

/**
 * The digits of a chart time. An actually changed time rolls in with a short spring (new delay or
 * caught-up delay); "Bewegung reduzieren" swaps it without motion. [vehicle] times are bold.
 */
@Composable internal fun TimelineClockText(text: String, ink: Color, vehicle: Boolean, modifier: Modifier = Modifier) {
    val quiet = LocalAppSettings.current.reduceMotion
    @Composable
    fun Clock(value: String) = FittedText(
        value,
        style = timelineClockStyle(vehicle),
        color = ink,
        maxLines = 1,
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        if (quiet) Clock(text)
        else AnimatedContent(
            text,
            transitionSpec = {
                // Later time: the new value comes from below; earlier: from above.
                val later = targetState > initialState
                (slideInVertically(spring(dampingRatio = .62f, stiffness = 520f)) { if (later) it else -it } + fadeIn())
                    .togetherWith(slideOutVertically(spring(dampingRatio = .9f, stiffness = 700f)) { if (later) -it else it } + fadeOut())
            },
            contentAlignment = Alignment.Center,
            label = "timeline-clock",
        ) { Clock(it) }
    }
}

/**
 * One vehicle time of the comparison chart as a chip (build 73), flush on its bar edge.
 *
 * No drop shadow of its own. The chip's surface continues [tuck] under its filled bar, which
 * is drawn on top and casts the shadow, so the contour ends under the bar instead of meeting a rounded
 * bar end with square corners. The layout box is unchanged (it still ends exactly at the bar edge).
 *
 * [modifier] gives the visible label box. The tuck extends its surface under the adjoining ride.
 */
@Composable
internal fun TimelineClockChip(
    text: String,
    placement: TimelineClockPlacement,
    accent: Color?,
    modifier: Modifier,
    tuckPx: (() -> Float)? = null,
) {
    val visuals = LocalAppVisuals.current
    val colors = timelineChipColors(accent)
    val shape = remember(visuals, placement, tuckPx != null) { timelineClockChipShape(visuals, placement, tuckPx != null) }
    Box(
        modifier.drawWithCache {
            val under = tuckPx?.invoke() ?: 0f
            val stroke = colors.border.toPx()
            val full = Size(size.width, size.height + under)
            val surface = shape.createOutline(full, layoutDirection, this)
            val border = shape.createOutline(
                Size((full.width - stroke).coerceAtLeast(0f), (full.height - stroke).coerceAtLeast(0f)),
                layoutDirection,
                this,
            )
            onDrawBehind {
                translate(0f, if (placement == TimelineClockPlacement.BELOW_BAR) -under else 0f) {
                    drawOutline(surface, colors.container)
                    translate(stroke / 2f, stroke / 2f) {
                        drawOutline(border, colors.contour, style = Stroke(stroke))
                    }
                }
            }
        }.clipToBounds().padding(horizontal = 4.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        TimelineClockText(text, colors.ink, vehicle = accent != null)
    }
}
