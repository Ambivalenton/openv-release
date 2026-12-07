// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
