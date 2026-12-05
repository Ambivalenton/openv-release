// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import dev.ambivalenton.openv.ui.hints.gestureHint

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import android.animation.ValueAnimator
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import dev.ambivalenton.openv.data.model.GestureHintKeys
import dev.ambivalenton.openv.data.model.NEAREST_BOARD_MILLIS
import dev.ambivalenton.openv.data.model.NearestBoard
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.hints.HintKind
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.appCorner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.localization.tr

/**
 * Build 159 · the board's footer: "Haltestellen-Liste" and "In der Nähe". Tapped, the tonal capsule of
 * "In der Nähe" flows across the whole bar like the selection of the navigation pill (a fast leading
 * edge, a trailing edge pulled along), lands with a small squash and sets as the banner of the
 * temporary mode – with "Zur Liste" as a solid button in it, a countdown and a ping of one's position.
 * "Zur Liste" pours it back. Without motion (Ruhemodus, Energiesparen) everything simply switches.
 */
@Composable fun DeparturesFooter(onStops: () -> Unit, nearest: NearestBoard?, onNearest: () -> Unit) {
    val active = nearest != null
    val quiet = LocalAppSettings.current.reduceMotion
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val view = LocalView.current
    val shape = appCorner(28.dp)
    val seatShape = appCorner(22.dp)
    val shown by rememberUpdatedState(nearest)
    val left = remember { Animatable(if (active) 0f else FOOTER_SPLIT) }
    val right = remember { Animatable(1f) }
    val squash = remember { Animatable(0f) }
    val seat = remember { Animatable(if (active) 1f else 0f) }
    var settled by remember { mutableStateOf(active) }
    LaunchedEffect(active, quiet) {
        val reduced = quiet || !ValueAnimator.areAnimatorsEnabled()
        if (reduced || settled == active) {
            left.snapTo(if (active) 0f else FOOTER_SPLIT); right.snapTo(1f); squash.snapTo(0f); seat.snapTo(if (active) 1f else 0f)
            settled = active
            return@LaunchedEffect
        }
        settled = active
        if (active) {
            // The leading edge races to the left, the far edge is pulled along and swings back.
            launch { right.animateTo(1f, spring(dampingRatio = PILL_TAIL_DAMPING, stiffness = 285f), initialVelocity = -1.4f) }
            launch { left.animateTo(0f, spring(dampingRatio = PILL_HEAD_DAMPING, stiffness = 520f)) }
            delay(230)
            launch { squash.animateTo(0f, spring(dampingRatio = .38f, stiffness = 430f), initialVelocity = FOOTER_LANDING_IMPULSE) }
            delay(70)
            seat.animateTo(1f, spring(dampingRatio = .48f, stiffness = 520f))
        } else {
            // The solid button melts back first, then the banner pours back into the button.
            launch { seat.animateTo(0f, spring(dampingRatio = 1f, stiffness = 900f)) }
            launch { right.animateTo(1f, spring(dampingRatio = PILL_TAIL_DAMPING, stiffness = 285f), initialVelocity = .9f) }
            launch { left.animateTo(FOOTER_SPLIT, spring(dampingRatio = PILL_TAIL_DAMPING, stiffness = 330f)) }
            delay(260)
            squash.animateTo(0f, spring(dampingRatio = .38f, stiffness = 430f), initialVelocity = FOOTER_LANDING_IMPULSE * .7f)
        }
    }
    // The countdown runs as a line in the banner: one redraw a second, drawing only.
    val clock = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) {
        while (active) { clock.longValue = System.currentTimeMillis(); delay(1_000) }
    }
    val minutes by remember { derivedStateOf { shown?.let { nearestMinutesLeft(it.until, clock.longValue) } ?: 0 } }
    val toggle = {
        if (!quiet) view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK)
        onNearest()
    }
    val tonal = scheme.secondaryContainer
    val banner = scheme.primaryContainer
    val solid = scheme.primary
    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).heightIn(min = 52.dp).testTag("departures-footer")) {
        Canvas(Modifier.matchParentSize()) {
            val inset = 2.dp.toPx()
            val span = size.width - 2 * inset
            val sq = if (quiet) 0f else squash.value
            val l = inset + span * left.value - sq * 5.dp.toPx()
            val r = inset + span * right.value + sq * 5.dp.toPx()
            val h = (size.height - 2 * inset) * (1f - .10f * sq.coerceIn(-1f, 1.4f))
            val box = Rect(l.coerceAtLeast(0f), size.height / 2 - h / 2, r.coerceIn(l + h, size.width), size.height / 2 + h / 2)
            val progress = (1f - left.value / FOOTER_SPLIT).coerceIn(0f, 1f)
            val strain = if (quiet) 0f else (-left.velocity * .35f).coerceIn(-2f, 2f)
            val outline = themedPillPath(shape, box, this, direction, inflation = if (quiet) 0f else (sq * 3.dp.toPx()), strain = strain)
            drawPath(outline, lerp(tonal, banner, progress))
            if (seat.value > .01f) {
                val slot = Rect(inset + span * FOOTER_SPLIT, box.top, box.right, box.bottom)
                val grow = seat.value.coerceIn(0f, 1.15f)
                val sh = (slot.height - 8.dp.toPx()) * grow; val sw = (slot.width - 8.dp.toPx()) * grow
                val seatBox = Rect(slot.center.x - sw / 2, slot.center.y - sh / 2, slot.center.x + sw / 2, slot.center.y + sh / 2)
                if (sw > 1f && sh > 1f) drawPath(themedPillPath(seatShape, seatBox, this, direction), solid.copy(alpha = seat.value.coerceIn(0f, 1f)))
            }
            val until = shown?.until
            if (until != null && progress > .98f) {
                // What is left of the five minutes, as a fine line along the banner's lower edge.
                val rest = nearestFractionLeft(until, clock.longValue)
                val y = box.bottom - 3.dp.toPx(); val x0 = box.left + h / 2; val x1 = inset + span * FOOTER_SPLIT - 6.dp.toPx()
                if (x1 > x0) {
                    drawLine(scheme.onPrimaryContainer.copy(alpha = .14f), Offset(x0, y), Offset(x1, y), 2.dp.toPx(), StrokeCap.Round)
                    drawLine(scheme.onPrimaryContainer.copy(alpha = .55f), Offset(x0, y), Offset(x0 + (x1 - x0) * rest, y), 2.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        Row(Modifier.matchParentSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(FOOTER_SPLIT).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                AnimatedContent(active, transitionSpec = { footerSwap(quiet, targetState) }, label = "footer-left") { nearestShown ->
                    if (!nearestShown) TextButton(onStops, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("footer-stops")
                        .semantics { contentDescription = tr("Haltestellen-Liste") }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(R.drawable.ic_list, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            FittedText(tr("Haltestellen-Liste"), style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp), maxLines = 1)
                        }
                    } else NearestStatus(minutes, quiet)
                }
            }
            Box(Modifier.weight(1f - FOOTER_SPLIT).fillMaxHeight().padding(4.dp)
                .clickable(role = Role.Button, onClickLabel = if (active) tr("Zur Haltestellen-Liste zurück") else tr("Nächste Haltestelle zeigen"), onClick = toggle)
                .testTag("footer-nearest")
                .gestureHint(GestureHintKeys.BOARD_NEAREST, HintKind.PULSE, 2200L)
                .semantics(mergeDescendants = true) {
                    contentDescription = if (active) tr("Zur Liste") else tr("In der Nähe")
                    stateDescription = if (active) tr("Die Tafel zeigt die nächste Haltestelle") else tr("Die Tafel zeigt die Haltestellen-Liste")
                },
                contentAlignment = Alignment.Center) {
                val ink by animateColorAsState(if (active) scheme.onPrimary else scheme.onSecondaryContainer,
                    if (quiet) snap() else spring(stiffness = 300f), label = "footer-ink")
                AnimatedContent(active, transitionSpec = { footerSwap(quiet, targetState) }, label = "footer-right") { nearestShown ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        AppIcon(if (nearestShown) R.drawable.ic_list else R.drawable.ic_nearest_stop, null, Modifier.size(18.dp), tint = ink)
                        Spacer(Modifier.width(6.dp))
                        FittedText(if (nearestShown) tr("Zur Liste") else tr("In der Nähe"),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, color = ink)
                    }
                }
            }
        }
    }
}

/** Left part of the banner while the nearest stop is shown: a ping of one's position, the mode and the time left. */
@Composable private fun NearestStatus(minutes: Int, quiet: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val ping = remember { Animatable(0f) }
    // One ping when the mode starts and one per minute that passes – no endless animation.
    LaunchedEffect(minutes, quiet) {
        if (quiet) return@LaunchedEffect
        ping.snapTo(0f); ping.animateTo(1f, tween(1_400, easing = LinearOutSlowInEasing))
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 12.dp, end = 6.dp).testTag("footer-nearest-status")
        .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically) {
        val ink = scheme.onPrimaryContainer
        Canvas(Modifier.size(20.dp)) {
            val c = center
            if (ping.value in .001f..0.999f) drawCircle(ink.copy(alpha = .45f * (1f - ping.value)), size.minDimension / 2 * (.35f + .65f * ping.value),
                c, style = Stroke(1.5.dp.toPx()))
            drawCircle(ink, 3.6.dp.toPx(), c)
            drawCircle(ink.copy(alpha = .25f), 6.dp.toPx(), c)
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            FittedText(tr("In der Nähe"), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, color = ink)
            FittedText(if (minutes <= 1) tr("noch 1 Min.") else tr("noch %1\$s Min.", minutes),
                style = MaterialTheme.typography.labelSmall, maxLines = 1, color = ink.copy(alpha = .8f))
        }
    }
}

/** Words and symbols of the footer change with a spring: the new ones rise, the old ones sink away. */
private fun footerSwap(quiet: Boolean, nearest: Boolean): ContentTransform {
    if (quiet) return fadeIn(snap()) togetherWith fadeOut(snap())
    val up = if (nearest) 1 else -1
    return (slideInVertically(spring(dampingRatio = .62f, stiffness = 420f)) { it * up / 2 } + fadeIn(tween(170, delayMillis = 60)) +
        scaleIn(spring(dampingRatio = .5f, stiffness = 480f), initialScale = .82f)) togetherWith
        (slideOutVertically(spring(dampingRatio = 1f, stiffness = 650f)) { -it * up / 2 } + fadeOut(tween(110)) +
            scaleOut(tween(140), targetScale = .9f))
}

/** Share of the bar the "Haltestellen-Liste" takes; the capsule of "In der Nähe" starts here. */
internal const val FOOTER_SPLIT = .56f
/** The landing squash of the banner (spring .38/430, about 12 % at its deepest). */
private const val FOOTER_LANDING_IMPULSE = 4.2f

/** Whole minutes left of the nearest stop's board, rounded up (pure, unit-tested). */
internal fun nearestMinutesLeft(until: Long, now: Long): Int = (((until - now).coerceAtLeast(0L) + 59_999L) / 60_000L).toInt()
/** Share of the five minutes that is left (pure, unit-tested). */
internal fun nearestFractionLeft(until: Long, now: Long): Float = ((until - now).toFloat() / NEAREST_BOARD_MILLIS).coerceIn(0f, 1f)

/** One action of an expanded stop: add it to the Haltestellen-Liste (a member shows a tick). */
@Composable fun DepartureStopActions(member:Boolean,enabled:Boolean,onAdd:()->Unit) {
    TextButton(onAdd,Modifier.fillMaxWidth().heightIn(min=48.dp).pressScale().testTag("departure-board-action"),enabled=enabled && !member) {
        AppIcon(if(member)R.drawable.ic_check else R.drawable.ic_add,null,Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        FittedText(if(member)tr("In der Haltestellen-Liste") else tr("Zur Haltestellen-Liste hinzufügen"),style=MaterialTheme.typography.labelLarge)
    }
}
