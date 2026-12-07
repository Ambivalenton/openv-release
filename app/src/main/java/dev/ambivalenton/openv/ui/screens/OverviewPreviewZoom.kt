// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
    val tail = 8.dp
    Row(modifier
        .onGloballyPositioned { left = it.positionInRoot().x }
        .graphicsLayer {
            val t = shift.value
            // Out past the left edge of the screen: its own width plus where it stands, plus a margin.
            translationX = -t * (left + size.width + 24.dp.toPx())
            rotationZ = -7f * t
            alpha = (1f - .35f * t.coerceIn(0f, 1f))
        }
        .testTag("overview-preview-caption"),
        verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = RoundedCornerShape(14.dp), color = scheme.surfaceContainerHighest, shadowElevation = 4.dp,
            onClick = onTap) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.End) {
                Text(tr("Vorschau"), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                Text(tr("Zum Vergrößern antippen"), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
        }
        // The tail: a small triangle pointing right, at the preview.
        Canvas(Modifier.size(tail, tail * 2)) {
            val path = Path().apply { moveTo(0f, 0f); lineTo(size.width, size.height / 2f); lineTo(0f, size.height); close() }
            drawPath(path, scheme.surfaceContainerHighest)
        }
    }
}
