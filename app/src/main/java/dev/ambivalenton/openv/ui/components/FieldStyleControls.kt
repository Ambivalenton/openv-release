// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.FIELD_BLEND_START
import dev.ambivalenton.openv.data.model.FieldStyle
import dev.ambivalenton.openv.data.model.FieldTexture
import dev.ambivalenton.openv.data.model.WallpaperDot
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.appCorner
import dev.ambivalenton.openv.ui.theme.colourField
import dev.ambivalenton.openv.ui.theme.drawFieldGrain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/*
 * Build 167 · the controls of the colour-field studio beyond the spots: the split blend slider (flowing to the left,
 * soft to the right, both from 25 % in the middle), the textures as small live previews of the person's own field,
 * and "Neu mischen" for another pattern of the same spots. Every movement is a spring; reduced motion snaps.
 */

/** The German title of a texture (translated through [tr]). */
internal val FieldTexture.titleKey: String get() = when (this) {
    FieldTexture.SMOOTH -> "Glatt"
    FieldTexture.FLUTED -> "Riffelglas"
    FieldTexture.CONTOURS -> "Höhenlinien"
    FieldTexture.FACETS -> "Facetten"
    FieldTexture.SILK -> "Seide"
    FieldTexture.RIPPLES -> "Wellenringe"
    FieldTexture.DUNES -> "Dünen"
    FieldTexture.WEAVE -> "Leinen"
    FieldTexture.MOSAIC -> "Mosaik"
    FieldTexture.HONEYCOMB -> "Waben"
    FieldTexture.HALFTONE -> "Druckraster"
    FieldTexture.BRUSHED -> "Gebürstet"
    FieldTexture.CRACKLE -> "Craquelé"
    FieldTexture.CAUSTICS -> "Wasserlicht"
    FieldTexture.PINSTRIPE -> "Nadelstreifen"
    FieldTexture.SHIMMER -> "Schillern"
    FieldTexture.PAPER -> "Büttenpapier"
    FieldTexture.NETWORK -> "Netzplan"
    FieldTexture.TERRAZZO -> "Terrazzo"
    FieldTexture.GRAPH -> "Karopapier"
    FieldTexture.SCALES -> "Schuppen"
    FieldTexture.ARCS -> "Bögen"
    FieldTexture.BANDS -> "Retro-Bänder"
}

/** Texture, flowing or a texture with noise: something [FieldStyle.seed] changes. */
internal val FieldStyle.reshuffles: Boolean get() = shown.flow > 0f || texture in seededTextures

/** The textures whose pattern depends on [FieldStyle.seed] ("Neu mischen" changes them). */
private val seededTextures = setOf(FieldTexture.CONTOURS, FieldTexture.FACETS, FieldTexture.SILK, FieldTexture.RIPPLES, FieldTexture.DUNES,
    FieldTexture.MOSAIC, FieldTexture.BRUSHED, FieldTexture.CRACKLE, FieldTexture.CAUSTICS, FieldTexture.SHIMMER, FieldTexture.PAPER,
    FieldTexture.NETWORK, FieldTexture.TERRAZZO, FieldTexture.ARCS, FieldTexture.BANDS)

/** The text beside the slider: how far it is turned and to which side. */
internal fun fieldBlendText(position: Float): String {
    val percent = ((FIELD_BLEND_START + (1f - FIELD_BLEND_START) * abs(position)) * 100).roundToInt()
    return when {
        position < 0f -> tr("Fließen %1\$s %%", percent)
        position > 0f -> tr("Weich %1\$s %%", percent)
        else -> tr("%1\$s %%", percent)
    }
}

/**
 * The blend slider, −1 … 1: the middle is 25 % on both sides; to the left the colours flow ("Fließen"), to the right
 * they blur ("Weich"). The thumb follows the finger on a spring, swells while held, and settles into the middle with
 * a tick when let go close to it. [onChange] while moving, [onSettled] once when let go (or tapped).
 */
@Composable internal fun FieldBlendSlider(position: Float, onChange: (Float) -> Unit, onSettled: (Float) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val quiet = LocalAppSettings.current.reduceMotion
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var finger by remember { mutableFloatStateOf(position) }
    var held by remember { mutableStateOf(false) }
    val thumb = remember { Animatable(position) }
    val press = remember { Animatable(0f) }
    val follow = spring<Float>(dampingRatio = .55f, stiffness = 900f)
    LaunchedEffect(position) {
        if (held) return@LaunchedEffect
        finger = position
        if (quiet) thumb.snapTo(position) else thumb.animateTo(position, spring(dampingRatio = .5f, stiffness = 380f))
    }
    fun move(to: Float) {
        val v = to.coerceIn(-1f, 1f)
        if (v != 0f && sign(v) != sign(finger) && finger != 0f) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        finger = v
        scope.launch { if (quiet) thumb.snapTo(v) else thumb.animateTo(v, follow) }
        onChange(v)
    }
    fun settle() {
        var v = finger
        if (abs(v) < .07f) { if (v != 0f) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); v = 0f }
        finger = v; held = false
        scope.launch { if (quiet) thumb.snapTo(v) else thumb.animateTo(v, spring(dampingRatio = .42f, stiffness = 420f)) }
        scope.launch { if (quiet) press.snapTo(0f) else press.animateTo(0f, spring(dampingRatio = .4f, stiffness = 500f)) }
        onSettled(v)
    }
    val text = fieldBlendText(finger)
    val title = tr("Farbübergang")
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Text(text, Modifier.testTag("studio-blend-value"), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        }
        val left = scheme.tertiary; val right = scheme.primary
        val track = scheme.surfaceContainerHighest; val tick = scheme.onSurfaceVariant
        Canvas(Modifier.fillMaxWidth().height(44.dp)
            .semantics {
                contentDescription = title; stateDescription = text
                progressBarRangeInfo = ProgressBarRangeInfo(finger, -1f..1f, 0)
                setProgress { v -> finger = v.coerceIn(-1f, 1f); onSettled(finger); true }
            }
            .testTag("studio-blend")
            .pointerInput(quiet) {
                val inset = 22.dp.toPx()
                fun at(x: Float) = ((x - inset) / (size.width - 2 * inset) * 2f - 1f).coerceIn(-1f, 1f)
                detectTapGestures { o ->
                    held = true
                    scope.launch { if (!quiet) { press.animateTo(1f, spring(stiffness = 900f)) } }
                    move(at(o.x)); settle()
                }
            }
            .pointerInput(quiet) {
                val inset = 22.dp.toPx()
                fun at(x: Float) = ((x - inset) / (size.width - 2 * inset) * 2f - 1f).coerceIn(-1f, 1f)
                detectHorizontalDragGestures(
                    onDragStart = { o ->
                        held = true
                        scope.launch { if (quiet) press.snapTo(1f) else press.animateTo(1f, spring(dampingRatio = .5f, stiffness = 700f)) }
                        move(at(o.x))
                    },
                    onDragEnd = { settle() }, onDragCancel = { settle() },
                ) { change, _ -> change.consume(); move(at(change.position.x)) }
            }) {
            val inset = 22.dp.toPx()
            val cy = size.height / 2f
            val span = size.width - 2 * inset
            val mid = inset + span / 2f
            val p = thumb.value
            val x = mid + p * span / 2f
            val thick = 6.dp.toPx()
            drawLine(track, Offset(inset, cy), Offset(size.width - inset, cy), thick, StrokeCap.Round)
            // The middle: where both halves start at 25 %.
            drawLine(tick.copy(alpha = .55f), Offset(mid, cy - 9.dp.toPx()), Offset(mid, cy + 9.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            if (p > 0f) {
                // Soft: a glowing band that fades in from the middle.
                val glow = Brush.horizontalGradient(listOf(right.copy(alpha = .0f), right.copy(alpha = .35f)), mid, x)
                drawLine(glow, Offset(mid, cy), Offset(x, cy), thick * 3.2f, StrokeCap.Round)
                drawLine(Brush.horizontalGradient(listOf(right.copy(alpha = .45f), right), mid, x), Offset(mid, cy), Offset(x, cy), thick, StrokeCap.Round)
            } else if (p < 0f) {
                // Flowing: a wave that grows with the amount.
                val wave = Path()
                val amp = 3.5.dp.toPx() * (.35f + .65f * -p)
                val length = 18.dp.toPx()
                var sx = mid
                wave.moveTo(mid, cy)
                while (sx > x) {
                    sx = maxOf(x, sx - 2f)
                    val d = mid - sx
                    wave.lineTo(sx, cy + amp * sin(d / length * 2f * PI.toFloat()) * (d / (d + 12.dp.toPx())))
                }
                drawPath(wave, Brush.horizontalGradient(listOf(left, left.copy(alpha = .45f)), x, mid),
                    style = Stroke(thick * .9f, cap = StrokeCap.Round))
            }
            val r = 11.dp.toPx() * (1f + .28f * press.value)
            val fill = if (p < -.001f) left else right
            drawCircle(Color.Black.copy(alpha = .2f), r * 1.04f, Offset(x, cy + r * .14f))
            drawCircle(fill, r, Offset(x, cy))
            drawCircle(Color.White.copy(alpha = .92f), r, Offset(x, cy), style = Stroke(2.6.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(tr("Fließen"), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            Text(tr("Weich"), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
    }
}

/**
 * The textures as small windows showing the person's own field with each texture (computed off the main thread, at a
 * few pixels a cell). The chosen one stands lifted with a ring; a tap squeezes the window and lets it spring back.
 */
@Composable internal fun FieldTextureChooser(spots: List<WallpaperDot>, softness: Float, style: FieldStyle, onPick: (FieldTexture) -> Unit) {
    val key = style.shown.copy(texture = FieldTexture.SMOOTH, grain = 0f)
    val previews by produceState<Map<FieldTexture, ImageBitmap>>(emptyMap(), spots, softness, key) {
        value = withContext(Dispatchers.Default) {
            FieldTexture.entries.associateWith { colourField(spots, softness, key.copy(texture = it), styledPerCell = 8) }
        }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 8.dp).testTag("studio-textures"),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FieldTexture.entries.forEach { t ->
            key(t) { TextureTile(t, previews[t], style.grain, style.texture == t) { onPick(t) } }
        }
    }
}

@Composable private fun TextureTile(texture: FieldTexture, image: ImageBitmap?, grain: Float, chosen: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val quiet = LocalAppSettings.current.reduceMotion
    val scope = rememberCoroutineScope()
    val lift by animateFloatAsState(if (chosen) 1.08f else 1f, if (quiet) snap() else spring(dampingRatio = .42f, stiffness = 520f), label = "texture-lift")
    val squeeze = remember { Animatable(1f) }
    val shape = appCorner(14.dp)
    val title = tr(texture.titleKey)
    // As wide as its name (one line, never broken inside a word), at least as wide as the window.
    Column(Modifier.widthIn(min = 60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(52.dp, 80.dp)
            .graphicsLayer { val s = lift * squeeze.value; scaleX = s; scaleY = s }
            .clip(shape)
            .border(if (chosen) 3.dp else 1.dp, if (chosen) scheme.primary else scheme.outlineVariant, shape)
            .clickable(role = Role.RadioButton) {
                onClick()
                if (!quiet) scope.launch { squeeze.snapTo(.86f); squeeze.animateTo(1f, spring(dampingRatio = .35f, stiffness = 600f)) }
            }
            .semantics { contentDescription = title; selected = chosen }
            .testTag("studio-texture-${texture.name.lowercase()}")) {
            if (image == null) drawRect(scheme.surfaceVariant) else {
                drawImage(image, IntOffset.Zero, IntSize(image.width, image.height), IntOffset.Zero,
                    IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.High)
                drawFieldGrain(grain)
            }
        }
        Text(title, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
            color = if (chosen) scheme.onSurface else scheme.onSurfaceVariant)
    }
}

/** "Neu mischen": another pattern of the same spots; the arrows turn once with a spring that overshoots. */
@Composable internal fun FieldReshuffleButton(enabled: Boolean, onClick: () -> Unit) {
    val quiet = LocalAppSettings.current.reduceMotion
    val scope = rememberCoroutineScope()
    val turn = remember { Animatable(0f) }
    FilledTonalButton({
        onClick()
        scope.launch {
            val target = turn.targetValue + 360f
            if (quiet) turn.snapTo(target) else turn.animateTo(target, spring(dampingRatio = .45f, stiffness = 240f))
        }
    }, Modifier.testTag("studio-reshuffle"), enabled = enabled, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
        AppIcon(R.drawable.ic_refresh, null, Modifier.size(18.dp).graphicsLayer { rotationZ = turn.value })
        Spacer(Modifier.width(8.dp))
        Text(tr("Neu mischen"))
    }
}
