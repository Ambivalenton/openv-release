// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.theme.appCorner
import kotlin.math.abs
import kotlin.math.max

/**
 * Build 162 · the position on a slider with a separate "Aus" dot left of its track: null is the dot (off),
 * otherwise a value of [range], snapped to the nearest of [stops] where the slider has stops (pure, unit-tested).
 * [x] is measured from the left edge; the dot takes [dotEnd], the track runs from [trackStart] to [trackEnd].
 */
internal fun offDotValueAt(x: Float, dotEnd: Float, trackStart: Float, trackEnd: Float, range: ClosedFloatingPointRange<Float>,
                           stops: List<Float>?, hasOff: Boolean): Float? {
    if (hasOff && x < (dotEnd + trackStart) / 2f) return null
    val fraction = ((x - trackStart) / (trackEnd - trackStart).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val raw = range.start + fraction * (range.endInclusive - range.start)
    return stops?.minByOrNull { abs(it - raw) } ?: raw
}

/**
 * Build 162 · a modern slider for a choice that can also be switched off: on the left a separate dot for "Aus",
 * then the track with its thumb. [stops] make the thumb rest on fixed values (board change every 10 to 60 seconds);
 * without stops it moves freely (speed of the plan's vehicles). The dot fills and the track empties when the choice
 * is off. [onDraft] follows every movement (previews), [onChange] keeps the choice when it is let go or tapped.
 * Without [offLabel] there is no dot (a plain stepped slider in the same look).
 */
@Composable
internal fun OffDotSlider(
    title: String,
    value: Float?,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float?) -> Unit,
    tag: String,
    valueLabel: (Float?) -> String,
    modifier: Modifier = Modifier,
    stops: List<Float>? = null,
    offLabel: String? = null,
    stopLabel: ((Float) -> String)? = null,
    startLabel: String? = null,
    endLabel: String? = null,
    onDraft: ((Float?) -> Unit)? = null,
) {
    val hasOff = offLabel != null
    val colors = MaterialTheme.colorScheme
    val calm = LocalAppSettings.current.reduceMotion || !android.animation.ValueAnimator.areAnimatorsEnabled()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val shownValue = value?.coerceIn(range) ?: if (hasOff) null else range.start
    var draft by remember(shownValue) { mutableStateOf(shownValue) }
    var dragging by remember { mutableStateOf(false) }
    val latestDraft by rememberUpdatedState(onDraft)
    val latestChange by rememberUpdatedState(onChange)
    fun propose(next: Float?, commit: Boolean) {
        val previous = draft
        if (next != previous) {
            val crossed = (next == null) != (previous == null) || (stops != null && next != previous)
            if (crossed && !calm) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            draft = next
            latestDraft?.invoke(next)
        }
        if (commit) latestChange(next)
    }
    val span = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
    val fraction = ((draft ?: range.start) - range.start) / span
    val off by animateFloatAsState(if (draft == null) 1f else 0f, if (calm) snap() else spring(dampingRatio = .62f, stiffness = 520f),
        label = "$tag-off")
    val position by animateFloatAsState(fraction, if (calm || dragging) snap() else spring(dampingRatio = .72f, stiffness = 460f),
        label = "$tag-position")
    val label = valueLabel(draft)
    val offPosition = range.start - (stops?.zipWithNext()?.firstOrNull()?.let { (a, b) -> b - a } ?: (span * .1f))

    Column(modifier.fillMaxWidth().testTag(tag), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FittedText(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Surface(shape = appCorner(12.dp), color = if (draft == null) colors.surfaceContainerHighest else colors.primaryContainer,
                contentColor = if (draft == null) colors.onSurfaceVariant else colors.onPrimaryContainer) {
                AnimatedContent(label, Modifier.padding(horizontal = 10.dp, vertical = 4.dp).widthIn(min = 40.dp).testTag("$tag-value"),
                    transitionSpec = { fadeIn(tween(if (calm) 0 else 140)) togetherWith fadeOut(tween(if (calm) 0 else 90)) },
                    label = "$tag-value-text", contentAlignment = Alignment.Center) { text ->
                    Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 1)
                }
            }
        }
        val labelStyle = MaterialTheme.typography.labelSmall
        val measurer = rememberTextMeasurer()
        // "Aus" stands under its dot; a longer word (another language, large type) moves the track to the right.
        val offWidth = offLabel?.let { remember(it, labelStyle, density) { measurer.measure(it, labelStyle).size.width.toFloat() } } ?: 0f
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val total = with(density) { maxWidth.toPx() }
            val dot = with(density) { 22.dp.toPx() }
            val gap = with(density) { 14.dp.toPx() }
            val thumbHalf = with(density) { 2.dp.toPx() }
            val dotEnd = if (hasOff) dot else 0f
            val trackStart = if (hasOff) max(dot, offWidth) + gap else thumbHalf + with(density) { 6.dp.toPx() }
            val trackEnd = total - thumbHalf - with(density) { 6.dp.toPx() }
            fun valueAt(x: Float) = offDotValueAt(x, dotEnd, trackStart, trackEnd, range, stops, hasOff)
            var dragX by remember { mutableFloatStateOf(0f) }
            val drag = rememberDraggableState { delta -> dragX += delta; propose(valueAt(dragX), commit = false) }
            Box(Modifier.fillMaxWidth().height(48.dp).testTag("$tag-control")
                .pointerInput(trackStart, trackEnd, hasOff) { detectTapGestures { propose(valueAt(it.x), commit = true) } }
                .draggable(drag, Orientation.Horizontal,
                    onDragStarted = { start -> dragging = true; dragX = start.x; propose(valueAt(start.x), commit = false) },
                    onDragStopped = { dragging = false; latestChange(draft) })
                .semantics {
                    contentDescription = title
                    stateDescription = label
                    val stepsCount = stops?.let { it.size - if (hasOff) 1 else 2 }?.coerceAtLeast(0) ?: 0
                    progressBarRangeInfo = ProgressBarRangeInfo(draft ?: offPosition, (if (hasOff) offPosition else range.start)..range.endInclusive, stepsCount)
                    setProgress { target ->
                        val next = if (hasOff && target < (offPosition + range.start) / 2f) null
                            else target.coerceIn(range).let { t -> stops?.minByOrNull { abs(it - t) } ?: t }
                        propose(next, commit = true); true
                    }
                }) {
                Canvas(Modifier.fillMaxWidth().height(48.dp)) {
                    val mid = size.height / 2f
                    val trackHeight = 16.dp.toPx()
                    val corner = CornerRadius(trackHeight / 2f)
                    val thumbX = lerp(lerp(trackStart, trackEnd, position.coerceIn(0f, 1f)), trackStart, off)
                    val thumbGap = 6.dp.toPx()
                    val inactive = colors.secondaryContainer
                    // Active part up to the thumb, a small gap on either side of it, then the rest of the track.
                    val activeEnd = thumbX - thumbGap
                    if (activeEnd > trackStart + 1f && off < .99f)
                        drawRoundRect(colors.primary.copy(alpha = 1f - off), Offset(trackStart, mid - trackHeight / 2f),
                            Size(activeEnd - trackStart, trackHeight), corner)
                    val restStart = if (off > .99f) trackStart else (thumbX + thumbGap).coerceAtMost(trackEnd)
                    if (trackEnd - restStart > 1f)
                        drawRoundRect(inactive, Offset(restStart, mid - trackHeight / 2f), Size(trackEnd - restStart, trackHeight), corner)
                    // Resting points along the track.
                    stops?.forEach { s ->
                        val x = lerp(trackStart, trackEnd, (s - range.start) / span)
                        if (abs(x - thumbX) < thumbGap + 3.dp.toPx() && off < .5f) return@forEach
                        val onActive = x < activeEnd && off < .5f
                        drawCircle(if (onActive) colors.onPrimary.copy(alpha = .85f) else colors.onSecondaryContainer.copy(alpha = .55f),
                            2.dp.toPx(), Offset(x.coerceIn(trackStart + 6.dp.toPx(), trackEnd - 6.dp.toPx()), mid))
                    }
                    // The thumb: a tall rounded bar that steps aside into the dot when the choice is off.
                    if (off < .99f) {
                        val height = 40.dp.toPx() * (1f - .35f * off)
                        drawRoundRect(colors.primary.copy(alpha = 1f - off), Offset(thumbX - thumbHalf, mid - height / 2f),
                            Size(thumbHalf * 2f, height), CornerRadius(thumbHalf))
                    }
                    if (hasOff) {
                        val center = Offset(dot / 2f, mid)
                        val radius = dot / 2f * (.78f + .22f * off)
                        drawCircle(colors.surfaceContainerHighest, radius, center)
                        drawCircle(colors.primary.copy(alpha = off), radius, center)
                        drawCircle(colors.outline.copy(alpha = .9f * (1f - off)), radius - 1.dp.toPx(), center,
                            style = Stroke(1.5.dp.toPx()))
                        // A short bar inside: "nothing runs".
                        val bar = radius * .45f
                        drawLine((if (off > .5f) colors.onPrimary else colors.onSurfaceVariant), Offset(center.x - bar, mid), Offset(center.x + bar, mid),
                            2.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
            }
            // Labels below: "Aus" under the dot, the stops' values (or both ends of a free track).
            Box(Modifier.fillMaxWidth().padding(top = 48.dp).heightIn(min = 18.dp).clearAndSetSemantics {}) {
                @Composable fun at(x: Float, text: String, width: Dp = 44.dp, align: TextAlign = TextAlign.Center) {
                    val w = with(density) { width.toPx() }
                    val left = when (align) { TextAlign.Start -> x; TextAlign.End -> x - w; else -> x - w / 2f }.coerceIn(0f, (total - w).coerceAtLeast(0f))
                    Text(text, Modifier.offset(x = with(density) { left.toDp() }).width(width), style = labelStyle, textAlign = align,
                        color = colors.onSurfaceVariant, maxLines = 1)
                }
                if (offLabel != null) at(0f, offLabel, with(density) { max(dot, offWidth).toDp() } + 2.dp,
                    if (offWidth <= dot) TextAlign.Center else TextAlign.Start)
                if (stops != null && stopLabel != null) stops.forEach { s -> at(lerp(trackStart, trackEnd, (s - range.start) / span), stopLabel(s)) }
                startLabel?.let { at(trackStart, it, 96.dp, TextAlign.Start) }
                endLabel?.let { at(trackEnd, it, 96.dp, TextAlign.End) }
            }
        }
    }
}
