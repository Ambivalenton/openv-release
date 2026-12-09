// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.localization.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.data.model.reduceMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Build 167 · the overview preview on "Übersicht-Design" sits small in the top right corner. A tap lets it spring out
 * into the middle of the page, larger, where it stays for two seconds before it springs back. One progress value drives
 * place and size together on an underdamped spring, so the miniature overshoots on the way out (a little beyond the
 * middle, a little larger) and on the way back (a little past its corner, a little smaller) before it settles. Only
 * the layer moves: nothing is laid out or composed again per frame. Reduced motion jumps without springs.
 */

/** Build 173 · a rounded card with a small tail on its right side pointing at the preview – one outline. */
internal class SpeechBubbleShape(private val corner: androidx.compose.ui.unit.Dp, private val tail: androidx.compose.ui.unit.Dp) :
    androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val t = with(density) { tail.toPx() }
        val r = with(density) { corner.toPx() }.coerceAtMost((size.height) / 2f)
        val right = size.width - t
        val cy = size.height / 2f
        val path = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, right, size.height, androidx.compose.ui.geometry.CornerRadius(r)))
            // The tail grows out of the right edge with soft shoulders and a rounded tip.
            val tailPath = Path().apply {
                moveTo(right - 1f, cy - t)
                quadraticTo(right + t * .15f, cy - t * .55f, right + t * .85f, cy - t * .12f)
                quadraticTo(right + t, cy, right + t * .85f, cy + t * .12f)
                quadraticTo(right + t * .15f, cy + t * .55f, right - 1f, cy + t)
                close()
            }
            op(this, tailPath, androidx.compose.ui.graphics.PathOperation.Union)
        }
        return androidx.compose.ui.graphics.Outline.Generic(path)
    }
}

/** How long the enlarged preview stays in the middle. */
internal const val PREVIEW_ZOOM_HOLD_MS = 2000L

/** How large the preview grows: as wide as 88 % of the page or 62 % of its height, whichever comes first. */
internal fun previewZoomScale(preview: Rect, page: Rect): Float {
    if (preview.width <= 0f || preview.height <= 0f) return 1f
    return minOf(page.width * .88f / preview.width, page.height * .62f / preview.height).coerceAtLeast(1f)
}

@Stable internal class PreviewZoom(private val scope: CoroutineScope) {
    /** 0 = small in its corner, 1 = large in the middle; overshoots both ways while springing. */
    val progress = Animatable(0f)
    /** The page (root coordinates) and the preview's resting place in it. */
    var page: Rect? = null
    var preview: Rect? = null
    var reduceMotion = false
    /** True while the preview is out (its frame then reacts to taps as usual). */
    var open by mutableStateOf(false); private set
    private var job: Job? = null

    fun show() {
        if (job?.isActive == true) return
        job = scope.launch {
            open = true
            try {
                if (reduceMotion) progress.snapTo(1f) else progress.animateTo(1f, out)
                delay(PREVIEW_ZOOM_HOLD_MS)
            } finally {
                open = false
                // Back in its own scope, so a cancelled hold never leaves the preview in the middle.
                scope.launch { if (reduceMotion) progress.snapTo(0f) else progress.animateTo(0f, back) }
            }
        }
    }

    /** Build 173: a tap on the enlarged preview (or beside it) sends it back at once instead of after the hold. */
    fun hide() { job?.cancel() }

    private companion object {
        val out = spring<Float>(dampingRatio = .56f, stiffness = 240f)
        val back = spring<Float>(dampingRatio = .5f, stiffness = 260f)
    }
}

@Composable internal fun rememberPreviewZoom(): PreviewZoom {
    val scope = rememberCoroutineScope()
    val zoom = remember(scope) { PreviewZoom(scope) }
    zoom.reduceMotion = LocalAppSettings.current.reduceMotion
    return zoom
}

/** Moves and scales the preview between its corner and the middle of the page, read while drawing. */
internal fun Modifier.previewZoom(zoom: PreviewZoom): Modifier =
    onGloballyPositioned { zoom.preview = it.boundsInRoot() }.graphicsLayer {
        val t = zoom.progress.value
        val preview = zoom.preview; val page = zoom.page
        if (t == 0f || preview == null || page == null) return@graphicsLayer
        val grow = previewZoomScale(preview, page)
        translationX = (page.center.x - preview.center.x) * t
        translationY = (page.center.y - preview.center.y) * t
        val s = (1f + (grow - 1f) * t).coerceAtLeast(.5f)
        scaleX = s; scaleY = s
    }

/**
 * Build 168 · the caption of the small preview: a little card right beside it, its tail pointing at the preview. When
 * the options scroll or the preview grows it springs off to the left out of the screen (overshooting a little, tilting
 * as it goes) and springs back once the page is at its top and the preview in its corner again. A tap enlarges the
 * preview like a tap on the preview itself.
 */
@Composable internal fun PreviewCaption(away: Boolean, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val quiet = LocalAppSettings.current.reduceMotion
    val shift = remember { Animatable(if (away) 1f else 0f) }
    LaunchedEffect(away) {
        val target = if (away) 1f else 0f
        if (quiet) shift.snapTo(target)
        else shift.animateTo(target, if (away) spring(dampingRatio = .6f, stiffness = 320f) else spring(dampingRatio = .5f, stiffness = 300f))
    }
    var left by remember { mutableFloatStateOf(0f) }
    val scheme = MaterialTheme.colorScheme
    // Build 173: body and tail are one outline with one opaque fill. Before, a translucent surface of a glass design
    // let the shadow under it shine through as a dark rectangle inside the bubble, and the tail had no shadow at all.
    val fill = scheme.surfaceContainerHighest.compositeOver(scheme.surface.compositeOver(scheme.background))
    val bubble = remember { SpeechBubbleShape(corner = 16.dp, tail = 9.dp) }
    Column(modifier
        .onGloballyPositioned { left = it.positionInRoot().x }
        .graphicsLayer {
            val t = shift.value
            // Out past the left edge of the screen: its own width plus where it stands, plus a margin.
            translationX = -t * (left + size.width + 24.dp.toPx())
            rotationZ = -7f * t
            alpha = (1f - .35f * t.coerceIn(0f, 1f))
        }
        .shadow(5.dp, bubble, clip = false)
        .background(fill, bubble)
        .clip(bubble)
        .clickable(role = Role.Button, onClick = onTap)
        .padding(start = 14.dp, top = 9.dp, bottom = 9.dp, end = 14.dp + 9.dp)
        .testTag("overview-preview-caption"),
        horizontalAlignment = Alignment.End) {
        Text(tr("Vorschau"), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        Text(tr("Zum Vergrößern antippen"), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
    }
}
