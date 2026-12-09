// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.appCorner
import kotlin.math.min

/**
 * Build 136 · "App-Baukasten": the pages as small screens side by side – held and dragged they change places, the
 * switch below each shows or hides it – and below them the blocks of the chosen page as cards that are moved and
 * switched the same way. The small screens build themselves anew with every change, so the effect is seen at once.
 */
@Composable fun AppBuilderSettings(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    val layout = settings.layout.normalized()
    // Build 137: the builder opens on the page that stands first (on the left), whichever it is.
    var selectedName by rememberSaveable { mutableStateOf(layout.tabs.first().name) }
    val selected = HomeTab.valueOf(selectedName)
    // Build 170: why a switch did not move (the last page, the search page, start and destination).
    var refused by remember { mutableStateOf<String?>(null) }
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().testTag("app-builder"), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(tr("Bau dir deine App: Blende Seiten und Bausteine ein oder aus und ordne sie neu. Gedrückt halten und ziehen verschiebt."),
            style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        if (settings.plannerMode) BuilderNote(tr("Im Planermodus zeigt die App nur die Suche. Deine Seiten gelten wieder, sobald du ihn beendest."))
        BuilderHeading(tr("Seiten"))
        DragReorder(layout.tabs, { it }, vertical = false, spacing = 10.dp,
            onOrder = { order -> update { it.copy(layout = it.layout.withTabOrder(order)) } },
            earlierLabel = tr("Weiter nach vorn"), laterLabel = tr("Weiter nach hinten"),
            modifier = Modifier.fillMaxWidth().testTag("builder-pages"),
            onTap = { tab -> selectedName = tab.name }) { tab ->
            PageCard(tab, layout, selected = tab == selected, lifted = lifted, actions = actions,
                onSelect = { selectedName = tab.name },
                onVisible = { visible ->
                    when {
                        !visible && !tab.hideable -> refused = tr("„Suchen“ bleibt immer da, damit du in jedem Layout eine Verbindung findest.")
                        !visible && layout.visibleTabs == listOf(tab) -> refused = tr("Eine Seite bleibt immer sichtbar.")
                        else -> update { it.copy(layout = it.layout.withTab(tab, visible)) }
                    }
                })
        }
        var shownRefusal by remember { mutableStateOf("") }
        LaunchedEffect(refused) { refused?.let { shownRefusal = it; kotlinx.coroutines.delay(3_500); refused = null } }
        AnimatedVisibility(refused != null, enter = expandVertically(spring(dampingRatio = .7f, stiffness = 420f)) + fadeIn(),
            exit = shrinkVertically() + fadeOut()) {
            Text(shownRefusal, Modifier.testTag("builder-last-page").semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall, color = scheme.error)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BuilderHeading(tr("Bausteine: %1\$s", tr(selected.titleKey)), Modifier.weight(1f))
            AnimatedVisibility(layout.blocksOf(selected) != PageBlock.entries.filter { it.tab == selected } ||
                layout.blocksOf(selected).any { it in layout.hiddenBlocks }, enter = fadeIn(), exit = fadeOut()) {
                TextButton({ update { it.copy(layout = it.layout.resetPage(selected)) } }, Modifier.testTag("builder-reset-page")) {
                    Text(tr("Zurücksetzen"))
                }
            }
        }
        AnimatedContent(selected, label = "builder-blocks", transitionSpec = {
            val forward = targetState.ordinal > initialState.ordinal
            (slideInHorizontally(spring(dampingRatio = .82f, stiffness = 380f)) { w -> if (forward) w / 4 else -w / 4 } + fadeIn(tween(180))) togetherWith
                (slideOutHorizontally(tween(160)) { w -> if (forward) -w / 6 else w / 6 } + fadeOut(tween(120))) using SizeTransform(clip = false)
        }) { tab ->
            DragReorder(layout.blocksOf(tab), { it }, vertical = true, spacing = 10.dp,
                onOrder = { order -> update { it.copy(layout = it.layout.withBlockOrder(tab, order)) } },
                earlierLabel = tr("Nach oben verschieben"), laterLabel = tr("Nach unten verschieben"),
                modifier = Modifier.fillMaxWidth().testTag("builder-blocks-${tab.name}"),
                onTap = { block -> if (!block.hideable) refused = tr("Start & Ziel bleiben immer sichtbar.")
                    else update { it.copy(layout = it.layout.withBlock(block, !it.layout.shows(block))) } }) { block ->
                BlockCard(block, layout.shows(block), lifted, actions, handle) { visible ->
                    if (!visible && !block.hideable) refused = tr("Start & Ziel bleiben immer sichtbar.")
                    else update { it.copy(layout = it.layout.withBlock(block, visible)) }
                }
            }
        }
        if (selected == HomeTab.SEARCH && !layout.shows(PageBlock.SEARCH_TIME))
            BuilderNote(tr("Ohne „Datum & Uhrzeit“ sucht die App ab jetzt. Unter Start & Ziel öffnet „Andere Zeit“ die Zeitwahl bei Bedarf."))
        if (settings.minimalistMode)
            BuilderNote(tr("Minimalismus blendet zusätzlich Infotext, Suchchroniken und die Haltestellen in deiner Nähe aus."))
        AnimatedVisibility(!layout.isDefault, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            OutlinedButton({ update { it.copy(layout = AppLayout()) } }, Modifier.fillMaxWidth().testTag("builder-reset-all")) {
                Text(tr("Alles auf den Standard zurücksetzen"))
            }
        }
    }
}

@Composable private fun BuilderHeading(text: String, modifier: Modifier = Modifier) {
    FittedText(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, maxLines = 1)
}

@Composable private fun BuilderNote(text: String) {
    Surface(Modifier.fillMaxWidth(), shape = appCorner(16.dp), color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
        Text(text, Modifier.padding(horizontal = 14.dp, vertical = 10.dp), style = MaterialTheme.typography.bodySmall)
    }
}

private val PageBlock.icon: Int get() = when (tab) {
    HomeTab.OVERVIEW -> R.drawable.ic_overview; HomeTab.SEARCH -> R.drawable.ic_search; HomeTab.DEPARTURES -> R.drawable.ic_train
}
private val HomeTab.icon: Int get() = when (this) {
    HomeTab.OVERVIEW -> R.drawable.ic_overview; HomeTab.SEARCH -> R.drawable.ic_search; HomeTab.DEPARTURES -> R.drawable.ic_train
}

/** One page: its small screen with the blocks it shows, its name and its switch. Lifted while it is dragged. */
@Composable private fun PageCard(tab: HomeTab, layout: AppLayout, selected: Boolean, lifted: Float, actions: List<CustomAccessibilityAction>,
    onSelect: () -> Unit, onVisible: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val visible = layout.shows(tab)
    val quiet = LocalAppSettings.current.reduceMotion
    val dim by animateFloatAsState(if (visible) 1f else .42f, if (quiet) snap() else spring(dampingRatio = .8f, stiffness = 300f), label = "page-dim")
    val pick by animateFloatAsState(if (selected) 1f else 0f, if (quiet) snap() else spring(dampingRatio = .55f, stiffness = 420f), label = "page-pick")
    val position = layout.visibleTabs.indexOf(tab)
    Surface(Modifier.fillMaxWidth().testTag("builder-page-${tab.name}")
        .graphicsLayer { val s = 1f + .05f * lifted + .02f * pick; scaleX = s; scaleY = s; shadowElevation = (2f + 10f * lifted) * density
            shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp); clip = false }
        .semantics(mergeDescendants = true) {
            this.selected = selected
            stateDescription = if (visible) tr("Sichtbar, Position %1\$s", position + 1) else tr("Ausgeblendet")
            customActions = actions + CustomAccessibilityAction(if (visible) tr("Ausblenden") else tr("Einblenden")) { onVisible(!visible); true }
            onClick(label = tr("Bausteine bearbeiten")) { onSelect(); true }
        },
        shape = appCorner(18.dp), color = lerp(scheme.surfaceContainerLow, scheme.primaryContainer, .35f * pick),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) scheme.primary else scheme.outlineVariant)) {
        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(.62f).graphicsLayer { alpha = dim }) {
                PageSketch(tab, layout.visibleBlocks(tab), Modifier.fillMaxSize())
                // The page's place in the navigation, as a small badge.
                if (visible) Surface(Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp), shape = androidx.compose.foundation.shape.CircleShape,
                    color = scheme.primary, contentColor = scheme.onPrimary) {
                    Box(contentAlignment = Alignment.Center) { Text("${position + 1}", style = MaterialTheme.typography.labelSmall) }
                }
                else Surface(Modifier.align(Alignment.Center), shape = androidx.compose.foundation.shape.CircleShape,
                    color = scheme.surface, contentColor = scheme.onSurface, border = BorderStroke(1.dp, scheme.outlineVariant)) {
                    Text(tr("Ausgeblendet"), Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center, maxLines = 1)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                AppIcon(tab.icon, null, Modifier.size(16.dp), tint = if (selected) scheme.primary else scheme.onSurfaceVariant)
                FittedText(tr(tab.titleKey), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
            Switch(visible, onVisible, Modifier.testTag("builder-page-switch-${tab.name}"))
        }
    }
}

/** One block: drag handle, its picture, name and description, and its switch (the whole card toggles it). */
@Composable private fun BlockCard(block: PageBlock, visible: Boolean, lifted: Float, actions: List<CustomAccessibilityAction>,
    handle: Modifier, onVisible: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val quiet = LocalAppSettings.current.reduceMotion
    val dim by animateFloatAsState(if (visible) 1f else .5f, if (quiet) snap() else tween(220), label = "block-dim")
    Surface(Modifier.fillMaxWidth().testTag("builder-block-${block.name}")
        .graphicsLayer { val s = 1f + .03f * lifted; scaleX = s; scaleY = s; shadowElevation = 12f * lifted * density
            shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp); clip = false }
        .semantics(mergeDescendants = true) {
            role = Role.Switch; toggleableState = ToggleableState(visible)
            customActions = actions
            onClick(label = if (visible) tr("Ausblenden") else tr("Einblenden")) { onVisible(!visible); true }
        },
        shape = appCorner(20.dp), color = if (visible) scheme.surfaceContainerLow else scheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, if (lifted > .01f) scheme.primary.copy(alpha = .6f) else scheme.outlineVariant)) {
        Row(Modifier.heightIn(min = 64.dp).padding(start = 4.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(handle.size(40.dp).testTag("builder-handle-${block.name}"), contentAlignment = Alignment.Center) {
                AppIcon(R.drawable.ic_reorder, null, Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
            }
            Canvas(Modifier.size(width = 46.dp, height = 36.dp).graphicsLayer { alpha = dim }) {
                drawBlockGlyph(block, size, scheme.primary, scheme.secondary, scheme.onSurfaceVariant, scheme.surfaceContainerHighest)
            }
            Column(Modifier.weight(1f).graphicsLayer { alpha = .4f + .6f * dim }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                FittedText(tr(block.titleKey), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(tr(block.detailKey), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            Switch(visible, null)
        }
    }
}

/** How tall a block is in the small screens, relative to the others. */
private val PageBlock.weight: Float get() = when (this) {
    PageBlock.OVERVIEW_HEADER -> 1f; PageBlock.OVERVIEW_JOURNEYS -> 2.8f
    PageBlock.SEARCH_ROUTE -> 2.3f; PageBlock.SEARCH_TIME -> 1.2f; PageBlock.SEARCH_FAVORITES -> 2.5f
    PageBlock.SEARCH_SAVED -> .9f; PageBlock.SEARCH_RECENT -> 1f; PageBlock.SEARCH_FREQUENT -> 1f
    PageBlock.DEPARTURES_BOARD -> 2.7f; PageBlock.DEPARTURES_NEARBY -> 1.9f; PageBlock.DEPARTURES_OTHER -> .8f
}

/**
 * The small screen of a page: a title bar and the blocks it shows, stacked in their order. Each block glides to its new
 * place with a spring when the order changes, and grows in or shrinks away when it is shown or hidden.
 */
@Composable private fun PageSketch(tab: HomeTab, blocks: List<PageBlock>, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val quiet = LocalAppSettings.current.reduceMotion
    BoxWithConstraints(modifier.clip(appCorner(12.dp)).background(scheme.background)) {
        val pad = 6.dp; val top = 18.dp; val gap = 4.dp
        val available = maxHeight - top - pad
        val total = blocks.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
        val unit = min(((available - gap * (blocks.size - 1).coerceAtLeast(0)) / total).value, 22f)
        Canvas(Modifier.fillMaxWidth().height(top)) {
            drawRoundRect(scheme.onSurfaceVariant.copy(alpha = .55f), Offset(pad.toPx(), 7.dp.toPx()), Size(size.width * .42f, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
        }
        // Places in the page's order; a hidden block shrinks away where it would follow.
        val places = mutableMapOf<PageBlock, androidx.compose.ui.unit.Dp>()
        var y = top
        blocks.forEach { places[it] = y; y += (it.weight * unit).dp + gap }
        PageBlock.entries.filter { it.tab == tab }.forEach { block ->
            key(block) {
                val shown = block in blocks
                val h = (block.weight * unit).dp
                val targetY = places[block] ?: y
                val spec: AnimationSpec<Float> = if (quiet) snap() else spring(dampingRatio = .68f, stiffness = 360f)
                val at by animateFloatAsState(targetY.value, spec, label = "sketch-y")
                val grow by animateFloatAsState(if (shown) 1f else 0f, spec, label = "sketch-grow")
                if (grow > .01f) Canvas(Modifier.padding(horizontal = pad).fillMaxWidth().height(h).offset { IntOffset(0, at.dp.roundToPx()) }
                    .graphicsLayer { alpha = grow.coerceIn(0f, 1f); scaleY = grow.coerceIn(0f, 1.2f); transformOrigin = TransformOrigin(.5f, 0f) }) {
                    drawBlockGlyph(block, size, scheme.primary, scheme.secondary, scheme.onSurfaceVariant, scheme.surfaceContainerHighest)
                }
            }
        }
        if (blocks.isEmpty()) Text(tr("Leer"), Modifier.align(Alignment.Center), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
    }
}

/** A small picture of a block that fills [size]: what the person sees on the page, reduced to shapes. */
internal fun DrawScope.drawBlockGlyph(block: PageBlock, size: Size, accent: Color, second: Color, ink: Color, panel: Color) {
    val w = size.width; val h = size.height; val r = min(h * .22f, 6.dp.toPx())
    val faint = ink.copy(alpha = .35f)
    fun bar(x: Float, y: Float, bw: Float, bh: Float, c: Color) = drawRoundRect(c, Offset(x, y), Size(bw, bh), CornerRadius(bh / 2))
    fun panel(x: Float = 0f, y: Float = 0f, pw: Float = w, ph: Float = h, c: Color = panel) = drawRoundRect(c, Offset(x, y), Size(pw, ph), CornerRadius(r))
    val line = (h * .12f).coerceIn(2f, 4.dp.toPx())
    when (block) {
        PageBlock.OVERVIEW_HEADER -> {
            bar(w * .2f, h * .18f, w * .6f, line, faint); bar(w * .3f, h * .45f, w * .4f, line, faint)
            var x = w * .25f; while (x < w * .75f) { drawCircle(faint, line * .3f, Offset(x, h * .8f)); x += line * 1.6f }
        }
        PageBlock.OVERVIEW_JOURNEYS -> {
            val rows = 4; val step = h / rows
            for (i in 0 until rows) {
                val y = step * i + step * .35f
                bar(0f, y, w * (if (i % 2 == 0) .92f else .7f), line, faint)
                bar(w * (.12f + .2f * (i % 3)), y, w * .22f, line, if (i % 2 == 0) accent else second)
            }
        }
        PageBlock.SEARCH_ROUTE -> {
            val fh = h * .24f
            panel(0f, 0f, w * .55f, fh); panel(0f, fh * 1.25f, w, fh)
            panel(0f, fh * 2.6f, w, h - fh * 2.6f, panel.copy(alpha = .6f))
            val y = fh * 2.6f + (h - fh * 2.6f) * .6f
            drawLine(accent, Offset(w * .15f, y), Offset(w * .8f, y - (h - fh * 2.6f) * .3f), line * .8f, StrokeCap.Round)
            drawCircle(accent, line * 1.1f, Offset(w * .8f, y - (h - fh * 2.6f) * .3f))
        }
        PageBlock.SEARCH_TIME -> {
            val rw = w * .28f
            for (i in 0 until 3) {
                panel(i * (rw + w * .06f), 0f, rw, h * .58f)
                bar(i * (rw + w * .06f) + rw * .2f, h * .25f, rw * .6f, line, if (i == 0) accent else ink.copy(alpha = .6f))
            }
            bar(0f, h * .72f, w * .5f, h * .26f, panel); bar(0f, h * .72f, w * .25f, h * .26f, accent.copy(alpha = .55f))
        }
        PageBlock.SEARCH_FAVORITES -> {
            panel()
            val a = Offset(w * .2f, h * .35f); val b = Offset(w * .78f, h * .25f); val c = Offset(w * .6f, h * .75f)
            drawLine(second, a, b, line * .9f, StrokeCap.Round); drawLine(accent, a, c, line * .9f, StrokeCap.Round)
            listOf(a, b, c).forEach { drawRoundRect(accent, it - Offset(line * 1.6f, line * 1.6f), Size(line * 3.2f, line * 3.2f), CornerRadius(line)) }
        }
        PageBlock.SEARCH_SAVED -> {
            panel()
            val bx = w * .1f; val bw = h * .38f
            drawPath(Path().apply { moveTo(bx, h * .2f); lineTo(bx + bw, h * .2f); lineTo(bx + bw, h * .8f); lineTo(bx + bw / 2, h * .62f); lineTo(bx, h * .8f); close() }, accent)
            bar(bx + bw + w * .06f, h * .42f, w * .55f, line, faint)
        }
        PageBlock.SEARCH_RECENT, PageBlock.SEARCH_FREQUENT -> {
            for (i in 0 until 2) {
                val y = h * (.28f + .44f * i)
                if (block == PageBlock.SEARCH_RECENT) drawCircle(ink.copy(alpha = .6f), line * 1.3f, Offset(line * 1.4f, y), style = Stroke(line * .45f))
                else drawCircle(second, line * 1.1f, Offset(line * 1.4f, y))
                bar(line * 3.6f, y - line / 2, w * (.6f - .15f * i), line, faint)
                if (block == PageBlock.SEARCH_FREQUENT) bar(w - w * .18f, y - line, w * .16f, line * 2f, second.copy(alpha = .55f))
            }
        }
        PageBlock.DEPARTURES_BOARD -> {
            drawRoundRect(ink.copy(alpha = .85f), Offset.Zero, size, CornerRadius(r))
            val rows = 3; val step = h / (rows + 1)
            for (i in 1..rows) {
                bar(w * .08f, step * i - line / 2, w * .5f, line, Color(0xFFFFC46B).copy(alpha = .9f))
                bar(w * .72f, step * i - line / 2, w * .18f, line, Color(0xFFFFC46B).copy(alpha = .9f))
            }
        }
        PageBlock.DEPARTURES_NEARBY -> {
            for (i in 0 until 3) {
                val y = h * (.2f + .3f * i)
                drawCircle(accent, line * 1.1f, Offset(line * 1.4f, y))
                bar(line * 3.6f, y - line / 2, w * (.7f - .12f * i), line, faint)
            }
        }
        PageBlock.DEPARTURES_OTHER -> {
            panel(0f, h * .1f, w, h * .8f)
            drawCircle(ink.copy(alpha = .6f), h * .16f, Offset(h * .4f, h * .45f), style = Stroke(line * .5f))
            bar(h * .75f, h * .5f - line / 2, w * .5f, line, faint)
        }
    }
}
