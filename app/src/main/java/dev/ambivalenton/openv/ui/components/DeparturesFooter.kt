// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import dev.ambivalenton.openv.ui.hints.gestureHint

import android.animation.ValueAnimator
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.GestureHintKeys
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.hints.HintKind
import dev.ambivalenton.openv.ui.network.NetworkEditBarGeometry
import dev.ambivalenton.openv.ui.network.ToolBox
import dev.ambivalenton.openv.ui.network.ToolButton
import dev.ambivalenton.openv.ui.network.stagger
import dev.ambivalenton.openv.ui.network.themedPressShape
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.appCorner
import dev.ambivalenton.openv.ui.theme.contrastContentColor

/**
 * Build 160 · the bar under the board: on the left the pencil (as above the network plan), next to it the switch
 * "Haltestellen-Liste | In der Nähe" – the same pill, capsule, swipe lever and springs as "Abfahrt | Ankunft".
 * Tapped, the pencil unfolds to the right across the whole row on the network plan's springy morph and offers
 * "Liste bearbeiten" and "Design"; the switch meanwhile slides out to the right edge of the screen (capsule swinging
 * on its own) and comes back with a small overshoot when "Fertig" folds the bar. The five minutes of "In der Nähe"
 * only run inside (the view model switches back); nothing counts down on screen. Without motion everything snaps.
 */
@Composable fun DeparturesFooter(onStops: () -> Unit, onDesign: () -> Unit, nearest: Boolean, onNearest: () -> Unit,
    modifier: Modifier = Modifier) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val quiet = LocalAppSettings.current.reduceMotion || !ValueAnimator.areAnimatorsEnabled()
    val density = LocalDensity.current
    val view = LocalView.current
    var width by remember { mutableIntStateOf(0) }
    val row = rememberSearchEditorMotion(editing, null, false, quiet).row
    // Out to the right: past the bar's own end and the page's margin, off the screen.
    val travel = width + with(density) { 40.dp.toPx() }
    val sway = rememberRowSway(row, travel, quiet || width == 0)
    val switchAway by remember(row) { derivedStateOf { row.value >= .98f } }
    val geometry = NetworkEditBarGeometry
    Box(modifier.fillMaxWidth().height(geometry.OPEN_HEIGHT).onSizeChanged { width = it.width }.testTag("departures-footer"),
        contentAlignment = Alignment.CenterStart) {
        ModeSwitch(listOf(tr("Haltestellen-Liste"), tr("In der Nähe")), if (nearest) 1 else 0,
            { next ->
                if ((next == 1) != nearest) {
                    if (!quiet && Build.VERSION.SDK_INT >= 30) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    onNearest()
                }
            },
            Modifier.padding(start = geometry.HEIGHT + 8.dp).fillMaxWidth()
                .graphicsLayer { translationX = travel * row.value; alpha = if (switchAway) 0f else 1f }
                .then(if (editing || switchAway) Modifier.clearAndSetSemantics { } else Modifier.semantics {
                    stateDescription = if (nearest) tr("Die Tafel zeigt die nächste Haltestelle") else tr("Die Tafel zeigt die Haltestellen-Liste")
                })
                .gestureHint(GestureHintKeys.BOARD_NEAREST, HintKind.PULSE, 2200L),
            capsuleSway = sway, tags = listOf("board-source-list", "board-source-nearest"), pillTag = "board-source",
            minHeight = geometry.HEIGHT, fill = true)
        BoardEditBar(editing, { editing = true }, onStops, onDesign, { editing = false })
    }
}

/**
 * Build 160 · the board's pencil: the network plan's edit bar mirrored. It grows from the left to the right end of the
 * row (bouncy .7/330 out, calm .92/520 back), the pencil turns into the check "Fertig" in its place, and the two tool
 * boxes follow one after another away from it: "Liste bearbeiten" (the stop list) and "Design" (the board's design).
 */
@Composable private fun BoardEditBar(editing: Boolean, onEdit: () -> Unit, onStops: () -> Unit, onDesign: () -> Unit, onDone: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val quiet = LocalAppSettings.current.reduceMotion
    val transition = updateTransition(editing, label = "board-edit-bar")
    val progress by transition.animateFloat(
        transitionSpec = { if (quiet) snap() else if (targetState) spring(dampingRatio = .7f, stiffness = 330f) else spring(dampingRatio = .92f, stiffness = 520f) },
        label = "board-edit-morph",
    ) { if (it) 1f else 0f }
    val geometry = NetworkEditBarGeometry
    BoxWithConstraints(Modifier.fillMaxWidth().height(geometry.OPEN_HEIGHT), contentAlignment = Alignment.CenterStart) {
        val full = maxWidth
        val width = androidx.compose.ui.util.lerp(geometry.HEIGHT.value, full.value, progress).coerceAtLeast(geometry.BUTTON.value).dp
        val height = androidx.compose.ui.util.lerp(geometry.HEIGHT.value, geometry.OPEN_HEIGHT.value, progress.coerceIn(0f, 1.06f)).dp
        val pencilInteraction = remember { MutableInteractionSource() }
        val pressShape = themedPressShape(pencilInteraction, geometry.HEIGHT)
        val barShape = if (editing || progress > .02f) appCorner(geometry.OPEN_HEIGHT / 2) else pressShape
        val container = scheme.secondaryContainer
        val onContainer = scheme.onSecondaryContainer
        val showTools = editing || transition.currentState || transition.isRunning
        Box(Modifier.width(width).height(height)
            .then(if (editing) Modifier.testTag("board-edit-bar") else Modifier)
            .shapeShadow(barShape, (1.5f * progress.coerceIn(0f, 1f)).dp)
            .clip(barShape)
            .background(container)
            .then(if (!editing) Modifier.clickable(pencilInteraction, ripple(), role = Role.Button, onClickLabel = tr("Bearbeiten"), onClick = onEdit)
                .semantics { contentDescription = tr("Anzeigetafel bearbeiten") }.testTag("board-edit")
                else Modifier)) {
            // The pencil turns and fades where the check grows in.
            val pencil = (1f - progress * 2.2f).coerceIn(0f, 1f)
            if (pencil > 0f) AppIcon(R.drawable.ic_edit, null,
                Modifier.align(Alignment.CenterStart).offset(x = (geometry.HEIGHT - 24.dp) / 2)
                    .graphicsLayer {
                        alpha = pencil
                        rotationZ = 40f * progress
                        val s = 1f - .35f * progress.coerceIn(0f, 1f)
                        scaleX = s; scaleY = s
                    },
                tint = onContainer)
            if (showTools) {
                val dark = scheme.background.luminance() < .4f
                // As on the network plan: the boxes stand slightly apart from the bar, the buttons lighter still.
                val boxFill = lerp(container, if (dark) Color.White else scheme.surface, if (dark) .10f else .45f).compositeOver(scheme.surface)
                val toolFill = lerp(container, if (dark) Color.White else scheme.surface, if (dark) .24f else .85f).compositeOver(scheme.surface)
                val toolInk = contrastContentColor(toolFill)
                val boxInk = contrastContentColor(boxFill)
                val boxWidth = ((full - geometry.CHECK_AREA - geometry.INSET - geometry.BOX_GAP) / 2).coerceAtLeast(geometry.BUTTON)
                ToolButton(slotEnd = geometry.INSET, reveal = stagger(progress, geometry.CHECK_START), active = editing,
                    label = tr("Fertig"), tag = "board-edit-done", fill = scheme.primary, icon = R.drawable.ic_check, tint = scheme.onPrimary,
                    motion = IconTapMotion.DRAW, onClick = onDone, fromStart = true)
                ToolBox(rightGap = geometry.CHECK_AREA, boxWidth = boxWidth, reveal = stagger(progress, geometry.ADD_START), active = editing,
                    label = tr("Liste bearbeiten"), tag = "board-edit-list", boxFill = boxFill, boxInk = boxInk, fill = toolFill,
                    icon = R.drawable.ic_list, tint = toolInk, motion = IconTapMotion.NUDGE, onClick = onStops, shape = null,
                    buttonSize = geometry.BUTTON, fromStart = true)
                ToolBox(rightGap = geometry.CHECK_AREA + boxWidth + geometry.BOX_GAP, boxWidth = boxWidth,
                    reveal = stagger(progress, geometry.SETTINGS_START), active = editing, label = tr("Design"), tag = "board-edit-design",
                    boxFill = boxFill, boxInk = boxInk, fill = toolFill, icon = R.drawable.ic_palette, tint = toolInk,
                    motion = IconTapMotion.WIGGLE, onClick = onDesign, shape = null, buttonSize = geometry.BUTTON, fromStart = true)
            }
        }
    }
}

/** One action of an expanded stop: add it to the Haltestellen-Liste (a member shows a tick). */
@Composable fun DepartureStopActions(member:Boolean,enabled:Boolean,onAdd:()->Unit) {
    TextButton(onAdd,Modifier.fillMaxWidth().heightIn(min=48.dp).pressScale().testTag("departure-board-action"),enabled=enabled && !member) {
        AppIcon(if(member)R.drawable.ic_check else R.drawable.ic_add,null,Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        FittedText(if(member)tr("In der Haltestellen-Liste") else tr("Zur Haltestellen-Liste hinzufügen"),style=MaterialTheme.typography.labelLarge)
    }
}
