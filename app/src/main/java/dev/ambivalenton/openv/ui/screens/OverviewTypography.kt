// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
// Modified for the Öpen-V 1.0 FOSS release (2026-10-27).

package dev.ambivalenton.openv.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.ambivalenton.openv.color.utilities.Hct
import dev.ambivalenton.openv.data.model.*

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
                fontSize =
                    if (part.emphasis in setOf(OverviewEmphasis.TIME, OverviewEmphasis.PLACE))
                        baseSize * 1.2f
                    else baseSize,
                fontWeight = if (part.emphasis == OverviewEmphasis.TIME) FontWeight.Bold else null,
                fontStyle = if (part.emphasis == OverviewEmphasis.PLACE) FontStyle.Italic else null,
            )
        ) {
            append(part.text)
        }
    }
}

/*
 * Build 141 · the overview's sentences, readable on every backdrop and a little alive.
 *  - Coloured parts (times, places, platforms, values) carry a contour in the sentence's own colour: white text gives
 *    them a white contour, black text a black one – coloured words never sink into a coloured backdrop.
 *  - Times lie on a soft capsule in their colour, like a stamp on a ticket. It sweeps in with a spring when the sentence
 *    is new or a time changes (a delay, a new connection) – not on every scroll, not with reduced motion.
 *  - On a busy backdrop (designs with their own backdrop, a chosen background) all words get a quiet halo of the ground
 *    colour, so the sentence stands on its own without a card.
 * Four texts with the same style and width lie on top of each other (halo, contour, capsules behind the text), so the
 * layouts agree to the pixel; only the top one is read by TalkBack.
 */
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

/** [text] drawn as nothing but [style]d strokes: everything (or only [marks]) in [color]. */
private fun strokeCopy(text: AnnotatedString, marks: List<OverviewMark>?, color: Color, width: Float): AnnotatedString =
    AnnotatedString.Builder(text).apply {
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width, join = androidx.compose.ui.graphics.StrokeJoin.Round,
            cap = androidx.compose.ui.graphics.StrokeCap.Round)
        if (marks == null) addStyle(SpanStyle(color = color, drawStyle = stroke), 0, text.length)
        else {
            addStyle(SpanStyle(color = Color.Transparent), 0, text.length)
            marks.forEach { addStyle(SpanStyle(color = color, drawStyle = stroke), it.start, it.end) }
        }
    }.toAnnotatedString()

@Composable
internal fun OverviewStoryText(
    text: AnnotatedString,
    parts: List<OverviewTextPart>,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    /** Sweep the capsules in (a new sentence or a changed time). */
    sweep: Boolean = true,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val visuals = dev.ambivalenton.openv.ui.theme.LocalAppVisuals.current
    val quiet = dev.ambivalenton.openv.ui.theme.LocalAppSettings.current.reduceMotion
    val ground = MaterialTheme.colorScheme.background
    val dark = ground.luminance() < .3f
    val highContrast = visuals.readability.contrast == AppContrast.HIGH
    val theme = visuals.theme
    val busy = !highContrast && (dev.ambivalenton.openv.ui.theme.LocalWallpaperStage.current?.current != null ||
        theme != null && theme.language != DesignLanguage.MATERIAL && (theme.backdrop ?: theme.language.spec.backdrop) != LanguageBackdrop.PLAIN)
    val marks = androidx.compose.runtime.remember(parts, text) { overviewMarks(parts, text) }
    val contour = with(density) { OVERVIEW_CONTOUR.toPx() }
    val halo = with(density) { OVERVIEW_HALO.toPx() }
    val contourText = androidx.compose.runtime.remember(text, marks, color, contour) { strokeCopy(text, marks, color, contour) }
    val haloText = androidx.compose.runtime.remember(text, ground, halo, busy) {
        if (busy) strokeCopy(text, null, ground.copy(alpha = if (dark) .55f else .6f), halo) else null
    }
    val progress = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(if (sweep && !quiet) 0f else 1f) }
    androidx.compose.runtime.LaunchedEffect(text, sweep, quiet) {
        if (!sweep || quiet) { progress.snapTo(1f); return@LaunchedEffect }
        progress.snapTo(0f)
        progress.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .62f, stiffness = 260f))
    }
    var layout by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    val capsuleAlpha = if (dark) .24f else .16f
    val padX = with(density) { 5.dp.toPx() }; val padY = with(density) { 1.5.dp.toPx() }
    androidx.compose.foundation.layout.Box(modifier) {
        val fill = androidx.compose.ui.Modifier.fillMaxWidth()
        // The capsules lie behind every layer of the words.
        androidx.compose.foundation.layout.Box(fill.drawBehind {
            val l = layout ?: return@drawBehind
            val t = progress.value
            if (t <= 0f) return@drawBehind
            marks.filter { it.capsule && it.end <= l.layoutInput.text.length }.forEach { mark ->
                val first = l.getLineForOffset(mark.start); val last = l.getLineForOffset((mark.end - 1).coerceAtLeast(mark.start))
                for (line in first..last) {
                    val s = maxOf(mark.start, l.getLineStart(line)); val e = minOf(mark.end, l.getLineEnd(line, visibleEnd = true))
                    if (e <= s) continue
                    val box = l.getBoundingBox(s)
                    val a = l.getHorizontalPosition(s, true); val b = l.getHorizontalPosition(e, true)
                    val left = minOf(a, b) - padX; val right = maxOf(a, b) + padX
                    val width = (right - left) * t.coerceAtMost(1.04f)
                    val top = box.top - padY; val bottom = box.bottom + padY
                    drawRoundRect(mark.color.copy(alpha = capsuleAlpha * t.coerceIn(0f, 1f)), androidx.compose.ui.geometry.Offset(left, top),
                        androidx.compose.ui.geometry.Size(width, bottom - top), androidx.compose.ui.geometry.CornerRadius((bottom - top) / 2f))
                }
            }
        }) {
            if (haloText != null) Text(haloText, fill.clearAndSetSemantics {}, style = style)
            Text(contourText, fill.clearAndSetSemantics {}, style = style)
            Text(text, fill, style = style, color = color, onTextLayout = { layout = it })
        }
    }
}

/** How wide the contour of a coloured word is (half of it lies outside the letters). */
private val OVERVIEW_CONTOUR = 2.dp
/** How wide the quiet halo around all words on a busy backdrop is. */
private val OVERVIEW_HALO = 6.dp
