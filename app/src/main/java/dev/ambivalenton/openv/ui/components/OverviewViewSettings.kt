// SPDX-License-Identifier: GPL-3.0-or-later

package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import dev.ambivalenton.openv.ui.theme.appFontFamily
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.appCorner

/** Calm motion (quiet mode, power saving or animations off in the system). */
@Composable private fun calmMotion() = LocalAppSettings.current.reduceMotion || !android.animation.ValueAnimator.areAnimatorsEnabled()

/**
 * Build 161 · "Ansicht der Übersicht": one frame with the speech-bubble slider Textansicht · Bildschirmansicht ·
 * Kartenansicht; below it, in the same frame, the options of the chosen view slide in from the side it was chosen on.
 */
@Composable fun OverviewPresentationSettings(settings: OverviewSettings, onChange: ((OverviewSettings) -> OverviewSettings) -> Unit,
    store: StoredState? = null) {
    SettingsCard(Modifier.testTag("overview-view-frame")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OverviewViewChooser(settings, onChange)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f))
            OverviewViewOptions(settings, onChange, store)
        }
    }
}

/** Build 162 · the speech-bubble slider Textansicht · Bildschirmansicht · Kartenansicht on its own (the page puts it in a frame). */
@Composable fun OverviewViewChooser(settings: OverviewSettings, onChange: ((OverviewSettings) -> OverviewSettings) -> Unit) {
    StepBubbleSetting(tr("Ansicht der Übersicht"), OverviewView.entries.map { it.title }, settings.shownView.ordinal,
        { index -> onChange { it.withView(OverviewView.entries[index.coerceIn(OverviewView.entries.indices)]) } }, "overview-view",
        description = { index -> when (OverviewView.entries[index]) {
            OverviewView.TEXT -> tr("Ein Satz je Ziel, wie eine Nachricht.")
            OverviewView.SCREEN -> tr("Alle Ziele auf einem echten Anzeigedisplay, wie am Bahnsteig.")
            OverviewView.CARDS -> tr("Eine Karte je Ziel mit den wichtigsten Angaben.")
        } }, framed = false)
}

/** Build 162 · the options of the chosen view; they slide in from the side the view was chosen on. */
@Composable fun OverviewViewOptions(settings: OverviewSettings, onChange: ((OverviewSettings) -> OverviewSettings) -> Unit,
    store: StoredState? = null) {
    val calm = calmMotion()
    AnimatedContent(settings.shownView, Modifier.fillMaxWidth(), transitionSpec = {
        if (calm) fadeIn(snap()) togetherWith fadeOut(snap())
        else {
            val forward = targetState.ordinal > initialState.ordinal
            (slideInHorizontally(spring(dampingRatio = .78f, stiffness = Spring.StiffnessMediumLow)) { if (forward) it / 3 else -it / 3 } +
                fadeIn(tween(180))) togetherWith
                (slideOutHorizontally(spring(stiffness = Spring.StiffnessMedium)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(120))) using
                SizeTransform(clip = false) { _, _ -> spring(dampingRatio = .8f, stiffness = Spring.StiffnessMediumLow) }
        }
    }, label = "overview-view-options") { shown ->
        Column(Modifier.fillMaxWidth().testTag("overview-view-options-${shown.name}"), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (shown) {
                OverviewView.TEXT -> OverviewTextOptions(settings.text) { change -> onChange { it.copy(text = change(it.text)) } }
                OverviewView.SCREEN -> OverviewScreenOptions(settings.screen, store) { change -> onChange { it.copy(screen = change(it.screen)) } }
                OverviewView.CARDS -> OverviewCardOptions(settings.card) { change -> onChange { it.copy(card = change(it.card)) } }
            }
        }
    }
}

/** Build 162 · what the chosen view looks like, in a few words (the summary of its folded section). */
internal fun overviewViewSummary(settings: OverviewSettings): String = when (settings.shownView) {
    OverviewView.TEXT -> listOf(appFonts.firstOrNull { it.id == settings.text.fontId }?.name ?: tr("App-Schrift"),
        listOf(tr("Klein"), tr("Normal"), tr("Groß"), tr("Sehr groß"))[settings.text.size.coerceIn(0, 3)],
        settings.text.highlight.title, if (settings.text.centered) tr("Zentriert") else tr("Linksbündig")).joinToString(" · ")
    OverviewView.SCREEN -> listOfNotNull(settings.screen.shownDesign.title,
        listOf(tr("Normal"), tr("Groß"), tr("Sehr groß"))[settings.screen.size.coerceIn(0, 2)],
        tr("Laufschrift").takeIf { settings.screen.ticker }).joinToString(" · ")
    OverviewView.CARDS -> listOfNotNull(settings.card.layout.title, tr("Farben der Favoriten").takeIf { settings.card.colored },
        tr("Symbol des Favoriten").takeIf { settings.card.icon }).joinToString(" · ")
}

/** A small heading inside the frame. */
@Composable private fun OptionHeading(text: String) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

/**
 * Build 161 · a row of equal tiles of which one is chosen: the chosen one carries the accent colour and settles with a
 * small spring; every tile shows what it does (a font, a size, a colour) instead of only naming it.
 */
@Composable internal fun <T> ChoiceTiles(options: List<T>, selected: T, onSelect: (T) -> Unit, tag: (T) -> String, label: (T) -> String,
    modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 64.dp, columns: Int = options.size,
    content: @Composable ColumnScope.(T, Boolean) -> Unit) {
    val calm = calmMotion()
    val colors = MaterialTheme.colorScheme
    // Build 173: more options than fit in a row wrap into rows of [columns]; the last row keeps the same tile width.
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    options.chunked(columns.coerceAtLeast(1)).forEach { row ->
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { option ->
            val chosen = option == selected
            val scale by animateFloatAsState(if (chosen) 1f else .96f,
                if (calm) snap() else spring(dampingRatio = .45f, stiffness = Spring.StiffnessMediumLow), label = "choice-scale")
            val fill by animateColorAsState(if (chosen) colors.primaryContainer else colors.surfaceContainer,
                if (calm) snap() else spring(stiffness = Spring.StiffnessMediumLow), label = "choice-fill")
            val rim by animateColorAsState(if (chosen) colors.primary else colors.outlineVariant,
                if (calm) snap() else spring(stiffness = Spring.StiffnessMediumLow), label = "choice-rim")
            Surface(Modifier.weight(1f).heightIn(min = height).graphicsLayer { scaleX = scale; scaleY = scale }
                .testTag(tag(option)).selectable(chosen, role = Role.RadioButton, onClick = { onSelect(option) })
                .semantics { contentDescription = label(option) },
                shape = appCorner(16.dp), color = fill, contentColor = if (chosen) colors.onPrimaryContainer else colors.onSurface,
                border = BorderStroke(if (chosen) 2.dp else 1.dp, rim)) {
                Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) { content(option, chosen) }
            }
        }
        repeat(columns.coerceAtLeast(1) - row.size) { Spacer(Modifier.weight(1f)) }
    }
    }
    }
}

/** Build 161 · options of the text view: font, size, line spacing, highlighting and alignment. */
@Composable private fun OverviewTextOptions(style: OverviewTextStyle, change: ((OverviewTextStyle) -> OverviewTextStyle) -> Unit) {
    val colors = MaterialTheme.colorScheme
    OptionHeading(tr("Schrift"))
    OverviewFontField(style.fontId) { id -> change { it.copy(fontId = id) } }
    OptionHeading(tr("Größe"))
    val sizes = listOf(tr("Klein"), tr("Normal"), tr("Groß"), tr("Sehr groß"))
    ChoiceTiles(OVERVIEW_TEXT_SIZES.indices.toList(), style.size.coerceIn(OVERVIEW_TEXT_SIZES.indices), { s -> change { it.copy(size = s) } },
        { "overview-text-size-$it" }, { sizes[it] }, height = 56.dp) { step, _ ->
        Text("A", style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp * OVERVIEW_TEXT_SIZES[step], fontWeight = FontWeight.SemiBold))
    }
    OptionHeading(tr("Zeilenabstand"))
    val spacings = listOf(tr("Eng"), tr("Normal"), tr("Weit"))
    ChoiceTiles(OVERVIEW_TEXT_SPACING.indices.toList(), style.spacing.coerceIn(OVERVIEW_TEXT_SPACING.indices), { s -> change { it.copy(spacing = s) } },
        { "overview-text-spacing-$it" }, { spacings[it] }, height = 56.dp) { step, chosen ->
        // Three lines, as far apart as the step sets them.
        val ink = if (chosen) colors.onPrimaryContainer else colors.onSurfaceVariant
        Canvas(Modifier.size(34.dp, 22.dp)) {
            val gap = size.height / 3f * OVERVIEW_TEXT_SPACING[step]
            val top = (size.height - gap * 2f) / 2f
            repeat(3) { i -> drawRoundRect(ink, Offset(0f, top + i * gap - 1.5f), Size(if (i == 2) size.width * .6f else size.width, 3f), CornerRadius(1.5f)) }
        }
        FittedText(spacings[step], Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelSmall.copy(textAlign = TextAlign.Center))
    }
    OptionHeading(tr("Hervorhebung"))
    ChoiceTiles(OverviewHighlight.entries, style.highlight, { h -> change { it.copy(highlight = h) } }, { "overview-highlight-${it.name}" },
        { it.title }) { highlight, _ ->
        val sample = when (highlight) { OverviewHighlight.COLOR -> Color(0xff2e8b57); OverviewHighlight.ACCENT -> colors.primary; OverviewHighlight.MONO -> colors.onSurface }
        val second = when (highlight) { OverviewHighlight.COLOR -> Color(0xffc2185b); else -> sample }
        // The sample sits on a small piece of page, so its colours read the same on a chosen and an unchosen tile.
        Row(Modifier.background(colors.surface, RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("8:15", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = sample)
            Text(tr("Ziel"), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = second)
        }
        FittedText(highlight.title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelSmall.copy(textAlign = TextAlign.Center))
    }
    OptionHeading(tr("Ausrichtung"))
    ChoiceTiles(listOf(false, true), style.centered, { c -> change { it.copy(centered = c) } }, { "overview-align-${if (it) "center" else "start"}" },
        { if (it) tr("Zentriert") else tr("Linksbündig") }, height = 56.dp) { centered, chosen ->
        val ink = if (chosen) colors.onPrimaryContainer else colors.onSurfaceVariant
        Canvas(Modifier.size(34.dp, 20.dp)) {
            listOf(1f, .66f, .84f).forEachIndexed { i, w ->
                val width = size.width * w
                drawRoundRect(ink, Offset(if (centered) (size.width - width) / 2f else 0f, i * size.height / 3f + 1f), Size(width, 3f), CornerRadius(1.5f))
            }
        }
        FittedText(if (centered) tr("Zentriert") else tr("Linksbündig"), Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelSmall.copy(textAlign = TextAlign.Center))
    }
}

/**
 * Build 161 · the text view's font: a field showing the font in its own letters; it opens the app's font window (the
 * same groups as under "Schriftart") as a pop-up. Its first entry leads back to the font the app uses.
 */
@Composable private fun OverviewFontField(fontId: String?, onSelect: (String?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val font = appFonts.firstOrNull { it.id == fontId }
    val appFamily = dev.ambivalenton.openv.ui.theme.LocalAppVisuals.current.fontFamily
    val family = font?.let { appFontFamily(it.id) } ?: appFamily
    Surface(onClick = { open = true }, modifier = Modifier.fillMaxWidth().testTag("overview-font-select"), shape = appCorner(16.dp),
        color = colors.surfaceContainerHigh, border = BorderStroke(1.dp, colors.outlineVariant)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(Modifier.size(44.dp), shape = androidx.compose.foundation.shape.CircleShape, color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer) {
                Box(contentAlignment = Alignment.Center) { Text("Aa", style = MaterialTheme.typography.titleLarge.copy(fontFamily = family)) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                FittedText(font?.name ?: tr("App-Schrift"), Modifier.fillMaxWidth().testTag("overview-font-current"),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = family))
                Text(if (font == null) tr("Die Schrift, die die App gerade nutzt.") else tr(font.descriptionKey),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2)
            }
            AppIcon(R.drawable.ic_expand, tr("Schriftart wählen"))
        }
    }
    if (open) FontPickerSheet(fontId, { id -> onSelect(id); open = false }, { open = false },
        title = tr("Schrift der Übersicht"), defaultName = tr("App-Schrift"),
        defaultChosen = tr("Die Schrift, die die App gerade nutzt."), defaultOther = tr("Zurück zur Schrift der App."),
        defaultFamily = appFamily)
}

/** Build 161 · options of the screen view: the display type (as it looks), the text size and the running text. */
@Composable private fun OverviewScreenOptions(style: OverviewScreenStyle, store: StoredState?, change: ((OverviewScreenStyle) -> OverviewScreenStyle) -> Unit) {
    val colors = MaterialTheme.colorScheme
    OptionHeading(tr("Bildschirm"))
    LazyRow(Modifier.fillMaxWidth().testTag("overview-screen-designs"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(OVERVIEW_SCREENS, key = { it.name }) { design ->
            val chosen = design == style.shownDesign
            val rim by animateColorAsState(if (chosen) colors.primary else colors.outlineVariant, label = "screen-rim")
            Surface(Modifier.width(168.dp).testTag("overview-screen-${design.name}")
                .selectable(chosen, role = Role.RadioButton, onClick = { change { it.copy(design = design) } })
                .semantics { contentDescription = design.title },
                shape = appCorner(14.dp), border = BorderStroke(if (chosen) 2.dp else 1.dp, rim), color = colors.surfaceContainer) {
                Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (store != null) BoardDesignStrip(store, design, Modifier.clip(appCorner(10.dp)))
                    FittedText(design.title, Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        style = MaterialTheme.typography.labelMedium.copy(textAlign = TextAlign.Center))
                }
            }
        }
    }
    OptionHeading(tr("Schriftgröße auf dem Bildschirm"))
    val sizes = listOf(tr("Normal"), tr("Groß"), tr("Sehr groß"))
    ChoiceTiles(OVERVIEW_SCREEN_SIZES.indices.toList(), style.size.coerceIn(OVERVIEW_SCREEN_SIZES.indices), { s -> change { it.copy(size = s) } },
        { "overview-screen-size-$it" }, { sizes[it] }, height = 56.dp) { step, _ ->
        Text("A", style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp * OVERVIEW_SCREEN_SIZES[step], fontWeight = FontWeight.SemiBold))
        FittedText(sizes[step], Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelSmall.copy(textAlign = TextAlign.Center))
    }
    ToggleRow(tr("Laufschrift"), tr("Zu lange Ziele laufen durch, so wie es der gewählte Bildschirm kann. Im Ruhemodus und beim Energiesparen stehen sie still."),
        style.ticker) { on -> change { it.copy(ticker = on) } }
}

/** Build 161 · options of the card view: layout (drawn as small sketches), colours and symbol. */
@Composable private fun OverviewCardOptions(style: OverviewCardStyle, change: ((OverviewCardStyle) -> OverviewCardStyle) -> Unit) {
    val colors = MaterialTheme.colorScheme
    OptionHeading(tr("Layout"))
    ChoiceTiles(OverviewCardLayout.entries, style.layout, { l -> change { it.copy(layout = l) } }, { "overview-card-layout-${it.name}" },
        { it.title }, height = 84.dp, columns = 4) { layout, chosen ->
        val ink = if (chosen) colors.primary else colors.onSurfaceVariant
        val soft = ink.copy(alpha = .35f)
        Canvas(Modifier.size(52.dp, 36.dp)) {
            val r = CornerRadius(3f)
            drawRoundRect(soft, Offset.Zero, size, CornerRadius(8f), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            when (layout) {
                OverviewCardLayout.DETAILED -> {
                    drawCircle(ink, 4.5f, Offset(9f, 10f)); drawRoundRect(ink, Offset(17f, 7.5f), Size(size.width * .5f, 5f), r)
                    for (i in 0..2) drawRoundRect(soft, Offset(6f + i * (size.width - 12f) / 3f, 20f), Size((size.width - 12f) / 3f - 3f, 9f), r)
                }
                OverviewCardLayout.COMPACT -> {
                    drawCircle(ink, 4.5f, Offset(9f, size.height / 2)); drawRoundRect(ink, Offset(17f, size.height / 2 - 4f), Size(size.width * .36f, 4f), r)
                    drawRoundRect(ink, Offset(size.width - 18f, size.height / 2 - 6f), Size(12f, 6f), r)
                    drawRoundRect(soft, Offset(size.width - 18f, size.height / 2 + 2f), Size(12f, 3f), r)
                }
                OverviewCardLayout.TIMELINE -> {
                    drawCircle(ink, 4.5f, Offset(9f, 10f)); drawRoundRect(ink, Offset(17f, 7.5f), Size(size.width * .5f, 5f), r)
                    drawRoundRect(soft, Offset(6f, 25f), Size(size.width - 12f, 2f), r)
                    drawRoundRect(ink, Offset(10f, 22f), Size(size.width * .32f, 8f), CornerRadius(4f))
                    drawRoundRect(ink.copy(alpha = .7f), Offset(size.width * .55f, 22f), Size(size.width * .3f, 8f), CornerRadius(4f))
                }
                OverviewCardLayout.COUNTDOWN -> {
                    // A big number, a rule, two short lines.
                    drawRoundRect(ink, Offset(6f, 8f), Size(11f, 14f), r); drawRoundRect(soft, Offset(6f, 25f), Size(11f, 3f), r)
                    drawRoundRect(soft, Offset(21f, 7f), Size(1.6f, size.height - 14f), r)
                    drawRoundRect(ink, Offset(26f, 9f), Size(size.width - 32f, 5f), r)
                    drawRoundRect(soft, Offset(26f, 18f), Size(size.width * .3f, 4f), r)
                    drawRoundRect(ink.copy(alpha = .7f), Offset(26f, 25f), Size(10f, 4f), CornerRadius(2f))
                }
                OverviewCardLayout.TICKET -> {
                    // Stub and perforation with its two notches.
                    val x = size.width * .36f
                    drawCircle(soft, 4f, Offset(x, 0f)); drawCircle(soft, 4f, Offset(x, size.height))
                    var y = 6f; while (y < size.height - 6f) { drawRect(soft, Offset(x - .8f, y), Size(1.6f, 3f)); y += 6f }
                    drawRoundRect(ink, Offset(5f, 11f), Size(x - 10f, 7f), r); drawRoundRect(soft, Offset(5f, 21f), Size(x - 12f, 3f), r)
                    drawRoundRect(ink, Offset(x + 5f, 9f), Size(size.width - x - 11f, 5f), r)
                    drawRoundRect(soft, Offset(x + 5f, 18f), Size((size.width - x) * .5f, 4f), r)
                    drawRoundRect(ink.copy(alpha = .7f), Offset(x + 5f, 25f), Size(9f, 4f), CornerRadius(2f))
                }
                OverviewCardLayout.STATIONS -> {
                    // Three stops on a line with their names.
                    drawLine(ink.copy(alpha = .7f), Offset(10f, 8f), Offset(10f, size.height - 8f), 2f)
                    for (i in 0..2) {
                        val y = 8f + i * (size.height - 16f) / 2f
                        drawCircle(ink, if (i == 1) 2.6f else 3.4f, Offset(10f, y))
                        drawRoundRect(if (i == 1) soft else ink, Offset(17f, y - 2f), Size(size.width * (if (i == 1) .4f else .55f), 4f), r)
                    }
                }
                OverviewCardLayout.POSTER -> {
                    // A tinted card, a big headline and a watermark.
                    drawRoundRect(ink.copy(alpha = .14f), Offset(2f, 2f), Size(size.width - 4f, size.height - 4f), CornerRadius(7f))
                    drawCircle(ink.copy(alpha = .22f), 11f, Offset(size.width - 7f, 7f))
                    drawRoundRect(ink, Offset(6f, 8f), Size(size.width * .58f, 7f), r)
                    drawRoundRect(ink, Offset(6f, 22f), Size(size.width * .3f, 8f), r)
                    drawRoundRect(soft, Offset(size.width - 18f, 25f), Size(12f, 5f), r)
                }
                OverviewCardLayout.SIGNS -> {
                    // Line signs with chevrons between them.
                    drawRoundRect(soft, Offset(6f, 6f), Size(size.width * .45f, 4f), r)
                    drawRoundRect(ink, Offset(6f, 15f), Size(13f, 9f), CornerRadius(3f))
                    drawRoundRect(ink.copy(alpha = .7f), Offset(25f, 15f), Size(13f, 9f), CornerRadius(3f))
                    drawLine(soft, Offset(20.5f, 17f), Offset(23f, 19.5f), 1.4f); drawLine(soft, Offset(23f, 19.5f), Offset(20.5f, 22f), 1.4f)
                    drawRoundRect(soft, Offset(6f, 28f), Size(size.width * .5f, 3f), r)
                }
            }
        }
        FittedText(layout.title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelSmall.copy(textAlign = TextAlign.Center))
    }
    ToggleRow(tr("Farben der Favoriten"), tr("Ziel und Zeiten in der Farbe des Favoriten, sonst in der Textfarbe."), style.colored) { on ->
        change { it.copy(colored = on) }
    }
    ToggleRow(tr("Symbol des Favoriten"), null, style.icon) { on -> change { it.copy(icon = on) } }
}

/** Build 161 · one detail the overview can show, with its symbol and group. */
internal class OverviewDetail(val id: String, val label: String, val icon: Int, val group: String,
    val get: (OverviewSettings) -> Boolean, val set: (OverviewSettings, Boolean) -> OverviewSettings)

internal fun overviewDetails(): List<OverviewDetail> = listOf(
    OverviewDetail("departure", tr("Abfahrtszeit"), R.drawable.ic_clock, tr("Zeiten"), { it.showDepartureTime }) { s, v -> s.copy(showDepartureTime = v) },
    OverviewDetail("arrival", tr("Ankunftszeit"), R.drawable.ic_pin, tr("Zeiten"), { it.showArrivalTime }) { s, v -> s.copy(showArrivalTime = v) },
    OverviewDetail("duration", tr("Gesamtdauer"), R.drawable.ic_timeline_outline, tr("Zeiten"), { it.showDuration }) { s, v -> s.copy(showDuration = v) },
    OverviewDetail("wait", tr("Wartezeit beim Umsteigen"), R.drawable.ic_coffee, tr("Zeiten"), { it.showWaitTimes }) { s, v -> s.copy(showWaitTimes = v) },
    OverviewDetail("origin", tr("Starthaltestelle"), R.drawable.ic_stop, tr("Orte"), { it.showOriginStop }) { s, v -> s.copy(showOriginStop = v) },
    OverviewDetail("destination", tr("Name des Favoriten oder Ziels"), R.drawable.ic_place, tr("Orte"), { it.showDestination }) { s, v -> s.copy(showDestination = v) },
    OverviewDetail("platforms", tr("Gleis- / Bussteig-Angaben"), R.drawable.ic_nearest_stop, tr("Orte"), { it.showPlatforms }) { s, v -> s.copy(showPlatforms = v) },
    OverviewDetail("transport", tr("Verkehrsmittel"), R.drawable.ic_train, tr("Unterwegs"), { it.showTransport }) { s, v -> s.copy(showTransport = v) },
    OverviewDetail("lines", tr("Liniennamen / Liniennummern"), R.drawable.ic_bus, tr("Unterwegs"), { it.showLineNames }) { s, v -> s.copy(showLineNames = v) },
    OverviewDetail("transfers", tr("Anzahl Umstiege"), R.drawable.ic_refresh, tr("Unterwegs"), { it.showTransfers }) { s, v -> s.copy(showTransfers = v) },
    OverviewDetail("walks", tr("Fußwege"), R.drawable.ic_walk, tr("Unterwegs"), { it.showWalks }) { s, v -> s.copy(showWalks = v) },
    OverviewDetail("weather", tr("Wetter bei der Ankunft"), R.drawable.ic_park, tr("Extras"), { it.showWeather }) { s, v -> s.copy(showWeather = v) },
)

/**
 * Build 161 · "Welche Angaben die Übersicht zeigt": instead of a list of check boxes, the details as pills grouped by
 * times, places and the way; a tap switches a pill (it bounces, fills with the accent and shows its tick). Three
 * presets set several at once, and a counter tells how many are on. The weather's privacy note stays at its pill.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun OverviewDetailChooser(settings: OverviewSettings, framed: Boolean = true, expanded: Boolean = true,
    onChange: ((OverviewSettings) -> OverviewSettings) -> Unit) {
    val calm = calmMotion()
    val details = remember { overviewDetails() }
    val on = details.count { it.get(settings) }
    val presets = listOf(SentencePreset.COMPACT to tr("Knapp"), SentencePreset.EVERYDAY to tr("Alltag"), SentencePreset.DETAILED to tr("Ausführlich"))
    val preset = settings.sentencePreset()
    val chosen = presets.indexOfFirst { it.first == preset }.takeIf { it >= 0 }
    val frame: @Composable (@Composable () -> Unit) -> Unit = if (framed) { inner -> SettingsCard(Modifier.testTag("overview-details-frame")) { inner() } }
        else { inner -> Box(Modifier.fillMaxWidth().testTag("overview-details-frame")) { inner() } }
    frame {
        Column(Modifier.padding(if (framed) 14.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (framed) tr("Angaben in der Übersicht") else tr("Schnellwahl"), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                // Build 162: "Eigene Auswahl" fades in beside the counter instead of pushing the pills down.
                val own by animateFloatAsState(if (chosen == null) 1f else 0f, if (calm) snap() else tween(160), label = "overview-details-own")
                if (own > .01f) Text(tr("Eigene Auswahl"), Modifier.graphicsLayer { alpha = own }.testTag("overview-details-own"),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                // The counter rolls like a number wheel.
                AnimatedContent(on, transitionSpec = {
                    if (calm) fadeIn(snap()) togetherWith fadeOut(snap())
                    else (slideInVertically(spring(dampingRatio = .6f, stiffness = Spring.StiffnessMedium)) { if (targetState > initialState) it else -it } + fadeIn()) togetherWith
                        (slideOutVertically(spring(stiffness = Spring.StiffnessMedium)) { if (targetState > initialState) -it else it } + fadeOut())
                }, label = "overview-details-count") { count ->
                    Text(tr("%1\$s von %2\$s", count, details.size), Modifier.testTag("overview-details-count"),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            PresetTrack(chosen, presets.map { it.second }, calm,
                { "overview-details-preset-${presets[it].first.name}" }) { i -> onChange { it.withSentencePreset(presets[i].first) } }
            // Build 162: on the design page the single pills fold away below the quick choice.
            CalmVisibility(expanded, enter = fadeIn(tween(180)) + androidx.compose.animation.expandVertically(
                spring(dampingRatio = .9f, stiffness = Spring.StiffnessMediumLow), expandFrom = Alignment.Top),
                exit = fadeOut(tween(120)) + androidx.compose.animation.shrinkVertically(spring(stiffness = Spring.StiffnessMedium), shrinkTowards = Alignment.Top),
                label = "overview-detail-pills") {
                Column(Modifier.fillMaxWidth().testTag("overview-detail-pills"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    details.groupBy { it.group }.forEach { (group, items) ->
                        Text(group, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items.forEach { detail -> DetailPill(detail, detail.get(settings), calm) { v -> onChange { detail.set(it, v) } } }
                        }
                    }
                    CalmVisibility(settings.showWeather,
                        enter = fadeIn() + androidx.compose.animation.expandVertically(),
                        exit = fadeOut() + androidx.compose.animation.shrinkVertically()) {
                        Text(tr("Zeigt das Wetter am Ziel. Dafür erhält Open-Meteo den Zielort. Ohne Wetterdaten bleibt die Verbindung sichtbar."),
                            Modifier.testTag("weather-privacy-note"), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/**
 * Build 161 · the three starting points (Knapp · Alltag · Ausführlich) as one track with a pill that springs to the one
 * chosen. When the details no longer match a starting point, the pill lets go (build 162: "Eigene Auswahl" stands beside the counter).
 */
@Composable private fun PresetTrack(selected: Int?, names: List<String>, calm: Boolean, tag: (Int) -> String, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var last by remember { mutableIntStateOf(selected ?: 1) }
    if (selected != null) last = selected
    val place by animateFloatAsState(last.toFloat(), if (calm) snap() else spring(dampingRatio = .62f, stiffness = Spring.StiffnessMediumLow),
        label = "preset-place")
    val held by animateFloatAsState(if (selected != null) 1f else 0f, if (calm) snap() else spring(dampingRatio = .55f, stiffness = Spring.StiffnessMediumLow),
        label = "preset-held")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(50))
            .background(colors.surfaceContainerHighest).padding(4.dp)) {
            val segment = maxWidth / names.size
            Box(Modifier.matchParentSize().wrapContentWidth(Alignment.Start)) {
                Box(Modifier.offset { IntOffset((place * segment.toPx()).roundToInt(), 0) }.width(segment).fillMaxHeight()
                    .graphicsLayer { alpha = held; scaleX = .86f + .14f * held; scaleY = .86f + .14f * held }
                    .background(colors.primary, RoundedCornerShape(50)))
            }
            Row(Modifier.fillMaxWidth()) {
                names.forEachIndexed { i, name ->
                    val chosen = selected == i
                    val ink by animateColorAsState(if (chosen) colors.onPrimary else colors.onSurfaceVariant,
                        if (calm) snap() else spring(stiffness = Spring.StiffnessMediumLow), label = "preset-ink")
                    Box(Modifier.weight(1f).heightIn(min = 36.dp).clip(RoundedCornerShape(50)).testTag(tag(i))
                        .selectable(chosen, role = Role.RadioButton, onClick = { onSelect(i) }), contentAlignment = Alignment.Center) {
                        FittedText(name, Modifier.fillMaxWidth().padding(horizontal = 6.dp), color = ink,
                            style = MaterialTheme.typography.labelLarge.copy(textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        }
    }
}

/** One detail as a pill: symbol, name and – when on – a tick that grows in; a tap gives a short spring. */
@Composable private fun DetailPill(detail: OverviewDetail, checked: Boolean, calm: Boolean, onToggle: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val bounce = remember { Animatable(1f) }
    LaunchedEffect(checked) {
        if (calm) return@LaunchedEffect
        bounce.snapTo(.9f)
        bounce.animateTo(1f, spring(dampingRatio = .38f, stiffness = Spring.StiffnessMedium))
    }
    val fill by animateColorAsState(if (checked) colors.primaryContainer else colors.surfaceContainerHigh,
        if (calm) snap() else spring(stiffness = Spring.StiffnessMediumLow), label = "detail-fill")
    val ink by animateColorAsState(if (checked) colors.onPrimaryContainer else colors.onSurfaceVariant,
        if (calm) snap() else spring(stiffness = Spring.StiffnessMediumLow), label = "detail-ink")
    val rim by animateColorAsState(if (checked) colors.primary.copy(alpha = .7f) else colors.outlineVariant,
        if (calm) snap() else spring(stiffness = Spring.StiffnessMediumLow), label = "detail-rim")
    Surface(Modifier.heightIn(min = 44.dp).graphicsLayer { scaleX = bounce.value; scaleY = bounce.value }
        .testTag("overview-detail-${detail.id}")
        .toggleable(checked, role = Role.Checkbox, onValueChange = onToggle),
        shape = RoundedCornerShape(50), color = fill, contentColor = ink, border = BorderStroke(1.dp, rim)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // Build 162: symbol and tick swap in one fixed place, so the pill keeps its width and no pill moves.
            val tick by animateFloatAsState(if (checked) 1f else 0f,
                if (calm) snap() else spring(dampingRatio = .45f, stiffness = Spring.StiffnessMedium), label = "detail-tick")
            Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                if (tick < .99f) AppIcon(detail.icon, null, Modifier.size(18.dp).graphicsLayer { alpha = 1f - tick; scaleX = 1f - .4f * tick; scaleY = 1f - .4f * tick })
                if (tick > .01f) AppIcon(R.drawable.ic_check, null, Modifier.size(18.dp).graphicsLayer { alpha = tick.coerceIn(0f, 1f); scaleX = tick; scaleY = tick })
            }
            Text(detail.label, style = MaterialTheme.typography.labelLarge)
        }
    }
}
