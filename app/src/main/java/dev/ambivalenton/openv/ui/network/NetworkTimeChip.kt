// SPDX-License-Identifier: GPL-3.0-or-later

package dev.ambivalenton.openv.ui.network

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Build 161 · measures of a departure chip of the network plan, shared by its layout and its drawing. */
internal object NetworkChipMetrics {
    val padX = 7.dp
    val padY = 3.dp
    /** The line's colour as a small lamp before the time. */
    val lamp = 6.dp
    val lampGap = 5.dp
    val badgeGap = 4.dp
    val badgePadX = 4.dp
    val badgePadY = 1.dp

    fun timeStyle(base: TextStyle) = base.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
    fun badgeStyle(base: TextStyle) = base.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum",
        fontSize = base.fontSize * .86f)
}

/**
 * Build 161 · the next departure on a line of the network plan: a capsule tinted with the line's colour, its lamp, the
 * time in even figures and a delay as its own small badge. A time without forecast keeps the dashed rim. The chip pops
 * in with a spring (one after the other), glides when the plan places it elsewhere and rolls its figures when the time
 * changes; with calm motion it simply stands.
 */
@Composable
internal fun NetworkTimeChip(time: String, late: Int?, planned: Boolean, lineColor: Color, center: Offset, size: Size, order: Int,
    dim: Float, quiet: Boolean, description: String, tag: String, baseStyle: TextStyle) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val place = remember { Animatable(center, Offset.VectorConverter) }
    val pop = remember { Animatable(if (quiet) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (quiet) return@LaunchedEffect
        kotlinx.coroutines.delay(order * 70L)
        pop.animateTo(1f, spring(dampingRatio = .55f, stiffness = Spring.StiffnessMediumLow))
    }
    LaunchedEffect(center) {
        if (quiet || place.value == center) place.snapTo(center)
        else place.animateTo(center, spring(dampingRatio = .78f, stiffness = Spring.StiffnessLow))
    }
    val shape = RoundedCornerShape(50)
    val fill = lineColor.copy(alpha = .16f).compositeOver(scheme.surfaceContainerHighest)
    val timeStyle = NetworkChipMetrics.timeStyle(baseStyle)
    fun Float.asDp(): Dp = with(density) { toDp() }
    Box(Modifier.offset { IntOffset((place.value.x - size.width / 2).roundToInt(), (place.value.y - size.height / 2).roundToInt()) }
        .size(size.width.asDp(), size.height.asDp())
        .graphicsLayer {
            val p = pop.value
            scaleX = .55f + .45f * p; scaleY = .55f + .45f * p
            alpha = p.coerceIn(0f, 1f) * (1f - PLAN_CHIP_DIM * dim)
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
        .background(fill, shape)
        .drawWithContent {
            drawContent()
            val rim = 1.5.dp.toPx()
            drawRoundRect(lineColor, Offset(rim / 2, rim / 2), Size(this.size.width - rim, this.size.height - rim),
                CornerRadius(this.size.height / 2), style = Stroke(rim,
                    pathEffect = if (planned) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null))
        }
        .testTag(tag)
        .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = NetworkChipMetrics.padX)) {
            Box(Modifier.size(NetworkChipMetrics.lamp).background(lineColor, CircleShape))
            Box(Modifier.size(NetworkChipMetrics.lampGap, 1.dp))
            // The figures roll like a counter when the time changes (a later or an earlier forecast).
            AnimatedContent(time, Modifier.clipToBounds(), transitionSpec = {
                if (quiet) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                else (slideInVertically(spring(dampingRatio = .7f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn()) togetherWith
                    (slideOutVertically(spring(dampingRatio = .7f, stiffness = Spring.StiffnessMediumLow)) { -it } + fadeOut())
            }, label = "network-chip-time") { shown ->
                Text(shown, style = timeStyle, color = scheme.onSurface, maxLines = 1, softWrap = false)
            }
            if (late != null) {
                Box(Modifier.size(NetworkChipMetrics.badgeGap, 1.dp))
                Text("+$late", style = NetworkChipMetrics.badgeStyle(baseStyle), color = scheme.onError, maxLines = 1, softWrap = false,
                    modifier = Modifier.background(scheme.error, RoundedCornerShape(50))
                        .padding(horizontal = NetworkChipMetrics.badgePadX, vertical = NetworkChipMetrics.badgePadY))
            }
        }
    }
}

/** How far the chips fade while the names are held (as lines and vehicles). */
internal const val PLAN_CHIP_DIM = .7f
