// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.theme.appCorner

/**
 * Build 134 · the planner's search button. It floats over the whole page at the bottom of the screen (above the
 * navigation pill), so it can be pressed at any moment however far the route and its map reach; the page scrolls
 * beneath it. It looks like the regular search button, rises in with a spring when it is [shown] and sinks away
 * while the keyboard is open. Pressed, it gives in a little and springs back.
 */
@Composable internal fun PlannerSearchButton(label: String, enabled: Boolean, shown: Boolean, onClick: () -> Unit,
    modifier: Modifier = Modifier) {
    val quiet = LocalAppSettings.current.reduceMotion || !ValueAnimator.areAnimatorsEnabled()
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val presence = remember { Animatable(if (shown) 1f else 0f) }
    LaunchedEffect(shown, quiet) {
        val target = if (shown) 1f else 0f
        if (quiet) presence.snapTo(target)
        else presence.animateTo(target, if (shown) spring(dampingRatio = .62f, stiffness = 360f) else tween(170, easing = FastOutLinearInEasing))
    }
    val present by remember { derivedStateOf { presence.value > .001f } }
    if (!present && !shown) return
    val height = searchButtonHeight()
    val shape = appCorner(height / 2)
    var size by remember { mutableStateOf(IntSize.Zero) }
    val outline = remember(shape, size, density, direction) {
        if (size == IntSize.Zero) null else shape.createOutline(size.toSize(), direction, density)
    }
    val shadow = remember(outline, size, density, quiet) {
        if (quiet) null else outline?.let { ButtonShadow.of(Path().apply { addOutline(it) }.asAndroidPath(), size.toSize(), density.density) }
    }
    val press = remember { Animatable(0f) }
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(held) {
        if (held) press.animateTo(1f, tween(90, easing = FastOutSlowInEasing))
        else press.animateTo(0f, spring(dampingRatio = .42f, stiffness = 520f))
    }
    val scheme = MaterialTheme.colorScheme
    // Never see-through: the page scrolls beneath it.
    val color = if (enabled) scheme.primary else lerp(scheme.surfaceContainerHighest, scheme.primary, .38f)
    val ink = if (enabled) scheme.onPrimary else scheme.onSurface.copy(alpha = .7f)
    val latestClick by rememberUpdatedState(onClick)
    val margin = SearchButtonTouchMargin
    Box(modifier.fillMaxWidth().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.height(height + margin * 2).widthIn(min = SearchButtonMinWidth)
            .graphicsLayer {
                val p = presence.value
                alpha = p.coerceIn(0f, 1f)
                translationY = (1f - p) * 46.dp.toPx()
                val s = .86f + .14f * p - .035f * press.value
                scaleX = s; scaleY = s
            }
            .then(if (shown && enabled) Modifier.pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    held = true
                    try { waitForUpOrCancellation() } finally { held = false }
                }
            } else Modifier)
            .testTag("search-submit")
            .clickable(interactionSource = null, indication = null, enabled = shown && enabled, role = Role.Button, onClickLabel = label) {
                latestClick()
            }
            .padding(vertical = margin)
            .onSizeChanged { size = it }
            .drawBehind {
                val o = outline ?: return@drawBehind
                shadow?.let { with(it) { draw(Offset(this@drawBehind.size.width / 2, this@drawBehind.size.height / 2), 1f, 1f,
                    presence.value.coerceIn(0f, 1f), press.value, 0f) } }
                drawOutline(o, color)
                // A soft light from above: the button floats over the page.
                drawOutline(o, Brush.verticalGradient(listOf(Color.White.copy(alpha = .14f), Color.Transparent)))
            }
            .padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(R.drawable.ic_search, null, Modifier.size(24.dp), tint = ink)
                Spacer(Modifier.width(10.dp))
                FittedText(label, Modifier.weight(1f, fill = false).testTag("search-submit-label"), color = ink,
                    style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
            }
        }
    }
}
