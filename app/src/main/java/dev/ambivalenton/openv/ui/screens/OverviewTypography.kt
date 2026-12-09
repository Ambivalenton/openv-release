// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
// Modified for the Öpen-V 1.0 FOSS release (2026-10-27).

package dev.ambivalenton.openv.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import dev.ambivalenton.openv.ui.components.AppCard
import dev.ambivalenton.openv.ui.theme.appCorner
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ambivalenton.openv.color.utilities.Hct
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.LocalAppVisuals
import dev.ambivalenton.openv.ui.theme.LocalWallpaperStage
import dev.ambivalenton.openv.ui.theme.readableForeground

internal val OVERVIEW_BODY_SIZE = 19.sp
internal val OVERVIEW_LINE_HEIGHT = 31.sp
internal val OVERVIEW_HEADER_SIZE = 16.sp

internal data class OverviewHighlightColors(val original: Color, val tonal: Color)

/** Times preserve the exact selected ARGB; other highlights change only its HCT tone. */
internal fun overviewHighlightColors(original: Color, dark: Boolean): OverviewHighlightColors {
    val source = Hct.fromInt(original.toArgb())
    val tone = (source.tone + if (dark) 18.0 else -18.0).coerceIn(0.0, 100.0)
    val tonal =
        Color(Hct.from(source.hue, source.chroma, tone).toInt()).copy(alpha = original.alpha)
    return OverviewHighlightColors(original, tonal)
}

@Composable
internal fun overviewFavoriteHighlights(seed: Long?): OverviewHighlightColors {
    val scheme = MaterialTheme.colorScheme
    val original = seed?.let { Color(it) } ?: scheme.primary
    return overviewHighlightColors(original, scheme.background.luminance() < .3f)
}

internal fun overviewAnnotatedString(
    parts: List<OverviewTextPart>,
    accent: Color,
    baseSize: TextUnit = OVERVIEW_BODY_SIZE,
    mutedAccent: Color = accent,
    originAccent:Color=accent,
    originMutedAccent:Color=mutedAccent,
): AnnotatedString = buildAnnotatedString {
    parts.forEach { part ->
        withStyle(
            SpanStyle(
                color =
                    when (part.emphasis) {
                        OverviewEmphasis.NORMAL -> Color.Unspecified
                        OverviewEmphasis.TIME, OverviewEmphasis.PLACE -> if(part.role in setOf(OverviewTextRole.DEPARTURE_TIME,OverviewTextRole.ORIGIN_PLACE,OverviewTextRole.BOARDING_PLATFORM))originAccent else accent
                        else -> if(part.role in setOf(OverviewTextRole.DEPARTURE_TIME,OverviewTextRole.ORIGIN_PLACE,OverviewTextRole.BOARDING_PLATFORM))originMutedAccent else mutedAccent
                    },
                fontSize = baseSize,
                fontWeight = when (part.emphasis) {
                    OverviewEmphasis.TIME -> FontWeight.SemiBold
                    OverviewEmphasis.PLACE -> FontWeight.Medium
                    else -> null
                },
            )
        ) {
            append(part.text)
        }
    }
}

internal data class OverviewMark(val start: Int, val end: Int, val color: Color, val capsule: Boolean)

/** The coloured parts of [parts] in [text] (built by [overviewAnnotatedString] from the same parts). */
internal fun overviewMarks(parts: List<OverviewTextPart>, text: AnnotatedString): List<OverviewMark> {
    var offset = 0
    return parts.mapNotNull { part ->
        val start = offset; offset += part.text.length
        if (part.emphasis == OverviewEmphasis.NORMAL || part.text.isBlank()) return@mapNotNull null
        val color = text.spanStyles.lastOrNull { it.start <= start && it.end >= start + part.text.length && it.item.color.isSpecified }?.item?.color
            ?: return@mapNotNull null
        // Without the spaces around it.
        val lead = part.text.length - part.text.trimStart().length
        val trail = part.text.length - part.text.trimEnd().length
        OverviewMark(start + lead, start + part.text.length - trail, color, part.emphasis == OverviewEmphasis.TIME)
    }
}

/** Inline clocks reserve the same space that they draw, including the gaps around the capsule. */
@Composable
internal fun OverviewStoryText(
    text: AnnotatedString,
    parts: List<OverviewTextPart>,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    sweep: Boolean = true,
    /** Build 147: the colour the sentence lies on – its box, or the page itself. */
    ground: Color = MaterialTheme.colorScheme.background,
    boxed: Boolean = false,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val visuals = LocalAppVisuals.current
    val quiet = LocalAppSettings.current.reduceMotion
    val dark = ground.luminance() < .3f
    val highContrast = visuals.readability.contrast == AppContrast.HIGH
    val theme = visuals.theme
    val busy = !boxed && !highContrast && (LocalWallpaperStage.current?.current != null ||
        theme != null && theme.language != DesignLanguage.MATERIAL &&
        (theme.backdrop ?: theme.language.spec.backdrop) != LanguageBackdrop.PLAIN)
    val marks = remember(parts, text) { overviewMarks(parts, text) }
    val clockStyle = remember(style) {
        style.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "'tnum' 1",
            lineHeight = TextUnit.Unspecified, shadow = null)
    }
    val progress = remember { Animatable(if (sweep && !quiet) 0f else 1f) }
    LaunchedEffect(text.text, sweep, quiet) {
        progress.snapTo(if (sweep && !quiet) 0f else 1f)
        if (sweep && !quiet) progress.animateTo(1f, spring(dampingRatio = .79f, stiffness = 330f))
    }

    BoxWithConstraints(modifier) {
        val widthPx = constraints.maxWidth
        val (paragraph, inlineClocks) = remember(text, marks, clockStyle, color, ground, dark, highContrast, widthPx, density, measurer) {
            val inline = mutableMapOf<String, InlineTextContent>()
            val horizontalExtra = with(density) { 16.dp.roundToPx() }
            val paragraph = buildAnnotatedString {
                var cursor = 0
                marks.forEachIndexed { index, mark ->
                    append(text.subSequence(cursor, mark.start))
                    val label = text.text.substring(mark.start, mark.end)
                    val ink = storyInk(if (highContrast) color else mark.color, ground)
                    val measured = if (mark.capsule) measurer.measure(
                        AnnotatedString(label), clockStyle, softWrap = false, maxLines = 1,
                    ).size else null
                    if (measured != null && measured.width + horizontalExtra <= widthPx) {
                        val id = "overview-time-$index"
                        val accent = if (highContrast) color else mark.color
                        val fill = lerp(ground, accent, if (dark) .20f else .14f)
                        val clockInk = storyInk(ink, fill)
                        val placeholder = with(density) {
                            Placeholder(
                                (measured.width + horizontalExtra).toSp(),
                                (measured.height + 4.dp.roundToPx()).toSp(),
                                PlaceholderVerticalAlign.TextCenter,
                            )
                        }
                        appendInlineContent(id, label)
                        inline[id] = InlineTextContent(placeholder) {
                            Box(
                                Modifier.fillMaxSize().testTag(id).drawBehind {
                                    val gap = 2.dp.toPx()
                                    val height = size.height - 2.dp.toPx()
                                    val t = progress.value.coerceIn(0f, 1f)
                                    drawRoundRect(
                                        color = lerp(ground, fill, .60f + .40f * t),
                                        topLeft = Offset(gap, 1.dp.toPx()),
                                        size = Size((size.width - gap * 2f).coerceAtLeast(0f), height),
                                        cornerRadius = CornerRadius(height / 2f),
                                    )
                                },
                                contentAlignment = Alignment.Center,
                            ) {
                                BasicText(label, Modifier.clearAndSetSemantics {}, style = clockStyle.copy(color = clockInk),
                                    maxLines = 1, softWrap = false)
                            }
                        }
                    } else {
                        val from = length
                        append(keptTogether(text.subSequence(mark.start, mark.end)))
                        addStyle(SpanStyle(color = ink), from, length)
                    }
                    cursor = mark.end
                }
                append(text.subSequence(cursor, text.length))
            }
            paragraph to inline
        }
        // Build 147: balanced lines – every line about as long as the others, no lonely word at the end.
        val balanced = style.copy(lineBreak = OVERVIEW_LINE_BREAK, hyphens = Hyphens.None)
        val storyStyle = if (busy) {
            balanced.copy(shadow = Shadow(ground.copy(alpha = .8f), blurRadius = with(density) { 3.dp.toPx() }))
        } else balanced
        Text(paragraph, Modifier.fillMaxWidth(), style = storyStyle, color = color, inlineContent = inlineClocks)
    }
}

/** A coloured place, time or value stays on one line, unless it is too long to ever fit. */
internal fun keptTogether(part: AnnotatedString): AnnotatedString =
    if (part.text.trim().length > OVERVIEW_KEEP_TOGETHER) part
    else AnnotatedString(part.text.replace(' ', '\u00A0'), part.spanStyles, part.paragraphStyles)
internal const val OVERVIEW_KEEP_TOGETHER = 24
internal val OVERVIEW_LINE_BREAK = LineBreak(LineBreak.Strategy.Balanced, LineBreak.Strictness.Normal, LineBreak.WordBreak.Default)

/** Build 147 · each sentence of the overview lies in a box of its own, in the look of the overview's cards. */
@Composable
internal fun OverviewStoryBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.(ground: Color) -> Unit) {
    val ground = MaterialTheme.colorScheme.surfaceContainerLow
    AppCard(
        shape = appCorner(28.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        colors = CardDefaults.cardColors(containerColor = ground),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 16.dp)) { content(ground) }
    }
}

private fun storyInk(accent: Color, ground: Color): Color =
    Color(readableForeground(accent.toArgb().toLong() and 0xffffffffL, ground.toArgb().toLong() and 0xffffffffL, minimum = 5.2))

/** Build 161 · the colours a sentence marks places and times with. */
internal data class OverviewAccents(val accent: Color, val muted: Color, val origin: Color, val originMuted: Color)

/**
 * Build 161 · the marks of the text view: each favourite in its colours, all in the theme's accent, or black and white
 * (the text colour; places and times then stand out by weight and their capsules alone) (pure, unit-tested).
 */
internal fun overviewAccents(highlight: OverviewHighlight, own: OverviewAccents, primary: Color, ink: Color): OverviewAccents = when (highlight) {
    OverviewHighlight.COLOR -> own
    OverviewHighlight.ACCENT -> OverviewAccents(primary, primary.copy(alpha = .82f), primary, primary.copy(alpha = .82f))
    OverviewHighlight.MONO -> OverviewAccents(ink, ink, ink, ink)
}

/** Build 161 · the text view's style on top of [base]: its own font ([family], null keeps the app's) and alignment. */
internal fun TextStyle.overviewText(style: OverviewTextStyle, family: androidx.compose.ui.text.font.FontFamily?): TextStyle = copy(
    fontFamily = family ?: fontFamily,
    textAlign = if (style.centered) androidx.compose.ui.text.style.TextAlign.Center else textAlign,
)
